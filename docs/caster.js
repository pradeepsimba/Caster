(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const DEFAULT_PORT = 8080;
  const SECURE_PAGE = location.protocol === 'https:';
  // TV browsers get a 10-foot layout and arrow-key navigation; ?tv forces it on, ?tv=0 forces it off.
  const TV_FLAG = /[?&]tv(=([^&]*))?/.exec(location.search);
  const TV = TV_FLAG ? TV_FLAG[2] !== '0'
    : /\b(AFT[A-Z0-9]*|SMART-?TV|Tizen|Web0S|WebOS|Android TV|GoogleTV|CrKey|HbbTV|Roku|BRAVIA|NetCast|VIDAA|Hisense|Viera|NETTV|Opera TV|MiTV|SonyCE)\b/i.test(navigator.userAgent);
  if (TV) document.documentElement.classList.add('tv');
  // localStorage can be missing or refuse writes (private mode, some TV browsers): then what is saved lives in memory for
  // this visit, so at least a pairing isn't asked for again and again.
  const memory = {};
  const store = {
    get(k, d) {
      if (Object.prototype.hasOwnProperty.call(memory, k)) return memory[k]; // saved by this page: the newest
      try {
        const raw = localStorage.getItem(k);
        if (raw !== null) { const v = JSON.parse(raw); return v === null || v === undefined ? d : v; }
      } catch (_e) { /* unreadable: the default */ }
      return d;
    },
    set(k, v) { memory[k] = v; try { localStorage.setItem(k, JSON.stringify(v)); } catch (_e) { /* memory has it */ } },
    del(k) { delete memory[k]; try { localStorage.removeItem(k); } catch (_e) { /* nothing to remove */ } },
  };
  const pad2 = n => (n < 10 ? '0' : '') + n; // String.padStart() is newer than some TV browsers
  // play() gives a promise only in newer browsers; either way a refused autoplay must not throw.
  function safePlay(v) {
    try { const p = v.play(); if (p && typeof p.catch === 'function') p.catch(() => {}); } catch (_e) { /* not allowed right now */ }
  }
  // Flexbox "gap" is newer than many TV browsers: without it the buttons of a row would touch, so a margin takes over.
  try {
    const probe = document.createElement('div');
    probe.style.cssText = 'display:flex;flex-direction:column;row-gap:1px;position:absolute;visibility:hidden';
    probe.appendChild(document.createElement('div'));
    probe.appendChild(document.createElement('div'));
    document.body.appendChild(probe);
    const hasGap = probe.scrollHeight === 1;
    document.body.removeChild(probe);
    if (!hasGap) document.documentElement.classList.add('no-gap');
  } catch (_e) { /* keep the layout as it is */ }
  // Replaces what is inside a node. (replaceChildren() does this too, but many TV browsers don't have it yet.)
  function setChildren(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
    for (let i = 1; i < arguments.length; i++) node.appendChild(arguments[i]);
  }

  let devices = store.get('caster.devices', []);   // [{host:'192.168.0.159:8080', name}]
  let current = null;                              // selected device
  let videos = [];
  let serverAllowsDownload = true;
  let pcAppLinks = { win: '', linux: '' };
  let loadSeq = 0;                                 // counts list requests, so a late answer to an old one is ignored
  let kind = 'v';                                  // v = videos, a = music, i = photos
  let folder = '';                                 // folder filter ('' = all)
  let playQueue = [];                              // what "Next" walks through; fixed when playback starts
  let servedByPhone = false;                       // true when this page was loaded from a phone's own server

  // The phone that served this page is reached the same way it was served (http or https).
  const base = d => (d.host === location.host ? location.protocol : 'http:') + '//' + d.host;
  const tokenKey = d => 'caster.token.' + d.host;
  const token = d => store.get(tokenKey(d), null);
  const pwKey = () => current ? 'caster.pw.' + current.host : null;
  const savedPw = () => { const k = pwKey(); return k ? store.get(k, null) : null; };

  // Static markup only; never built from device or file names.
  const ICONS = {
    phone: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="7" y="2.5" width="10" height="19" rx="2.5"/><path d="M11 18.5h2"/></svg>',
    play: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5.5v13l11-6.5z" fill="currentColor" stroke="none"/></svg>',
    close: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg>',
    pause: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 5h4v14H7zM13 5h4v14h-4z" fill="currentColor" stroke="none"/></svg>',
  };
  const icon = (name, cls = 'icon') => {
    const span = document.createElement('span');
    span.className = cls;
    span.innerHTML = ICONS[name];
    return span;
  };
  const el = (tag, cls, text) => {
    const n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text != null) n.textContent = text;
    return n;
  };

  let currentView = 'devices';
  function show(view) {
    if (view !== 'videos') {
      loadSeq++; // leaving the list: an answer still on its way is no longer wanted
      stopRemoteSync();
    }
    if (view !== 'pair') stopPairPoll();
    currentView = view;
    document.body.classList.toggle('in-videos', view === 'videos');
    for (const id of ['devices', 'pair', 'videos']) $(id).hidden = id !== view;
    $('back').hidden = view === 'devices';
    $('title').hidden = view === 'devices' || !current;
    $('title').textContent = current ? current.name || current.host : '';
    $('title').classList.toggle('live', view === 'videos');
    $('disconnectBtn').hidden = view !== 'videos';
    // One history entry per drill-down so the remote's Back button steps out instead of leaving the page.
    if (view !== 'devices' && !(history.state && (history.state.cv || history.state.pl))) history.pushState({ cv: 1 }, '');
    if (TV && view === 'devices') setTimeout(() => ($('deviceList').querySelector('.btn.primary') || $('scan')).focus(), 0);
  }

  function goDevices() {
    closePlayerNow();
    renderDevices();
    show('devices');
  }

  function saveDevice(d) {
    // The same phone can be reached by IP, by name, or by an old name: keep one entry per phone id.
    const i = devices.findIndex(x => x.host === d.host || (d.id && x.id === d.id));
    if (i >= 0) devices[i] = Object.assign({}, devices[i], d); else devices.push(d);
    store.set('caster.devices', devices);
  }

  async function ping(host, timeoutMs = 2500) {
    const ctl = typeof AbortController === 'function' ? new AbortController() : null; // older TV browsers have none
    const timer = setTimeout(() => { if (ctl) ctl.abort(); }, timeoutMs);
    try {
      const init = { cache: 'no-store' };
      if (ctl) init.signal = ctl.signal;
      // Only an HTTPS page needs to declare it is knowingly reaching into the local network. On a plain HTTP
      // page (including one served by the phone itself) declaring it makes Chrome reject the request.
      const own = host === location.host;    // the phone that served this page, possibly over https
      if (SECURE_PAGE && !own) init.targetAddressSpace = 'local';
      const r = await fetch(base({ host }) + '/api/ping', init);
      const j = await r.json();
      return j && j.app === 'caster' ? { host, name: j.name, id: j.id, pw: !!j.pw } : null;
    } catch (_e) { return null; } finally { clearTimeout(timer); }
  }

  // ---- devices ----------------------------------------------------------------------------------------
  function renderDevices() {
    const list = $('deviceList');
    setChildren(list);
    $('devicesHeading').hidden = !devices.length;
    for (const d of devices) {
      const row = el('div', 'device');
      row.append(icon('phone', 'device-icon'));
      const info = el('div', 'grow');
      info.append(el('div', 'name', d.name || 'Phone'), el('div', 'addr', d.host));
      const connect = el('button', 'btn primary', 'Connect');
      connect.onclick = () => selectDevice(d);
      const forget = el('button', 'btn icon-btn');
      forget.setAttribute('aria-label', 'Remove ' + (d.name || d.host));
      forget.append(icon('close'));
      forget.onclick = () => { devices = devices.filter(x => x.host !== d.host); store.set('caster.devices', devices); store.del(tokenKey(d)); renderDevices(); };
      row.append(info, connect, forget);
      list.append(row);
    }
  }

  // Common home-router networks, tried after the ones we already know about.
  const COMMON_NETWORKS = ['192.168.0', '192.168.1', '192.168.29', '192.168.31', '192.168.43', '192.168.2',
    '192.168.10', '192.168.100', '10.0.0', '10.0.1', '172.20.10'];

  // Best effort at the PC's own LAN prefix via WebRTC. Chrome hides it behind an mDNS name, so this mostly
  // helps Firefox/Safari; when it yields nothing the candidate list still covers typical networks.
  function webrtcPrefix() {
    return new Promise(resolve => {
      let pc;
      try { pc = new RTCPeerConnection({ iceServers: [] }); } catch (_e) { resolve(null); return; }
      const finish = v => { clearTimeout(timer); try { pc.close(); } catch (_e) {} resolve(v); };
      const timer = setTimeout(() => finish(null), 1500);
      pc.createDataChannel('probe');
      pc.onicecandidate = e => {
        if (!e.candidate) { finish(null); return; }
        const m = /(\d{1,3}\.\d{1,3}\.\d{1,3})\.\d{1,3}/.exec(e.candidate.candidate);
        if (m && !/^(0|127|169)\./.test(m[1])) finish(m[1]);
      };
      pc.createOffer().then(o => pc.setLocalDescription(o)).catch(() => finish(null));
    });
  }

  // Networks to search, best guess first. A value typed in the box wins and is the only one searched.
  async function candidateNetworks() {
    const typed = /^(\d{1,3}\.\d{1,3}\.\d{1,3})(?:\.\d{1,3})?$/.exec($('scanNet').value.trim());
    if (typed) return [typed[1]];
    const list = [];
    const add = p => { if (p && !list.includes(p)) list.push(p); };
    add((/^(\d+\.\d+\.\d+)\.\d+$/.exec(location.hostname) || [])[1]);   // page served from an IP
    add(await webrtcPrefix());
    devices.forEach(d => add((/^(\d+\.\d+\.\d+)\./.exec(d.host) || [])[1]));
    add(store.get('caster.net', null));
    COMMON_NETWORKS.forEach(add);
    return list;
  }

  // null = indeterminate (waiting), 0..1 = fraction scanned, undefined = hide.
  function setProgress(frac) {
    const bar = $('scanBar');
    bar.classList.toggle('indet', frac === null);
    bar.classList.toggle('on', frac !== undefined);
    bar.firstElementChild.style.width = typeof frac === 'number' ? Math.round(frac * 100) + '%' : '0%';
  }

  function setScanBusy(busy) {
    $('scan').disabled = busy;
    $('scanSpin').hidden = !busy;
    $('scanLabel').textContent = busy ? 'Searching…' : 'Search for devices';
  }

  async function scanNetwork(prefix, port, label) {
    const status = $('scanStatus');
    let next = 1, found = 0, done = 0;
    setProgress(0);
    const worker = async () => {
      while (next <= 254) {
        const d = await ping(prefix + '.' + (next++) + ':' + port, 700);
        if (d) { saveDevice(d); found++; renderDevices(); }
        setProgress(++done / 254);
        status.textContent = label + ' ' + prefix + '.x · found ' + found;
      }
    };
    await Promise.all(Array.from({ length: 64 }, worker));
    return found;
  }

  // The phone moves to the next free port when its preferred one is busy, or to one the owner chose, so the
  // port is never assumed: a typed one first, then ones seen before, then the phone's default range.
  const portFromBox = () => {
    const n = Number($('scanPort').value.trim());
    return Number.isInteger(n) && n >= 1024 && n <= 65535 ? n : null;
  };
  const portOf = host => Number(String(host).split(':')[1]) || null;
  function candidatePorts() {
    const list = [];
    const add = p => { if (p && !list.includes(p)) list.push(p); };
    add(portFromBox());
    devices.forEach(d => add(portOf(d.host)));
    add(store.get('caster.port', null));
    for (let p = DEFAULT_PORT; p < DEFAULT_PORT + 20; p++) add(p);
    return list;
  }
  // Phones announce themselves as <name>.local. Two phones on one network must use different names (the
  // app adds -2, -3 when a name is taken), so several names are tried: a typed one first, then ones seen before.
  const NAME_RE = /^[a-z0-9]([a-z0-9-]{0,30}[a-z0-9])?$/;
  const nameFromBox = () => {
    const v = $('scanName').value.trim().toLowerCase().replace(/\.local$/, '');
    return NAME_RE.test(v) ? v : null;
  };
  const nameOf = host => { const h = String(host).split(':')[0]; return h.endsWith('.local') ? h.slice(0, -6) : null; };
  function candidateNames() {
    const list = [];
    const add = n => { if (n && !list.includes(n)) list.push(n); };
    add(nameFromBox());
    devices.forEach(d => add(nameOf(d.host)));
    add(store.get('caster.name', null));
    add('caster');
    for (let n = 2; n <= 4; n++) add('caster-' + n);
    return list;
  }
  // Collects every host that answers. After the first one it waits a short grace period for any others,
  // so a second phone is found too without waiting for every dead name to time out.
  function pingAll(hosts, timeoutMs, graceMs) {
    return new Promise(resolve => {
      const found = [];
      let left = hosts.length, timer = null;
      const done = () => { clearTimeout(timer); resolve(found); };
      if (!left) { done(); return; }
      for (const h of hosts) {
        ping(h, timeoutMs).then(r => {
          if (r && !found.some(f => f.host === r.host || (r.id && f.id === r.id))) {
            found.push(r);
            if (!timer) timer = setTimeout(done, graceMs);
          }
          if (--left === 0) done();
        });
      }
    });
  }

  async function scan() {
    const status = $('scanStatus');
    const ports = servedByPhone ? [Number(location.port) || 80] : candidatePorts();
    const port = ports[0];
    setScanBusy(true);
    setProgress(null);
    try {
      // 1. The phone announces itself as caster.local (mDNS), which needs no network guessing at all.
      //    The first request also triggers Chrome's "local network access" prompt, so give it time.
      status.textContent = 'Looking for your phone… (if the browser asks to allow "local network access", click Allow)';
      const hosts = [];
      for (const n of candidateNames()) for (const p of ports) hosts.push(n + '.local:' + p);
      const byName = await pingAll(hosts, 20000, 4000);
      if (byName.length) {
        store.set('caster.port', portOf(byName[0].host));
        store.set('caster.name', nameOf(byName[0].host));
        byName.forEach(saveDevice);
        renderDevices();
        status.textContent = byName.length === 1
          ? 'Found ' + (byName[0].name || 'your phone') + ' (' + byName[0].host + ')'
          : 'Found ' + byName.length + ' phones: ' + byName.map(d => d.host).join(', ');
        return;
      }
      // 2. Fall back to scanning likely networks.
      status.textContent = 'Finding your network…';
      setProgress(null);
      const networks = await candidateNetworks();
      for (let i = 0; i < networks.length; i++) {
        const found = await scanNetwork(networks[i], port, 'Searching (' + (i + 1) + '/' + networks.length + ')');
        if (found) {
          store.set('caster.port', port);
          store.set('caster.net', networks[i]);
          $('scanNet').value = networks[i];
          status.textContent = 'Found ' + found + ' device(s) on ' + networks[i] + '.x';
          return;
        }
      }
      status.textContent = 'No devices found. Check that sharing is started in the app and the phone is awake' +
        (SECURE_PAGE ? ', and that this site is allowed "Local network access" (lock icon > Site settings)' : '') +
        '. If your network is unusual, type its first three numbers in the box, or add the phone by address below.';
    } finally {
      setScanBusy(false);
      setProgress(undefined);
    }
  }

  async function addManual(e) {
    e.preventDefault();
    let host = $('addInput').value.trim().replace(/^https?:\/\//, '').replace(/\/.*$/, '');
    if (!host) return;
    if (!host.includes(':')) host += ':' + (portFromBox() || store.get('caster.port', null) || DEFAULT_PORT);
    const d = { host, name: 'Phone' };
    $('addInput').value = '';
    if (SECURE_PAGE) { saveDevice(d); selectDevice(d); return; }
    $('scanStatus').textContent = 'Checking ' + host + ' …';
    const found = await ping(host);
    if (!found) { $('scanStatus').textContent = 'Nothing answered at ' + host + '. Is sharing started in the app?'; return; }
    $('scanStatus').textContent = '';
    saveDevice(found);
    renderDevices();
  }

  async function selectDevice(d) {
    if (SECURE_PAGE) { location.href = base(d) + '/'; return; } // top-level navigation to HTTP is allowed
    const found = await ping(d.host);
    if (!found) { $('scanStatus').textContent = d.host + ' is not reachable.'; return; }
    current = Object.assign({}, d, { name: found.name, pw: found.pw });
    saveDevice(current);
    if (current.pw && !savedPw()) { showPasswordPrompt(); return; }
    if (token(current)) loadVideos(); else showPairPrompt();
  }

  // ---- pairing ----------------------------------------------------------------------------------------
  let pairPoll = null;
  let pairStream = null;
  let pairTimerTick = null;
  const stopPairPoll = () => {
    if (pairPoll) { clearTimeout(pairPoll); pairPoll = null; }
    if (pairTimerTick) { clearInterval(pairTimerTick); pairTimerTick = null; }
    if (pairStream) { pairStream.close(); pairStream = null; }
  };

  function setCode(code) {
    const box = $('pairCode');
    setChildren(box, ...[...code].map(ch => el('span', 'digit', ch)));
    box.setAttribute('aria-label', 'Code ' + [...code].join(' '));
  }

  function finishPairing(message) {
    stopPairPoll();
    setChildren($('pairCode'));
    $('pairWait').hidden = true;
    $('pairHint').hidden = true;
    $('pairError').textContent = message;
    $('pairTimer').textContent = '';
    $('retry').hidden = false;
    $('retry').focus();
  }

  // A random id this browser keeps for itself, so the phone can tell two screens with the same name apart (two Fire TVs).
  function clientId() {
    let id = store.get('caster.cid', null);
    if (typeof id !== 'string' || !/^[A-Za-z0-9]{8,40}$/.test(id)) {
      id = '';
      try {
        const bytes = new Uint8Array(8);
        (window.crypto || window.msCrypto).getRandomValues(bytes);
        for (let i = 0; i < bytes.length; i++) id += (bytes[i] < 16 ? '0' : '') + bytes[i].toString(16);
      } catch (_e) { id = ''; }
      for (let i = id.length; i < 16; i++) id += Math.floor(Math.random() * 16).toString(16);
      store.set('caster.cid', id);
    }
    return id;
  }

  function showPasswordPrompt(msg = '') {
    show('pair');
    $('pairCard').hidden = true;
    $('pairPasswordCard').hidden = false;
    $('pwError').textContent = msg;
    $('pwInput').value = savedPw() || '';
    $('pwInput').focus();
  }

  function showPairPrompt(message = '') {
    stopPairPoll();
    show('pair');
    $('pairPasswordCard').hidden = true;
    $('pairCard').hidden = false;
    $('pairHeading').textContent = current && (current.name || current.host) ? 'Connect to ' + (current.name || current.host) : 'Connect to your phone';
    $('pairPromptHint').hidden = false;
    $('pairPromptHint').textContent = message || 'Tap below to ask for approval on your phone.';
    $('askApprovalBtn').hidden = false;
    $('pairHint').hidden = true;
    setChildren($('pairCode'));
    $('pairWait').hidden = true;
    $('pairTimer').textContent = '';
    $('pairError').textContent = '';
    $('retry').hidden = true;
    if (TV) setTimeout(() => $('askApprovalBtn').focus(), 0);
  }

  // Asks the phone to connect, shows the code, and waits for the owner to approve it there.
  async function openPairing(message = '', password = '') {
    stopPairPoll();
    show('pair');
    $('pairPasswordCard').hidden = true;
    $('pairCard').hidden = false;
    $('pairHeading').textContent = 'Approve on your phone';
    $('pairPromptHint').hidden = true;
    $('askApprovalBtn').hidden = true;
    $('pairError').textContent = message;
    setChildren($('pairCode'));
    $('pairWait').hidden = true;
    $('pairHint').hidden = true;
    $('retry').hidden = true;
    try {
      const pw = password || savedPw() || '';
      const pwParam = pw ? '&pw=' + encodeURIComponent(pw) : '';
      const r = await fetch(base(current) + '/api/pair/request?cid=' + encodeURIComponent(clientId()) + pwParam, { method: 'POST' });
      if (r.status === 429) { finishPairing('Another request is waiting on the phone. Try again in a few seconds.'); return; }
      if (r.status === 401) { const e = await r.json().catch(() => ({})); if (e.error === 'wrong_password') { showPasswordPrompt('Wrong password. Try again.'); return; } throw new Error('unauthorized'); }
      if (!r.ok) throw new Error('request failed');
      const { id, code, expiresInMs } = await r.json();
      // Server accepted the password — persist it now (not before, to avoid saving a wrong password).
      if (password) { const k = pwKey(); if (k) store.set(k, password); }
      setCode(code);
      $('pairHint').hidden = false;
      $('pairWait').hidden = false;
      const deadline = Date.now() + expiresInMs;
      const handlePairState = (s) => {
        if (s.status === 'approved') { stopPairPoll(); store.set(tokenKey(current), s.token); loadVideos(); return true; }
        if (s.status === 'denied') { finishPairing('The phone declined the request.'); return true; }
        if (s.status !== 'pending') { finishPairing('The request expired.'); return true; }
        return false;
      };
      const updateTimer = () => {
        $('pairTimer').textContent = 'This request expires in ' + Math.max(0, Math.round((deadline - Date.now()) / 1000)) + ' s';
      };
      const startPolling = () => {
        if (pairPoll) return;
        const poll = async () => {
          try {
            const res = await fetch(base(current) + '/api/pair/status?id=' + encodeURIComponent(id), { cache: 'no-store' });
            const s = await res.json();
            updateTimer();
            if (handlePairState(s)) return;
            if (Date.now() < deadline + 3000) { pairPoll = setTimeout(poll, 1200); return; }
            finishPairing('The request expired.');
          } catch (_e) { finishPairing('Could not reach the phone.'); }
        };
        pairPoll = setTimeout(poll, 1200);
      };
      updateTimer();
      pairTimerTick = setInterval(() => {
        if (Date.now() >= deadline + 3000) { finishPairing('The request expired.'); return; }
        updateTimer();
      }, 1000);
      if (typeof EventSource !== 'undefined') {
        try {
          const es = new EventSource(base(current) + '/api/pair/stream?id=' + encodeURIComponent(id));
          pairStream = es;
          es.onmessage = (ev) => {
            try { handlePairState(JSON.parse(ev.data)); } catch (_e) {}
          };
          es.onerror = () => {
            if (pairStream === es) { es.close(); pairStream = null; }
            startPolling();
          };
        } catch (_e) {
          startPolling();
        }
      } else {
        startPolling();
      }
    } catch (_e) { finishPairing('Could not reach the phone.'); }
  }

  function handleRevoked(msg = 'Disconnected.') {
    stopRemoteSync();
    videos = [];
    closePlayerNow();
    if (current) store.del(tokenKey(current));
    setChildren($('grid'));
    setChildren($('continue'));
    showPairPrompt(msg);
  }

  async function userDisconnect() {
    if (current && token(current)) {
      try {
        fetch(base(current) + '/api/pair/disconnect?t=' + encodeURIComponent(token(current)), { method: 'POST' }).catch(() => {});
      } catch (_e) {}
    }
    handleRevoked('Disconnected.');
  }

  // ---- videos -----------------------------------------------------------------------------------------
  const KIND_NAMES = { v: 'videos', a: 'music', i: 'photos' };
  // The card id used for watch positions and focus: plain ids stay as they were for videos.
  const pid = v => (kind === 'v' ? '' : kind) + v.id;
  const mediaQuery = () => '?t=' + encodeURIComponent(token(current)) + '&k=' + kind;

  function renderFolders() {
    const names = [...new Set(videos.map(v => v.folder).filter(Boolean))].sort((a, b) => a.localeCompare(b));
    if (!names.includes(folder)) folder = '';
    const box = $('folderTabs');
    setChildren(box);
    box.hidden = names.length < 2;
    if (box.hidden) return;
    for (const name of ['', ...names]) {
      const b = el('button', 'chipbtn' + (name === folder ? ' on' : ''), name || 'All folders');
      b.onclick = () => {
        folder = name;
        for (const c of box.children) c.classList.toggle('on', c === b);
        renderVideos();
      };
      box.append(b);
    }
  }

  async function loadVideos() {
    const seq = ++loadSeq;
    show('videos');
    startRemoteSync();
    $('videoStatus').textContent = '';
    setChildren($('grid'), ...Array.from({ length: 8 }, () => {
      const sk = el('div', 'video skeleton');
      sk.append(el('div', 'thumb'), el('div', 'meta'));
      return sk;
    }));
    try {
      // Videos use the original endpoint so this page still works with older phone builds.
      const path = kind === 'v' ? '/api/videos?' : '/api/list?k=' + kind + '&';
      const r = await fetch(base(current) + path + 't=' + encodeURIComponent(token(current)), { cache: 'no-store' });
      if (seq !== loadSeq) return; // another list was asked for (or the user left) while this one was on its way
      if (r.status === 401) { handleRevoked('Pairing expired.'); return; }
      if (r.status === 403) {
        const e = await r.json().catch(() => ({}));
        if (e.error === 'extras_off' && kind !== 'v') { kind = 'v'; loadVideos(); return; }
        setChildren($('grid'));
        $('videoStatus').textContent = 'The app has no permission to read ' + KIND_NAMES[kind] + '. Allow it on the phone and try again.';
        return;
      }
      if (!r.ok) {
        setChildren($('grid'));
        setStatus('The phone could not list its media (error ' + r.status + ').', loadVideos);
        return;
      }
      const data = await r.json();
      if (seq !== loadSeq) return;
      videos = data.videos || [];
      serverAllowsDownload = data.allow_download !== false;
      pcAppLinks = { win: (data.pc_app_win || '').trim(), linux: (data.pc_app_linux || '').trim() };
      $('btnPcApp').hidden = !(pcAppLinks.win || pcAppLinks.linux);
      $('kindTabs').hidden = !data.extras;
      for (const b of $('kindTabs').children) b.classList.toggle('on', b.dataset.k === kind);
      renderFolders();
      $('videoStatus').textContent = videos.length ? (data.truncated ? 'Showing the newest ' + videos.length + '. Older ones are not listed here.' : '')
        : kind !== 'v' ? 'No ' + KIND_NAMES[kind] + ' found on this phone.'
        : data.scope === 'selected' ? 'Nothing is shared yet. Choose videos in the Caster app, then refresh.'
        : 'No videos found on this phone.';
      renderVideos();
      if (TV) focusCard();
      if (kind === 'v') {
        mergePhoneResume().then(() => { if (seq === loadSeq) renderVideos(); });
      }
    } catch (_e) {
      if (seq !== loadSeq) return;
      setChildren($('grid'));
      setStatus('Could not reach the phone. Is sharing still on?', loadVideos);
    }
  }

  const fmtDuration = ms => {
    const s = Math.round(ms / 1000), h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), sec = s % 60;
    return (h ? h + ':' + pad2(m) : m) + ':' + pad2(sec);
  };
  const fmtSize = b => b >= 1e9 ? (b / 1e9).toFixed(1) + ' GB' : Math.max(1, Math.round(b / 1e6)) + ' MB';

  // Watch positions are kept per phone in this browser: { videoId: { t: seconds, d: duration } }.
  const posKey = () => 'caster.pos.' + current.host;
  const readPositions = () => (current ? store.get(posKey(), {}) : {});

  // The phone remembers where each video was stopped on ANY screen: start here what another screen left off.
  async function mergePhoneResume() {
    try {
      const r = await fetch(base(current) + '/api/resume?t=' + encodeURIComponent(token(current)), { cache: 'no-store' });
      if (!r.ok) return;
      const items = (await r.json()).items || [];
      if (!items.length) return;
      const all = readPositions();
      items.forEach((it, rank) => {
        // The phone hears from every screen, so its point is the latest (the clocks of TVs can't be compared).
        all[it.id] = { t: it.pos, d: it.dur, at: Date.now() - rank }; // newest first, so "continue" keeps that order
      });
      store.set(posKey(), all);
    } catch (_e) { /* an older phone build has no resume list */ }
  }

  // Thumbnails load as they near the screen instead of all at once: a big gallery would otherwise queue
  // hundreds of requests behind the browser's 6-per-host limit and starve the video itself.
  let thumbObserver = null;
  function loadThumb(thumb, url) {
    const img = new Image();
    img.decoding = 'async';
    img.onload = () => { thumb.style.backgroundImage = 'url("' + img.src + '")'; thumb.classList.add('has-img'); };
    img.src = url;
  }
  function observeThumb(thumb, url) {
    if (!('IntersectionObserver' in window)) { loadThumb(thumb, url); return; }
    if (!thumbObserver) {
      thumbObserver = new IntersectionObserver(entries => {
        for (const e of entries) {
          if (!e.isIntersecting) continue;
          thumbObserver.unobserve(e.target);
          loadThumb(e.target, e.target.dataset.src);
        }
      }, { rootMargin: '500px' });
    }
    thumb.dataset.src = url;
    thumbObserver.observe(thumb);
  }

  let visible = [];          // videos currently shown, in order
  const SORTS = {
    new: null,
    name: (a, b) => a.name.localeCompare(b.name, undefined, { numeric: true }),
    long: (a, b) => b.durationMs - a.durationMs,
    big: (a, b) => b.size - a.size,
  };

  function makeCard(v, positions, t) {
    const card = document.createElement('button');
    card.className = 'video';
    card.title = v.name;
    card.dataset.id = pid(v);
    const thumb = el('div', 'thumb');
    observeThumb(thumb, base(current) + '/api/thumb/' + v.id + '?t=' + t + '&k=' + kind);
    thumb.append(icon('play', 'play-badge'));
    if (v.durationMs > 0) thumb.append(el('span', 'duration', fmtDuration(v.durationMs)));
    const enqBtn = el('button', 'enqueue', '+Q');
    enqBtn.setAttribute('aria-label', 'Add to queue');
    enqBtn.setAttribute('title', 'Add to queue');
    enqBtn.onclick = e => { e.stopPropagation(); enqueueVideo(v); };
    thumb.append(enqBtn);
    const saved = positions[pid(v)];
    if (saved && saved.d > 0) {
      const bar = el('div', 'progress');
      const fill = document.createElement('i');
      fill.style.width = Math.min(100, Math.round(saved.t / saved.d * 100)) + '%';
      bar.append(fill);
      thumb.append(bar);
    }
    const meta = el('div', 'meta');
    meta.append(el('div', 'title', v.name), el('div', 'sub', fmtSize(v.size)));
    card.append(thumb, meta);
    card.onclick = () => play(v, visible.slice());
    return card;
  }

  function renderVideos() {
    if (thumbObserver) thumbObserver.disconnect();
    const q = $('filter').value.trim().toLowerCase();
    const grid = $('grid'), strip = $('continue');
    setChildren(grid);
    setChildren(strip);
    const t = encodeURIComponent(token(current));
    const positions = readPositions();
    visible = videos.filter(v => (!folder || v.folder === folder) && (!q || v.name.toLowerCase().includes(q)));
    if (SORTS[$('sort').value]) visible.sort(SORTS[$('sort').value]);
    const noun = { v: 'video', a: 'song', i: 'photo' }[kind];
    $('videoCount').textContent = videos.length ? visible.length + ' ' + noun + (visible.length === 1 ? '' : 's') : '';
    // Saved positions only exist for things that are partly watched, so every one of them is "in progress".
    const resume = kind === 'v' && !q && !folder
      ? videos.filter(v => positions[pid(v)]).sort((a, b) => (positions[pid(b)].at || 0) - (positions[pid(a)].at || 0)).slice(0, 8)
      : [];
    $('continueHeading').hidden = $('continue').hidden = $('allHeading').hidden = !resume.length;
    for (const v of resume) strip.append(makeCard(v, positions, t));
    for (const v of visible) grid.append(makeCard(v, positions, t));
  }

  function focusCard(id) {
    const grid = $('grid');
    // Start on "Continue watching" when there is one: it is the first thing on screen.
    const card = (id && grid.querySelector('.video[data-id="' + id + '"]')) || $('continue').querySelector('.video') ||
      grid.querySelector('.video:not(.skeleton)');
    if (!card) return;
    card.focus({ preventScroll: true });
    card.scrollIntoView({ block: 'center', inline: 'nearest' });
  }

  // ---- player -----------------------------------------------------------------------------------------
  const video = $('video');
  const playerEl = $('player');
  const isOpen = () => playerEl.classList.contains('open');
  let queueIndex = -1, queueOpen = false, settingsOpen = false, uiTimer = null, toastTimer = null;
  let resumeAt = 0, lastSave = 0, currentId = null;
  let knownDurationSec = 0;
  let retryCount = 0, retryTimer = null, silentResume = false;
  const RETRY_DELAYS_MS = [1500, 3000, 6000, 10000];

  // A converted (transcoded) video is a stream with no fixed length that begins at `start`: the browser's own clock counts from
  // that second and its duration is only what has arrived so far. So time and length are kept here against the whole video.
  let streamOffset = 0;
  const isConvertedSrc = () => /[?&](transcode=1|audio=\d|q=[1-9])/.test(video.getAttribute('src') || '');
  const getActualTime = () => streamOffset + (video.currentTime || 0);
  const getActualDuration = () => {
    if (isConvertedSrc() && knownDurationSec > 0) return knownDurationSec;
    if (isFinite(video.duration) && video.duration > 0) return video.duration + streamOffset;
    return knownDurationSec || 0;
  };
  /** Starts [url] (a video address) over, beginning [sec] seconds into the video. */
  const playFrom = (url, sec) => {
    const u = new URL(url, location.href);
    sec = Math.max(0, Math.floor(sec));
    if (sec > 0) u.searchParams.set('start', String(sec)); else u.searchParams.delete('start');
    streamOffset = sec;
    video.src = u.toString();
    video.load();
    safePlay(video);
  };

  const fmtClock = sec => {
    if (!isFinite(sec) || sec < 0) sec = 0;
    const s = Math.floor(sec), h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), r = s % 60;
    return (h ? h + ':' + pad2(m) : m) + ':' + pad2(r);
  };

  function toast(text) {
    const t = $('playerToast');
    t.textContent = text;
    t.classList.add('on');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.classList.remove('on'), 1100);
  }

  let flashTimer = null, rippleTimer = null;
  function flashCenter(iconHtml) {
    const elFlash = $('ytCenterFlash');
    elFlash.innerHTML = iconHtml;
    elFlash.classList.add('on');
    clearTimeout(flashTimer);
    flashTimer = setTimeout(() => elFlash.classList.remove('on'), 320);
  }
  function showRipple(side, text) {
    const r = $(side === 'left' ? 'ytRippleLeft' : 'ytRippleRight');
    r.textContent = text;
    r.classList.add('on');
    clearTimeout(rippleTimer);
    rippleTimer = setTimeout(() => { $('ytRippleLeft').classList.remove('on'); $('ytRippleRight').classList.remove('on'); }, 450);
  }

  function showUi() {
    $('playerUi').classList.remove('idle');
    playerEl.classList.remove('idle');
    clearTimeout(uiTimer);
    if (!video.paused && !settingsOpen && !queueOpen) uiTimer = setTimeout(hideUi, 3200);
  }
  function hideUi() {
    if (video.paused || settingsOpen || queueOpen) return;
    $('playerUi').classList.add('idle');
    playerEl.classList.add('idle');
    $('seek').focus({ preventScroll: true });   // hidden controls must not keep focus, or arrows would move it
  }

  function savePosition(force) {
    const d = getActualDuration(), t = getActualTime();
    if (!currentId || !isFinite(d) || d <= 0) return;
    const now = Date.now();
    if (!force && now - lastSave < 4000) return;
    lastSave = now;
    const all = readPositions();
    if (t < 10 || t > d - 15) delete all[currentId]; else all[currentId] = { t, d, at: Date.now() };
    store.set(posKey(), all);
  }

  let scrubbing = false, scrubFrac = 0;
  function updateTransport() {
    const d = getActualDuration(), t = getActualTime();
    const known = isFinite(d) && d > 0;
    const frac = scrubbing ? scrubFrac : known ? Math.min(1, t / d) : 0;
    $('seekFill').style.width = frac * 100 + '%';
    $('seekKnob').style.left = frac * 100 + '%';
    $('seek').setAttribute('aria-valuetext', fmtClock(t) + ' of ' + fmtClock(d));
    $('tCur').textContent = fmtClock(scrubbing && known ? scrubFrac * d : t);
    $('tDur').textContent = fmtClock(d);
    let buffered = 0;
    if (known) {
      const b = video.buffered;
      const localT = video.currentTime || 0;
      for (let i = 0; i < b.length; i++) {
        if (b.start(i) <= localT + 0.5 && b.end(i) >= localT) {
          buffered = (streamOffset + b.end(i)) / d;
        }
      }
    }
    $('seekBuf').style.width = Math.min(1, buffered) * 100 + '%';
  }

  function updatePlayButton() {
    $('pp').innerHTML = video.paused ? ICONS.play : ICONS.pause;
    if (video.paused) showUi();
  }

  function seekToTime(targetSec) {
    const d = getActualDuration();
    if (!isFinite(d) || d <= 0) return;
    const target = Math.max(0, Math.min(d - 0.5, targetSec));
    if (isConvertedSrc()) {
      // Inside what has already arrived the browser can jump itself; anywhere else the phone starts a new stream there.
      const local = target - streamOffset;
      const b = video.buffered;
      let held = false;
      for (let i = 0; i < b.length; i++) if (local >= b.start(i) && local <= b.end(i) - 0.5) held = true;
      if (held) { video.currentTime = local; } else {
        $('buffering').hidden = false;
        silentResume = true;
        playFrom(video.getAttribute('src'), target);
      }
      updateTransport();
      return;
    }
    video.currentTime = target;
    updateTransport();
  }

  function openVideo(index) {
    const v = playQueue[index];
    if (!v) return;
    clearTimeout(retryTimer);
    retryTimer = null;
    clearTimeout(blackCheck);
    blackCheck = null;
    autoTranscodedId = null;
    retryCount = 0;
    silentResume = false;
    queueIndex = index;
    if (queueOpen) renderQueuePanel();
    settingsOpen = false;
    $('settingsMenu').hidden = true;
    currentId = pid(v);
    resumeAt = (readPositions()[currentId] || {}).t || 0;
    streamOffset = 0;
    knownDurationSec = v.durationMs > 0 ? v.durationMs / 1000 : 0;
    $('playerTitle').textContent = v.name;
    $('playerError').hidden = true;
    $('playerNote').hidden = true;
    $('prev').disabled = index <= 0;
    $('next').disabled = index >= playQueue.length - 1;
    clearSubs();
    const url = mediaUrl(v);
    if (kind === 'i') {
      playerEl.classList.add('photo');
      video.pause(); video.removeAttribute('src'); video.load();
      $('buffering').hidden = true;
      $('photo').hidden = false;
      $('photo').src = url;
      showUi();
      return;
    }
    playerEl.classList.remove('photo');
    $('photo').hidden = true;
    $('photo').removeAttribute('src');
    $('buffering').hidden = false;
    const dl = $('downloadBtn');
    const dlSep = $('smDlSep');
    if (dl) {
      if (kind === 'v' && serverAllowsDownload) {
        dl.hidden = false;
        if (dlSep) dlSep.hidden = false;
        dl.href = url + '&download=1';
        dl.download = v.name;
      } else {
        dl.hidden = true;
        if (dlSep) dlSep.hidden = true;
      }
    }
    if (kind === 'a') video.poster = base(current) + '/api/thumb/' + v.id + mediaQuery(); else video.removeAttribute('poster');
    video.pause();
    if (kind === 'v' && resumeAt > 15 && /[?&]q=[1-9]/.test(url)) {
      // A converted stream cannot be jumped into: begin it at the place to resume from.
      const at = resumeAt;
      resumeAt = 0;
      silentResume = true;
      playFrom(url, at);
    } else {
      video.src = url;
      video.load();
      safePlay(video);
    }
    showUi();
    document.title = v.name + ' · Caster';
    setSession(v);
    if (kind === 'v') { inspectVideo(v); fetchSubs(v); }
  }
  const mediaUrl = v => {
    const q = $('qualitySelect') ? $('qualitySelect').value : '0';
    return base(current) + '/video/' + v.id + mediaQuery() + (q && q !== '0' ? '&q=' + encodeURIComponent(q) : '');
  };

  function play(v, queue) {
    playQueue = queue;
    const index = playQueue.findIndex(x => x.id === v.id);
    history.pushState({ pl: 1 }, '');            // Back closes the player instead of leaving the page
    playerEl.classList.add('open');
    document.body.classList.add('playing');
    updatePlayButton();
    updateTransport();
    openVideo(index);
    $('seek').focus({ preventScroll: true });
    startRemoteSync();
    if (!fsEl()) {
      try {
        const req = playerEl.requestFullscreen || playerEl.webkitRequestFullscreen;
        if (req) Promise.resolve(req.call(playerEl)).catch(() => {});
      } catch (_e) {}
    }
  }

  function renderQueuePanel() {
    const list = $('queueList');
    setChildren(list);
    playQueue.forEach((v, i) => {
      const row = el('div', 'qi' + (i === queueIndex ? ' active' : ''));
      const name = el('span', 'qi-name', v.name);
      const rm = el('button', 'qi-rm', '✕');
      rm.setAttribute('aria-label', 'Remove from queue');
      rm.onclick = e => { e.stopPropagation(); removeFromQueue(i); };
      row.append(name, rm);
      row.onclick = () => openVideo(i);
      list.append(row);
    });
    // scroll active item into view
    const active = list.querySelector('.qi.active');
    if (active) active.scrollIntoView({ block: 'nearest' });
  }

  function removeFromQueue(i) {
    if (i === queueIndex) return; // can't remove what's playing
    playQueue.splice(i, 1);
    if (i < queueIndex) queueIndex--;
    $('next').disabled = queueIndex >= playQueue.length - 1;
    renderQueuePanel();
  }

  function enqueueVideo(v) {
    if (!isOpen()) { play(v, [v]); return; } // nothing playing yet — just start it
    const alreadyAt = playQueue.findIndex(x => x.id === v.id);
    if (alreadyAt >= 0) { toast('Already in queue'); return; }
    playQueue.push(v);
    if (queueOpen) renderQueuePanel();
    $('next').disabled = queueIndex >= playQueue.length - 1;
    toast('Added to queue');
  }

  function closePlayerNow() {
    if (!isOpen()) return;
    queueOpen = false;
    settingsOpen = false;
    $('queuePanel').hidden = true;
    $('settingsMenu').hidden = true;
    savePosition(true);
    const id = currentId;
    video.pause();
    video.removeAttribute('src');
    video.load();
    clearTimeout(uiTimer);
    clearTimeout(blackCheck);
    clearTimeout(retryTimer);
    retryTimer = null;
    retryCount = 0;
    silentResume = false;
    inspectToken++;
    clearSubs();
    $('photo').hidden = true;
    $('photo').removeAttribute('src');
    playerEl.classList.remove('open', 'photo');
    document.body.classList.remove('playing');
    document.title = 'Caster';
    releaseWake();
    if (fsEl()) toggleFullscreen();
    $('playerNote').hidden = true;
    currentId = null;
    renderVideos();                              // refresh the "watched" bars
    focusCard(id);
    syncRemote(false);
  }
  function closePlayer() {
    if (history.state && history.state.pl) history.back(); else closePlayerNow();
  }

  function seekBy(seconds) {
    const d = getActualDuration();
    if (!isFinite(d) || d <= 0) return;
    seekToTime(getActualTime() + seconds);
    showRipple(seconds < 0 ? 'left' : 'right', (seconds < 0 ? '« ' : '') + Math.abs(seconds) + 's' + (seconds > 0 ? ' »' : ''));
    showUi();
  }
  const togglePlay = () => {
    if (video.paused) { safePlay(video); flashCenter(ICONS.play); }
    else { video.pause(); flashCenter(ICONS.pause); }
    showUi();
  };
  const nextVideo = () => { if (queueIndex < playQueue.length - 1) openVideo(queueIndex + 1); };
  const prevVideo = () => { if (queueIndex > 0) openVideo(queueIndex - 1); };

  video.addEventListener('loadedmetadata', () => {
    video.playbackRate = SPEEDS[speedIdx];
    if (resumeAt > 0 && !isConvertedSrc() && resumeAt < video.duration - 15) {
      video.currentTime = resumeAt;
      if (!silentResume) toast('Resumed at ' + fmtClock(resumeAt));
    }
    resumeAt = 0;
    silentResume = false;
    updateTransport();
  });
  video.addEventListener('timeupdate', () => {
    if (!video.paused && video.readyState >= 3) $('buffering').hidden = true;
    if (abLoopA !== null && abLoopB !== null && video.currentTime >= abLoopB) {
      video.currentTime = abLoopA;
    }
    updateTransport();
    savePosition(false);
  });
  video.addEventListener('play', () => { updatePlayButton(); acquireWake(); pushRemoteState(); });
  video.addEventListener('pause', () => { updatePlayButton(); releaseWake(); pushRemoteState(); });
  video.addEventListener('seeked', () => { pushRemoteState(); });
  video.addEventListener('volumechange', () => { pushRemoteState(); });
  video.addEventListener('waiting', () => { $('buffering').hidden = false; });
  video.addEventListener('playing', () => {
    retryCount = 0;
    $('buffering').hidden = true;
    $('playerError').hidden = true;
    showUi();
    watchForBlackScreen();
  });
  video.addEventListener('canplay', () => { $('buffering').hidden = true; });
  const REPEAT_MODES = ['off', 'all', 'one'];
  let repeatIdx = 0;
  if ($('repeatQueue')) {
    $('repeatQueue').onclick = () => {
      repeatIdx = (repeatIdx + 1) % REPEAT_MODES.length;
      const mode = REPEAT_MODES[repeatIdx];
      $('repeatQueue').textContent = 'Repeat: ' + (mode === 'off' ? 'Off' : mode === 'all' ? 'All' : 'One');
      toast('Repeat: ' + mode);
    };
  }
  video.addEventListener('ended', () => {
    savePosition(true);
    const mode = REPEAT_MODES[repeatIdx];
    if (mode === 'one') { video.currentTime = 0; safePlay(video); return; }
    if (queueIndex < playQueue.length - 1) openVideo(queueIndex + 1);
    else if (mode === 'all' && playQueue.length > 0) openVideo(0);
    else closePlayer();
  });
  video.addEventListener('error', () => {
    if (!video.getAttribute('src')) { $('buffering').hidden = true; return; } // cleared on purpose (a photo, or the player closing)
    // MEDIA_ERR_NETWORK (2): the phone went away or stopped sharing; the format is not the problem.
    const lost = !!(video.error && video.error.code === 2);
    const v = playQueue[queueIndex];
    if (lost && remoteFailCount >= 3 && remoteFailSince && Date.now() - remoteFailSince > REMOTE_GONE_MS) {
      handleRevoked('Sharing stopped on phone.');
      return;
    }
    if (lost && isOpen() && v && retryCount < RETRY_DELAYS_MS.length) {
      const waitMs = RETRY_DELAYS_MS[retryCount++];
      const at = getActualTime();
      if (at > 0) resumeAt = at;
      silentResume = true;
      $('buffering').hidden = false;
      $('playerError').hidden = true;
      toast('Connection lost, reconnecting…');
      clearTimeout(retryTimer);
      retryTimer = setTimeout(() => {
        retryTimer = null;
        if (!isOpen() || playQueue[queueIndex] !== v) return;
        const url = mediaUrl(v) + '&r=' + retryCount;
        if (isConvertedSrc()) { const at = resumeAt > 0 ? resumeAt : 0; resumeAt = 0; playFrom((video.getAttribute('src') || url) + '&r=' + retryCount, at); } else {
          streamOffset = 0;
          video.src = url;
          video.load();
          safePlay(video);
        }
      }, waitMs);
      return;
    }
    if (!lost && kind === 'v' && v && switchToTranscode(v)) return;
    $('buffering').hidden = true;
    $('playerError').textContent = lost ? 'The connection to the phone was lost. Go back and open the video again.' : 'This device can\'t play this file.';
    $('playerError').hidden = false;
    if (!lost && kind === 'v' && v) showNote('This device can\'t play this video format.', mediaUrl(v));
    showUi();
  });

  // Remote-control keys. Samsung and LG use numeric key codes for Back and the media keys.
  const BACK_CODES = [4, 27, 461, 10009];
  const isBack = (e, allowBackspace) =>
    e.key === 'Escape' || e.key === 'GoBack' || e.key === 'BrowserBack' || BACK_CODES.includes(e.keyCode) ||
    (allowBackspace && e.key === 'Backspace');
  const isPlayPause = e => ['MediaPlayPause', 'MediaPlay', 'MediaPause'].includes(e.key) || [179, 415, 19, 10252].includes(e.keyCode);
  const isRewind = e => e.key === 'MediaRewind' || [227, 412].includes(e.keyCode);
  const isForward = e => e.key === 'MediaFastForward' || [228, 417].includes(e.keyCode);

  // ---- format check: the phone reports each video's codecs; we ask this browser whether it can show them ----
  const VIDEO_CODECS = {
    'video/avc': ['H.264', 'avc1.640028', 'video/mp4'], 'video/hevc': ['HEVC (H.265)', 'hvc1.1.6.L120.90', 'video/mp4'],
    'video/x-vnd.on2.vp9': ['VP9', 'vp09.00.10.08', 'video/webm'], 'video/x-vnd.on2.vp8': ['VP8', 'vp8', 'video/webm'],
    'video/av01': ['AV1', 'av01.0.08M.08', 'video/mp4'], 'video/mp4v-es': ['MPEG-4 Part 2', 'mp4v.20.9', 'video/mp4'],
    'video/3gpp': ['H.263', 's263', 'video/3gpp'], 'video/dolby-vision': ['Dolby Vision', 'dvh1.05.06', 'video/mp4'],
  };
  const AUDIO_CODECS = {
    'audio/mp4a-latm': ['AAC', 'mp4a.40.2', 'video/mp4'], 'audio/ac3': ['Dolby AC-3', 'ac-3', 'video/mp4'],
    'audio/eac3': ['Dolby E-AC-3', 'ec-3', 'video/mp4'], 'audio/opus': ['Opus', 'opus', 'video/webm'],
    'audio/vorbis': ['Vorbis', 'vorbis', 'video/webm'], 'audio/mpeg': ['MP3', 'mp3', 'video/mp4'],
    'audio/flac': ['FLAC', 'flac', 'video/mp4'], 'audio/3gpp': ['AMR', 'samr', 'video/3gpp'],
    'audio/amr-wb': ['AMR-WB', 'sawb', 'video/3gpp'], 'audio/vnd.dts': ['DTS', 'dtsc', 'video/mp4'],
  };
  const canDecode = ([, codec, container]) => video.canPlayType(container + '; codecs="' + codec + '"') !== '';

  // Returns a user-facing explanation when this browser can't show the video or hear its audio, else null.
  function describeProblem(info) {
    if (info.container && !['video/mp4', 'video/webm', 'video/ogg'].includes(info.container)) {
      return "This browser can't play " + info.container + ' directly.';
    }
    const v = VIDEO_CODECS[info.video], a = AUDIO_CODECS[info.audio];
    const videoBad = info.video && (!v || !canDecode(v));
    const audioBad = info.audio && (!a || !canDecode(a));
    const vName = v ? v[0] : info.video, aName = a ? a[0] : info.audio;
    if (videoBad) {
      return "This browser can't display " + vName + ' video, so the picture will stay black' +
        (audioBad ? ' and the sound may be missing too' : ' (the sound may still play)') + '.';
    }
    if (audioBad) return "This browser can't play this video's " + aName + ' sound, so it may be silent.';
    return null;
  }

  function showNote(text, link) {
    const note = $('playerNote');
    setChildren(note, el('span', null, text + ' Try Chrome or Edge on a computer, or open the link in a player like VLC.'));
    if (link) note.append(el('small', null, link));
    note.hidden = false;
  }

  // ---- subtitles: a .srt/.vtt next to the video or embedded in the video --------------------------------
  let subTrack = null, subsUrl = null, subsToken = 0;
  let subOffsetSec = 0, rawCueTimes = [];
  function applySubOffset(offsetSec) {
    subOffsetSec = offsetSec;
    if ($('smSubOffsetVal')) $('smSubOffsetVal').textContent = (offsetSec > 0 ? '+' : '') + offsetSec.toFixed(1) + 's';
    if (!subTrack || !subTrack.track || !subTrack.track.cues) return;
    const cues = subTrack.track.cues;
    if (rawCueTimes.length !== cues.length) {
      rawCueTimes = Array.from(cues, c => ({ s: c.startTime, e: c.endTime }));
    }
    for (let i = 0; i < cues.length; i++) {
      const baseTimes = rawCueTimes[i];
      if (!baseTimes) continue;
      cues[i].startTime = Math.max(0, baseTimes.s + offsetSec);
      cues[i].endTime = Math.max(cues[i].startTime + 0.1, baseTimes.e + offsetSec);
    }
  }
  function clearSubs() {
    subsToken++;
    subOffsetSec = 0;
    rawCueTimes = [];
    if (subTrack) { subTrack.remove(); subTrack = null; }
    if (subsUrl) { URL.revokeObjectURL(subsUrl); subsUrl = null; }
    $('subs').classList.remove('cc-on');
    if ($('smSubSize')) $('smSubSize').hidden = true;
    if ($('smSubOffset')) $('smSubOffset').hidden = true;
    if ($('smSubOffsetVal')) $('smSubOffsetVal').textContent = '0.0s';
  }
  function attachSubs(vtt) {
    if (subTrack) subTrack.remove();
    if (subsUrl) URL.revokeObjectURL(subsUrl);
    subOffsetSec = 0;
    rawCueTimes = [];
    subsUrl = URL.createObjectURL(new Blob([vtt], { type: 'text/vtt' }));
    subTrack = document.createElement('track');
    subTrack.kind = 'subtitles';
    subTrack.label = 'Subtitles';
    subTrack.src = subsUrl;
    video.append(subTrack);
    subTrack.track.mode = 'showing';
    subTrack.addEventListener('load', () => {
      if (subTrack && subTrack.track && subTrack.track.cues) {
        rawCueTimes = Array.from(subTrack.track.cues, c => ({ s: c.startTime, e: c.endTime }));
      }
    });
    $('subs').classList.add('cc-on');
    if ($('smSubSize')) $('smSubSize').hidden = false;
    if ($('smSubOffset')) $('smSubOffset').hidden = false;
  }
  async function fetchSubs(v) {
    const mine = subsToken;
    try {
      const r = await fetch(base(current) + '/api/sub/' + v.id + mediaQuery(), { cache: 'no-store' });
      if (r.ok && mine === subsToken) {
        const text = await r.text();
        if (mine === subsToken) attachSubs(text); // still the same video after the download
      }
    } catch (_e) { /* no subtitles from the phone; the CC button still lets the viewer pick a file */ }
  }
  function onSubsButton() {
    if (!subTrack) { toast('No subtitles for this video'); return; }
    const on = subTrack.track.mode !== 'showing';
    subTrack.track.mode = on ? 'showing' : 'hidden';
    $('subs').classList.toggle('cc-on', on);
    toast(on ? 'Subtitles on' : 'Subtitles off');
  }

  // ---- phone as remote: report what is playing, run what the phone owner pressed -----------------------
  let remoteActive = false, remoteOk = true, remoteAbort = null;
  let remoteStream = null, remoteStreamOpen = false, remoteFailCount = 0, remoteFailSince = 0, remotePushTimer = null;
  // The phone counts as gone only after it has failed for a while, so a short Wi-Fi hiccup can still be ridden out by the video's own reconnect attempts.
  const REMOTE_GONE_MS = 15000;
  function remoteFailed() {
    if (!remoteFailSince) remoteFailSince = Date.now();
    remoteFailCount++;
    return remoteFailCount >= 3 && Date.now() - remoteFailSince > REMOTE_GONE_MS;
  }
  function remoteRecovered() { remoteFailCount = 0; remoteFailSince = 0; }
  function pushRemoteState() {
    if (!remoteActive || remotePushTimer) return;
    remotePushTimer = setTimeout(() => {
      remotePushTimer = null;
      if (remoteActive) syncRemote(false, false);
    }, 60);
  }
  async function syncRemote(idle, wait = false) {
    if (!current || !token(current) || currentView !== 'videos') { stopRemoteSync(); return false; }
    const v = playQueue[queueIndex];
    const state = idle ? 'idle' : (!isOpen() || !v) ? 'browsing' : kind === 'i' || video.paused ? 'paused' : 'playing';
    let q = '&s=' + state + (wait ? '&wait=1' : '');
    if (state === 'playing' || state === 'paused') {
      q += '&p=' + Math.floor(getActualTime()) + '&d=' + Math.floor(getActualDuration()) +
        '&n=' + encodeURIComponent(v.name) + '&v=' + encodeURIComponent(v.id) + '&k=' + kind + '&vol=' + Math.round((video.muted ? 0 : video.volume) * 100);
    }
    try {
      const ctrl = wait ? new AbortController() : null;
      if (ctrl) remoteAbort = ctrl;
      const r = await fetch(base(current) + '/api/remote?t=' + encodeURIComponent(token(current)) + q, { cache: 'no-store', signal: ctrl ? ctrl.signal : undefined });
      if (r.status === 404) { remoteOk = false; stopRemoteSync(); return false; }   // an older phone build
      if (r.status === 401) {
        handleRevoked('Disconnected by phone.');
        return false;
      }
      if (!r.ok) {
        if (remoteFailed()) handleRevoked('Sharing stopped on phone.');
        return false;
      }
      remoteRecovered();
      for (const c of (await r.json()).cmds || []) runRemoteCommand(c);
      return true;
    } catch (e) {
      if (e && e.name === 'AbortError') return false;
      if (remoteFailed()) handleRevoked('Sharing stopped on phone.');
      return false; /* the phone is momentarily unreachable; the next tick tries again */
    } finally {
      remoteAbort = null;
    }
  }
  function openRemoteStream() {
    if (remoteStream || typeof EventSource === 'undefined' || !current || !token(current)) return;
    try {
      const es = new EventSource(base(current) + '/api/remote/stream?t=' + encodeURIComponent(token(current)));
      es.onopen = () => {
        remoteStreamOpen = true;
        if (remoteAbort) { try { remoteAbort.abort(); } catch (_e) {} remoteAbort = null; }
      };
      es.onmessage = e => {
        remoteRecovered();
        if (e.data) runRemoteCommand(e.data);
      };
      es.onerror = () => {
        remoteStreamOpen = false;
      };
      remoteStream = es;
    } catch (_e) {
      remoteStreamOpen = false;
    }
  }
  async function remoteLoop() {
    while (remoteActive && remoteOk && current && token(current) && currentView === 'videos') {
      if (remoteStreamOpen) {
        await syncRemote(false, false);
        if (!remoteActive) break;
        await new Promise(res => setTimeout(res, 1500));
      } else {
        const ok = await syncRemote(false, true);
        if (!remoteActive) break;
        if (!ok) await new Promise(res => setTimeout(res, 800));
      }
    }
  }
  function startRemoteSync() {
    if (!remoteOk || remoteActive) return;
    remoteRecovered();
    remoteActive = true;
    openRemoteStream();
    remoteLoop();
  }
  function stopRemoteSync() {
    remoteActive = false;
    remoteStreamOpen = false;
    clearTimeout(remotePushTimer);
    remotePushTimer = null;
    if (remoteStream) { try { remoteStream.close(); } catch (_e) {} remoteStream = null; }
    if (remoteAbort) { try { remoteAbort.abort(); } catch (_e) {} remoteAbort = null; }
  }
  $('btnPcApp').onclick = () => {
    if (!pcAppLinks.win && !pcAppLinks.linux) return;
    let modal = document.getElementById('pcAppLinksModal');
    if (!modal) {
      modal = document.createElement('div');
      modal.id = 'pcAppLinksModal';
      modal.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(0,0,0,.68);display:flex;align-items:center;justify-content:center;padding:16px;';
      modal.innerHTML =
        '<div style="background:#141926;color:#f1f3f9;border:1px solid rgba(255,255,255,.14);border-radius:20px;max-width:380px;width:100%;padding:20px;box-shadow:0 18px 48px rgba(0,0,0,.55);font-family:system-ui,-apple-system,sans-serif;">' +
          '<div style="font-size:17px;font-weight:700;margin-bottom:6px;">Caster PC App</div>' +
          '<div style="font-size:13px;color:#9ea6bc;margin-bottom:16px;line-height:1.45;">Download and install Caster on your computer to control mouse, keyboard, and media over Wi-Fi.</div>' +
          '<div style="display:flex;flex-direction:column;gap:10px;">' +
            '<a id="pcAppWinLink" target="_blank" rel="noopener" download style="display:block;text-align:center;padding:12px 14px;border-radius:12px;background:#5b4cf5;color:#fff;font-weight:600;font-size:14px;text-decoration:none;cursor:pointer;">Download for Windows (.exe)</a>' +
            '<a id="pcAppLinuxLink" target="_blank" rel="noopener" download style="display:block;text-align:center;padding:12px 14px;border-radius:12px;background:#1b2232;color:#f1f3f9;border:1px solid rgba(255,255,255,.16);font-weight:600;font-size:14px;text-decoration:none;cursor:pointer;">Download for Linux (.deb)</a>' +
            '<button id="pcAppModalClose" type="button" style="margin-top:4px;padding:9px;border-radius:10px;background:transparent;color:#9ea6bc;border:none;font-size:13px;cursor:pointer;">Close</button>' +
          '</div>' +
        '</div>';
      document.body.appendChild(modal);
      modal.addEventListener('click', e => { if (e.target === modal) modal.style.display = 'none'; });
      modal.querySelector('#pcAppModalClose').onclick = () => { modal.style.display = 'none'; };
    }
    const winA = modal.querySelector('#pcAppWinLink');
    const linuxA = modal.querySelector('#pcAppLinuxLink');
    if (pcAppLinks.win) { winA.href = pcAppLinks.win; winA.style.display = 'block'; } else { winA.style.display = 'none'; }
    if (pcAppLinks.linux) { linuxA.href = pcAppLinks.linux; linuxA.style.display = 'block'; } else { linuxA.style.display = 'none'; }
    modal.style.display = 'flex';
  };
  function runRemoteCommand(c) {
    if (c.startsWith('nav:')) {
      const action = c.slice(4);
      if (isOpen()) {
        if (action === 'back') { closePlayer(); return; }
        const keyMap = { up: 'ArrowUp', down: 'ArrowDown', left: 'ArrowLeft', right: 'ArrowRight', ok: 'Enter' };
        const key = keyMap[action];
        if (key) {
          if (action === 'ok' && document.activeElement && playerEl.contains(document.activeElement) && document.activeElement.id !== 'seek') {
            document.activeElement.click();
          } else {
            handlePlayerKey({ key, repeat: false, ctrlKey: false, metaKey: false, altKey: false });
          }
          showUi();
        }
        return;
      }
      if (action === 'up' || action === 'down' || action === 'left' || action === 'right') {
        spatialMove(action, true);
      } else if (action === 'ok') {
        const cur = document.querySelector('.remote-focus') || document.activeElement;
        const target = cur && cur !== document.body && !$('player').contains(cur) ? cur : document.querySelector('#videos .video, #videos button');
        if (target) { setRemoteFocus(target); target.click(); }
      }
      return;
    }
    if (c.startsWith('play:')) {
      const id = c.slice(5);
      const list = visible.length ? visible : videos;
      const v = list.find(x => String(x.id) === id) || videos.find(x => String(x.id) === id);
      if (v) {
        if (isOpen()) {
          const idx = playQueue.findIndex(x => String(x.id) === id);
          if (idx >= 0) openVideo(idx); else play(v, list);
        } else {
          play(v, list);
        }
      }
      return;
    }
    if (!isOpen()) return; // the player was closed while this command was on its way
    if (c === 'toggle') togglePlay();
    else if (c === 'next') nextVideo();
    else if (c === 'prev') prevVideo();
    else if (c === 'stop') closePlayer();
    else if (c.startsWith('seek:')) seekBy(Number(c.slice(5)) || 0);
    else if (c.startsWith('volume:')) { const x = Number(c.slice(7)); if (isFinite(x)) { video.muted = x <= 0; video.volume = Math.max(0, Math.min(1, x)); } }
    else if (c === 'mute') toggleMute();
    else if (c === 'subs') { if (subTrack) onSubsButton(); else toast('No subtitles for this video'); }
    else if (c === 'fs') toggleFullscreen(true);
    else if (c.startsWith('seekto:')) { seekToTime(Number(c.slice(7)) || 0); showUi(); }
  }

  let inspectToken = 0;
  let audioTracks = [], audioTrackPos = 0;
  let subTracks = [], subTrackPos = 0;
  async function inspectVideo(v) {
    const mine = ++inspectToken;
    audioTracks = [];
    audioTrackPos = 0;
    subTracks = [];
    subTrackPos = 0;
    if ($('smAudioTrack')) $('smAudioTrack').hidden = true;
    if ($('smSubTrack')) $('smSubTrack').hidden = true;
    $('playerNote').hidden = true;
    try {
      const r = await fetch(base(current) + '/api/info/' + v.id + '?t=' + encodeURIComponent(token(current)), { cache: 'no-store' });
      if (!r.ok || mine !== inspectToken) return;
      const info = await r.json();
      if (info.durationMs > 0 && !knownDurationSec) knownDurationSec = info.durationMs / 1000;
      if (Array.isArray(info.tracks)) {
        audioTracks = info.tracks.filter(t => t && t.type === 'audio');
        if (audioTracks.length > 1 && $('smAudioTrack')) {
          $('smAudioTrack').hidden = false;
          const first = audioTracks[0];
          $('smAudioTrackVal').textContent = (first.language || 'Track 1').toUpperCase();
        }
        subTracks = info.tracks.filter(t => t && t.type === 'subtitle');
        if (subTracks.length > 1 && $('smSubTrack')) {
          $('smSubTrack').hidden = false;
          const firstSub = subTracks[0];
          $('smSubTrackVal').textContent = (firstSub.language || 'Track 1').toUpperCase();
        }
      }
      if (describeProblem(info)) {
        switchToTranscode(v);
      }
    } catch (_e) { /* duration is optional */ }
  }

  let autoTranscodedId = null;
  function switchToTranscode(v) {
    if (!isOpen() || kind !== 'v' || !v || playQueue[queueIndex] !== v) return false;
    if (autoTranscodedId === v.id) return false;
    const curSrc = video.getAttribute('src') || '';
    if (!curSrc) return false;
    const u = new URL(curSrc, location.href);
    if (u.searchParams.get('transcode') === '1') return false;
    autoTranscodedId = v.id;
    u.searchParams.set('transcode', '1');
    const at = getActualTime();
    resumeAt = 0;
    silentResume = true;
    $('buffering').hidden = false;
    $('playerError').hidden = true;
    $('playerNote').hidden = true;
    video.pause();
    playFrom(u.toString(), at > 1 ? at : 0);
    return true;
  }

  // Auto-fallback to server transcode when the browser plays audio/timeline with a blank video frame (e.g. HEVC).
  let blackCheck = null;
  function watchForBlackScreen() {
    clearTimeout(blackCheck);
    blackCheck = setTimeout(() => {
      blackCheck = null;
      if (!isOpen() || kind !== 'v' || video.paused) return;
      if (video.readyState >= 2 && (video.videoWidth === 0 || video.videoHeight === 0)) {
        const v = playQueue[queueIndex];
        if (v && !switchToTranscode(v)) {
          showNote("This browser can't display this video's picture.", mediaUrl(v));
        }
      }
    }, 400);
  }

  const TRANSPORT = ['pp', 'prev', 'next', 'subs', 'settingsBtn', 'showQueue', 'fs'];
  function focusId(id) {
    const n = $(id);
    if (n && !n.disabled && n.getClientRects().length) { n.focus({ preventScroll: true }); return true; }
    return false;
  }

  // Returns true when the key was handled (so the caller prevents the browser default).
  function onPlayerKey(e) {
    const active = document.activeElement && document.activeElement.id;
    const inTransport = TRANSPORT.includes(active);
    showUi();
    const key = String(e.key || '');                                       // some TV browsers send no `key`
    if (active === 'vol' && key.startsWith('Arrow')) return false;       // let the volume slider use its arrows
    if (!e.ctrlKey && !e.metaKey && !e.altKey) {
      switch (key.toLowerCase()) {
        case 'f': toggleFullscreen(); return true;
        case 'm': toggleMute(); return true;
        case 'c': if (kind === 'v') onSubsButton(); return true;
        case 'j': seekBy(-10); return true;
        case 'l': seekBy(10); return true;
        case 'k': togglePlay(); return true;
        case 'n': if (e.shiftKey) { nextVideo(); return true; } break;
        case 'p': if (e.shiftKey) { prevVideo(); return true; } break;
      }
    }
    if (isBack(e, true)) {
      if (settingsOpen) { settingsOpen = false; $('settingsMenu').hidden = true; return true; }
      if (queueOpen) { queueOpen = false; $('queuePanel').hidden = true; return true; }
      closePlayer(); return true;
    }
    if (isPlayPause(e)) { togglePlay(); return true; }
    if (isRewind(e)) { seekBy(-30); return true; }
    if (isForward(e)) { seekBy(30); return true; }
    if (e.key === 'MediaTrackNext') { nextVideo(); return true; }
    if (e.key === 'MediaTrackPrevious') { prevVideo(); return true; }
    switch (e.key) {
      case 'ArrowLeft': case 'ArrowRight': {
        const dir = e.key === 'ArrowLeft' ? -1 : 1;
        if (kind === 'i' && !inTransport) { if (dir > 0) nextVideo(); else prevVideo(); return true; }   // photos: flip through
        if (inTransport) {   // moving along the button row
          let i = TRANSPORT.indexOf(active) + dir;
          while (i >= 0 && i < TRANSPORT.length && !focusId(TRANSPORT[i])) i += dir;
        } else {
          seekBy(dir * (e.repeat ? 30 : TV ? 10 : 5));
        }
        return true;
      }
      case 'ArrowUp':
        if (inTransport) focusId('seek'); else if (active === 'seek') focusId('close');
        else if (!TV) { video.muted = false; video.volume = Math.min(1, video.volume + 0.1); toast('Volume ' + Math.round(video.volume * 100) + '%'); }
        return true;
      case 'ArrowDown':
        if (active === 'close') focusId('seek'); else if (active === 'seek' || (TV && !active)) focusId('pp');
        else if (!TV) { video.muted = false; video.volume = Math.max(0, video.volume - 0.1); toast('Volume ' + Math.round(video.volume * 100) + '%'); }
        return true;
      case 'Enter': case ' ':
        if (!active || active === 'seek') { togglePlay(); return true; }
        return false;   // a focused button handles its own Enter
      default:
        return false;
    }
  }

  function setRemoteFocus(el) {
    document.querySelectorAll('.remote-focus').forEach(n => n.classList.remove('remote-focus'));
    if (!el) return;
    el.classList.add('remote-focus');
    el.focus({ preventScroll: true });
    el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'auto' });
  }
  document.addEventListener('pointerdown', () => setRemoteFocus(null), { passive: true });

  // ---- TV spatial navigation ---------------------------------------------------------------------------
  const ARROWS = { ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right' };
  function spatialMove(dir, fromRemote = false) {
    const items = [...document.querySelectorAll('button, input, summary')].filter(n =>
      !n.disabled && n.offsetParent !== null && !n.closest('[hidden]') && !n.closest('#player') && !n.closest('.skeleton'));
    if (!items.length) return false;
    const cur = document.querySelector('.remote-focus') || document.activeElement;
    if (!cur || !items.includes(cur)) {
      if (fromRemote) setRemoteFocus(items[0]); else items[0].focus();
      return true;
    }
    const c = cur.getBoundingClientRect();
    const cx = c.left + c.width / 2, cy = c.top + c.height / 2;
    let best = null, bestScore = Infinity;
    for (const n of items) {
      if (n === cur) continue;
      const r = n.getBoundingClientRect();
      const dx = r.left + r.width / 2 - cx, dy = r.top + r.height / 2 - cy;
      const along = dir === 'left' ? -dx : dir === 'right' ? dx : dir === 'up' ? -dy : dy;
      const across = dir === 'left' || dir === 'right' ? Math.abs(dy) : Math.abs(dx);
      if (along <= 4) continue;                    // not in that direction
      const score = along + across * 2;            // prefer staying in the same row or column
      if (score < bestScore) { best = n; bestScore = score; }
    }
    if (!best) return false;
    if (fromRemote) setRemoteFocus(best);
    else {
      best.focus({ preventScroll: true });
      best.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' });
    }
    return true;
  }

  // ---- player extras: scrubbing, taps, speed, volume, full screen ---------------------------------------
  Object.assign(ICONS, {
    prev: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6h2v12H6zm3.5 6l8.5 6V6z" fill="currentColor" stroke="none"/></svg>',
    next: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 6h2v12h-2zM6 18l8.5-6L6 6z" fill="currentColor" stroke="none"/></svg>',
    subs: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M7 10.5h4M7 14h2.5M12.5 14h4.5M14 10.5h3"/></svg>',
    settings: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.77 1 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>',
    queue: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h12M4 12h12M4 17h8M17 14l4 2.5-4 2.5z"/></svg>',
    volume: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z" fill="currentColor" stroke="none"/><path d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/></svg>',
    muted: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z" fill="currentColor" stroke="none"/><path d="M16 9.5l5 5M21 9.5l-5 5"/></svg>',
    fs: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg>',
  });
  $('prev').innerHTML = ICONS.prev;
  $('next').innerHTML = ICONS.next;
  $('subs').innerHTML = ICONS.subs;
  $('settingsBtn').innerHTML = ICONS.settings;
  $('showQueue').innerHTML = ICONS.queue;
  $('mute').innerHTML = ICONS.volume;
  $('fs').innerHTML = ICONS.fs;

  const seekFrac = e => {
    const r = $('seek').getBoundingClientRect();
    return Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
  };
  const seekEl = $('seek');
  seekEl.addEventListener('pointerdown', e => {
    const d = getActualDuration();
    if (!isFinite(d) || d <= 0) return;
    scrubbing = true;
    seekEl.classList.add('scrubbing');
    scrubFrac = seekFrac(e);
    seekEl.setPointerCapture(e.pointerId);
    updateTransport();
    showUi();
    e.preventDefault();
  });
  seekEl.addEventListener('pointermove', e => {
    const d = getActualDuration();
    if (!isFinite(d) || d <= 0) return;
    const f = seekFrac(e), tip = $('seekTip');
    tip.hidden = false;
    tip.style.left = f * 100 + '%';
    const curV = playQueue[queueIndex];
    if (kind === 'v' && curV && current && token(current)) {
      const thumbUrl = base(current) + '/api/thumb/' + curV.id + '?t=' + encodeURIComponent(token(current));
      tip.innerHTML = '<img src="' + thumbUrl + '" alt="" style="display:block;width:112px;height:64px;object-fit:cover;border-radius:6px;margin-bottom:4px"><span>' + fmtClock(f * d) + '</span>';
    } else {
      tip.textContent = fmtClock(f * d);
    }
    if (scrubbing) { scrubFrac = f; updateTransport(); }
  });
  seekEl.addEventListener('pointerup', () => {
    if (!scrubbing) return;
    scrubbing = false;
    seekEl.classList.remove('scrubbing');
    const d = getActualDuration();
    if (isFinite(d) && d > 0) seekToTime(scrubFrac * d);
    updateTransport();
    showUi();
  });
  seekEl.addEventListener('pointercancel', () => { scrubbing = false; seekEl.classList.remove('scrubbing'); updateTransport(); });
  seekEl.addEventListener('pointerleave', () => { $('seekTip').hidden = true; });

  // One tap plays or pauses; a quick second tap on the left or right side skips 10 s, in the middle it toggles full screen.
  let tapTimer = null;
  video.addEventListener('click', e => {
    if (settingsOpen) { settingsOpen = false; $('settingsMenu').hidden = true; return; }
    if (tapTimer) {
      clearTimeout(tapTimer);
      tapTimer = null;
      const r = video.getBoundingClientRect(), x = (e.clientX - r.left) / r.width;
      if (x < 0.35) seekBy(-10); else if (x > 0.65) seekBy(10); else toggleFullscreen();
      return;
    }
    tapTimer = setTimeout(() => { tapTimer = null; togglePlay(); }, 260);
  });

  const fsEl = () => document.fullscreenElement || document.webkitFullscreenElement;
  function toggleFullscreen(fromRemote = false) {
    try {
      if (fsEl()) {
        const ex = document.exitFullscreen || document.webkitExitFullscreen;
        if (ex) Promise.resolve(ex.call(document)).catch(() => {});
      } else {
        const req = playerEl.requestFullscreen || playerEl.webkitRequestFullscreen;
        if (req) {
          Promise.resolve(req.call(playerEl)).catch(() => {
            if (video.webkitEnterFullscreen) {
              try { video.webkitEnterFullscreen(); return; } catch (_e) {}
            }
            if (fromRemote) {
              playerUi.classList.add('idle');
              toast('Tap F or ⛶ on screen for fullscreen');
            }
          });
        }
      }
    } catch (_e) {
      if (fromRemote) {
        playerUi.classList.add('idle');
        toast('Tap F or ⛶ on screen for fullscreen');
      }
    }
  }
  if (!document.fullscreenEnabled && !document.webkitFullscreenEnabled) $('fs').hidden = true;

  const SPEEDS = [1, 1.25, 1.5, 2, 0.5, 0.75];
  let speedIdx = 0;
  function cycleSpeed() {
    speedIdx = (speedIdx + 1) % SPEEDS.length;
    const r = SPEEDS[speedIdx];
    video.defaultPlaybackRate = r;      // survives the next video, which resets playbackRate to this
    video.playbackRate = r;
    $('smSpeedVal').textContent = r === 1 ? 'Normal' : r + '×';
    toast(r + '× speed');
    showUi();
  }

  const savedVolume = Number(store.get('caster.vol', 1));
  video.volume = savedVolume >= 0 && savedVolume <= 1 ? savedVolume : 1;
  $('vol').value = video.volume;
  function toggleMute() { video.muted = !video.muted; toast(video.muted ? 'Muted' : 'Sound on'); showUi(); }
  video.addEventListener('volumechange', () => {
    const silent = video.muted || video.volume === 0;
    $('vol').value = silent ? 0 : video.volume;
    $('mute').innerHTML = silent ? ICONS.muted : ICONS.volume;
    store.set('caster.vol', video.volume);
  });

  // Keep the screen awake while something plays (computers and tablets would otherwise dim and sleep).
  let wake = null;
  async function acquireWake() {
    try {
      if (!('wakeLock' in navigator) || wake || !isOpen()) return;
      wake = await navigator.wakeLock.request('screen');
      wake.addEventListener('release', () => { wake = null; });
    } catch (_e) { wake = null; }
  }
  function releaseWake() { try { if (wake) wake.release(); } catch (_e) { /* already released */ } wake = null; }
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && isOpen() && !video.paused) acquireWake();
  });

  // Title, cover and play/skip buttons on the lock screen and in the browser's media popup.
  function setSession(v) {
    if (!('mediaSession' in navigator)) return;
    try {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: v.name, artist: 'Caster',
        artwork: [{ src: base(current) + '/api/thumb/' + v.id + mediaQuery(), sizes: '320x180', type: 'image/jpeg' }],
      });
    } catch (_e) { /* artwork is optional */ }
  }
  if ('mediaSession' in navigator) {
    for (const [action, handler] of [['play', () => video.play()], ['pause', () => video.pause()],
      ['seekbackward', () => seekBy(-10)], ['seekforward', () => seekBy(10)],
      ['nexttrack', () => nextVideo()], ['previoustrack', () => prevVideo()]]) {
      try { navigator.mediaSession.setActionHandler(action, handler); } catch (_e) { /* action not supported here */ }
    }
  }

  // A message under the toolbar, optionally with a retry button.
  function setStatus(text, retry) {
    const note = $('videoStatus');
    note.textContent = text;
    if (retry) {
      const b = el('button', 'btn', 'Try again');
      b.style.marginLeft = '12px';
      b.onclick = retry;
      note.append(b);
    }
  }

  // ---- wiring -----------------------------------------------------------------------------------------
  $('scan').onclick = scan;
  $('addForm').onsubmit = addManual;
  $('askApprovalBtn').onclick = () => openPairing();
  $('disconnectBtn').onclick = userDisconnect;
  $('retry').onclick = () => openPairing();
  $('pwSubmit').onclick = () => {
    const pw = $('pwInput').value.trim();
    if (!pw) { $('pwError').textContent = 'Enter a password.'; return; }
    openPairing('', pw);
  };
  $('pwCancel').onclick = () => show('devices');
  $('pwInput').addEventListener('keydown', e => { if (e.key === 'Enter') $('pwSubmit').click(); });
  $('showQueue').onclick = () => {
    settingsOpen = false;
    $('settingsMenu').hidden = true;
    queueOpen = !queueOpen;
    $('queuePanel').hidden = !queueOpen;
    if (queueOpen) renderQueuePanel();
    showUi();
  };
  $('closeQueue').onclick = () => { queueOpen = false; $('queuePanel').hidden = true; };
  $('settingsBtn').onclick = e => {
    e.stopPropagation();
    queueOpen = false;
    $('queuePanel').hidden = true;
    settingsOpen = !settingsOpen;
    $('settingsMenu').hidden = !settingsOpen;
    showUi();
  };
  $('smSpeed').onclick = cycleSpeed;

  // Sleep timer (Off -> 15m -> 30m -> 60m)
  const SLEEP_OPTS = [0, 15, 30, 60];
  let sleepIdx = 0;
  let sleepTimerHandle = null;
  if ($('smSleep')) {
    $('smSleep').onclick = () => {
      if (sleepTimerHandle) { clearTimeout(sleepTimerHandle); sleepTimerHandle = null; }
      sleepIdx = (sleepIdx + 1) % SLEEP_OPTS.length;
      const mins = SLEEP_OPTS[sleepIdx];
      if ($('smSleepVal')) $('smSleepVal').textContent = mins ? mins + ' min' : 'Off';
      if (mins > 0) {
        sleepTimerHandle = setTimeout(() => {
          sleepTimerHandle = null;
          sleepIdx = 0;
          if ($('smSleepVal')) $('smSleepVal').textContent = 'Off';
          try { video.pause(); } catch (_e) {}
          toast('Sleep timer paused playback');
        }, mins * 60 * 1000);
        toast('Sleep timer: ' + mins + ' min');
      } else {
        toast('Sleep timer off');
      }
      showUi();
    };
  }

  // A–B Loop (Off -> Set A -> Looping A→B -> Off)
  let abLoopA = null;
  let abLoopB = null;
  function updateAbLoopLabel() {
    if (!$('smAbLoopVal')) return;
    if (abLoopA === null) $('smAbLoopVal').textContent = 'Off';
    else if (abLoopB === null) $('smAbLoopVal').textContent = fmtTime(abLoopA) + ' → …';
    else $('smAbLoopVal').textContent = fmtTime(abLoopA) + ' → ' + fmtTime(abLoopB);
  }
  function fmtTime(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60);
    return m + ':' + String(s % 60).padStart(2, '0');
  }
  if ($('smAbLoop')) {
    $('smAbLoop').onclick = () => {
      const t = video.currentTime || 0;
      if (abLoopA === null) {
        abLoopA = t;
        abLoopB = null;
        toast('Loop point A set at ' + fmtTime(abLoopA));
      } else if (abLoopB === null) {
        if (t <= abLoopA + 0.5) {
          toast('Move further ahead to set point B');
        } else {
          abLoopB = t;
          toast('Looping ' + fmtTime(abLoopA) + ' → ' + fmtTime(abLoopB));
        }
      } else {
        abLoopA = null;
        abLoopB = null;
        toast('A–B loop off');
      }
      updateAbLoopLabel();
      showUi();
    };
  }
  $('filter').oninput = renderVideos;
  $('refresh').onclick = () => loadVideos();
  $('close').onclick = closePlayer;
  $('pp').onclick = togglePlay;
  $('prev').onclick = prevVideo;
  $('next').onclick = nextVideo;
  $('subs').onclick = onSubsButton;
  $('mute').onclick = toggleMute;
  $('fs').onclick = toggleFullscreen;
  $('vol').oninput = () => { video.muted = false; video.volume = Number($('vol').value); };
  $('sort').onchange = () => { store.set('caster.sort', $('sort').value); renderVideos(); };
  $('photo').onclick = nextVideo;
  $('photo').onerror = () => toast("This browser can't show this picture (its format isn't supported).");
  $('shuffle').onclick = () => {
    if (!visible.length) return;
    const q = visible.slice();
    for (let i = q.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [q[i], q[j]] = [q[j], q[i]]; }
    play(q[0], q);
  };
  if ($('playAll')) {
    $('playAll').onclick = () => {
      if (!visible.length) return;
      play(visible[0], visible.slice());
    };
  }
  const SUB_SIZES = [{ label: 'Small', size: '1.1rem' }, { label: 'Medium', size: '1.4rem' }, { label: 'Large', size: '1.8rem' }];
  let subSizeIdx = 1;
  function cycleSubSize() {
    subSizeIdx = (subSizeIdx + 1) % SUB_SIZES.length;
    const cur = SUB_SIZES[subSizeIdx];
    document.documentElement.style.setProperty('--sub-size', cur.size);
    if ($('smSubSizeVal')) $('smSubSizeVal').textContent = cur.label;
    toast('Subtitle size: ' + cur.label);
    showUi();
  }
  if ($('smSubSize')) $('smSubSize').onclick = cycleSubSize;
  const SUB_OFFSETS = [0, 0.5, 1.0, 2.0, -2.0, -1.0, -0.5];
  let subOffsetIdx = 0;
  if ($('smSubOffset')) {
    $('smSubOffset').onclick = () => {
      subOffsetIdx = (subOffsetIdx + 1) % SUB_OFFSETS.length;
      const off = SUB_OFFSETS[subOffsetIdx];
      applySubOffset(off);
      toast('Subtitle sync: ' + (off > 0 ? '+' : '') + off.toFixed(1) + 's');
      showUi();
    };
  }
  if ($('smAudioTrack')) {
    $('smAudioTrack').onclick = () => {
      if (audioTracks.length < 2 || !video.src) return;
      audioTrackPos = (audioTrackPos + 1) % audioTracks.length;
      const track = audioTracks[audioTrackPos];
      const label = (track.language || ('Track ' + (audioTrackPos + 1))).toUpperCase();
      if ($('smAudioTrackVal')) $('smAudioTrackVal').textContent = label;
      const u = new URL(video.src, location.href);
      u.searchParams.set('audio', String(track.index));
      const t = getActualTime();
      resumeAt = 0;
      silentResume = true;
      playFrom(u.toString(), t > 1 ? t : 0);
      toast('Audio: ' + label);
      showUi();
    };
  }
  if ($('smSubTrack')) {
    $('smSubTrack').onclick = async () => {
      const v = playQueue[queueIndex];
      if (!v || subTracks.length < 2) return;
      subTrackPos = (subTrackPos + 1) % subTracks.length;
      const track = subTracks[subTrackPos];
      const label = (track.language || ('Track ' + (subTrackPos + 1))).toUpperCase();
      if ($('smSubTrackVal')) $('smSubTrackVal').textContent = label;
      const mine = subsToken;
      try {
        const r = await fetch(base(current) + '/api/sub/' + v.id + mediaQuery() + '&track=' + encodeURIComponent(track.index), { cache: 'no-store' });
        if (r.ok && mine === subsToken) {
          const text = await r.text();
          if (mine === subsToken) attachSubs(text);
          toast('Subtitles: ' + label);
        }
      } catch (_e) {}
      showUi();
    };
  }
  for (const b of $('kindTabs').children) b.onclick = () => { if (kind !== b.dataset.k) { kind = b.dataset.k; folder = ''; loadVideos(); } };
  playerEl.addEventListener('mousemove', showUi);
  $('back').onclick = () => { if (history.state && history.state.cv) history.back(); else goDevices(); };

  window.addEventListener('popstate', () => {
    if (isOpen()) { closePlayerNow(); return; }
    if (currentView !== 'devices' && !(history.state && history.state.cv)) goDevices();
  });

  document.addEventListener('keydown', e => {
    if (isOpen()) { if (onPlayerKey(e)) e.preventDefault(); return; }
    const inField = e.target instanceof HTMLInputElement;
    if (!inField && isBack(e, false) && currentView !== 'devices') { e.preventDefault(); $('back').click(); return; }
    if (TV && ARROWS[e.key] && !(inField && (e.key === 'ArrowLeft' || e.key === 'ArrowRight'))) {
      if (spatialMove(ARROWS[e.key])) e.preventDefault();
    }
  });

  async function init() {
    if (history.state) history.replaceState(null, '');   // a reload keeps old entries; start clean
    $('httpsNote').hidden = !SECURE_PAGE;
    $('scanNet').value = store.get('caster.net', '');
    const sort = store.get('caster.sort', 'new');
    $('sort').value = sort in SORTS ? sort : 'new';
    // Served by a phone itself? Then that phone is the device and we can go straight to pairing.
    if (location.protocol === 'http:' || location.protocol === 'https:') {
      const self = await ping(location.host);
      if (self) {
        servedByPhone = true;
        $('httpsNote').hidden = true;
        current = self;
        saveDevice(self);
        renderDevices();
        if (token(self)) loadVideos(); else showPairPrompt();
        return;
      }
    }
    renderDevices();
    show('devices');
  }
  init();

  // ---- Caster Extended Features: Playlists, Watch Party, Quality, Slideshow (100% remote-controllable) ----
  (function initCasterExtras() {
    const plBtn = $('btnPlaylists');
    const plDrawer = $('playlistDrawer');
    const partyBtn = $('btnWatchParty');
    const uploadBtn = $('btnUploadPhone');
    const uploadInput = $('uploadFileInput');
    const zipBtn = $('btnDownloadZip');
    if (zipBtn) {
      zipBtn.onclick = () => {
        if (!current || !curToken()) return;
        const ids = (visible || []).slice(0, 200).map(v => v.id).filter(id => id != null);
        if (!ids.length) {
          toast('No items visible to download');
          return;
        }
        const url = apiBase() + '/api/zip?t=' + encodeURIComponent(curToken()) +
          '&k=' + encodeURIComponent(kind || 'v') +
          '&ids=' + encodeURIComponent(ids.join(','));
        const a = document.createElement('a');
        a.href = url;
        a.download = 'caster-media.zip';
        document.body.appendChild(a);
        a.click();
        a.remove();
        toast('Preparing zip (' + ids.length + ' items)…');
      };
    }
    if (uploadBtn && uploadInput) {
      const uBar = $('uploadStatusBar');
      const uTitle = $('uploadTitle');
      const uCount = $('uploadCount');
      const uPct = $('uploadPct');
      const uFill = $('uploadProgressFill');
      const uDetail = $('uploadDetail');
      const uCancel = $('uploadCancelBtn');
      const uDismiss = $('uploadDismissBtn');
      let activeXhr = null;
      let uploadAborted = false;
      let hideUploadTimer = null;

      const fmtBytes = (b) => {
        if (b >= 1e9) return (b / 1e9).toFixed(2) + ' GB';
        if (b >= 1e6) return (b / 1e6).toFixed(1) + ' MB';
        return Math.max(1, Math.round(b / 1e3)) + ' KB';
      };

      const resetUploadBar = () => {
        if (!uBar) return;
        uBar.hidden = true;
        uBar.classList.remove('is-done', 'is-error');
        if (uFill) uFill.style.width = '0%';
      };

      if (uDismiss) uDismiss.onclick = resetUploadBar;
      if (uCancel) {
        uCancel.onclick = () => {
          uploadAborted = true;
          if (activeXhr) { try { activeXhr.abort(); } catch (_) {} }
        };
      }

      const uploadOne = (file, index, total, totalBytesAll, completedBytesBefore) => new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        activeXhr = xhr;
        const startedAt = performance.now();
        const url = apiBase() + '/api/upload?t=' + encodeURIComponent(curToken()) + '&name=' + encodeURIComponent(file.name);
        xhr.open('POST', url, true);
        xhr.setRequestHeader('Content-Type', file.type || 'application/octet-stream');

        xhr.upload.onprogress = (ev) => {
          if (!ev.lengthComputable || !uBar) return;
          const overallLoaded = completedBytesBefore + ev.loaded;
          const overallPct = totalBytesAll > 0 ? Math.min(100, Math.round((overallLoaded / totalBytesAll) * 100)) : Math.round((ev.loaded / ev.total) * 100);
          const elapsedSec = Math.max(0.1, (performance.now() - startedAt) / 1000);
          const speedBps = ev.loaded / elapsedSec;
          if (uFill) uFill.style.width = overallPct + '%';
          if (uPct) uPct.textContent = overallPct + '%';
          if (uDetail) uDetail.textContent = fmtBytes(ev.loaded) + ' / ' + fmtBytes(ev.total) + ' · ' + fmtBytes(speedBps) + '/s';
        };

        xhr.onload = () => {
          activeXhr = null;
          let res = {};
          try { res = JSON.parse(xhr.responseText || '{}'); } catch (_) {}
          if (xhr.status >= 200 && xhr.status < 300 && res.ok) resolve(res);
          else reject(new Error(res.error || ('HTTP ' + xhr.status)));
        };
        xhr.onerror = () => { activeXhr = null; reject(new Error('Network error')); };
        xhr.onabort = () => { activeXhr = null; reject(new Error('Cancelled')); };
        xhr.send(file);
      });

      uploadBtn.onclick = () => {
        if (!current || !curToken()) return;
        uploadInput.click();
      };
      uploadInput.onchange = async () => {
        const files = Array.from(uploadInput.files || []);
        if (!files.length || !current || !curToken()) return;
        if (hideUploadTimer) { clearTimeout(hideUploadTimer); hideUploadTimer = null; }
        uploadAborted = false;
        const origLabel = uploadBtn.textContent;
        const totalBytesAll = files.reduce((s, f) => s + (f.size || 0), 0);
        let completedBytes = 0;
        let failedCount = 0;
        let lastErr = '';

        if (uBar) {
          uBar.hidden = false;
          uBar.classList.remove('is-done', 'is-error');
          if (uCancel) uCancel.hidden = false;
          if (uDismiss) uDismiss.hidden = true;
          if (uFill) uFill.style.width = '0%';
          if (uPct) uPct.textContent = '0%';
        }

        for (let i = 0; i < files.length; i++) {
          if (uploadAborted) break;
          const f = files[i];
          uploadBtn.textContent = 'Uploading (' + (i + 1) + '/' + files.length + ')…';
          if (uTitle) uTitle.textContent = 'Uploading ' + f.name;
          if (uCount) uCount.textContent = (i + 1) + ' / ' + files.length;
          if (uDetail) uDetail.textContent = 'Starting transfer (' + fmtBytes(f.size || 0) + ')…';
          try {
            await uploadOne(f, i, files.length, totalBytesAll, completedBytes);
            completedBytes += (f.size || 0);
          } catch (e) {
            if (uploadAborted || (e && e.message === 'Cancelled')) break;
            failedCount++;
            lastErr = e.message || String(e);
          }
        }

        uploadInput.value = '';
        if (uCancel) uCancel.hidden = true;
        if (uDismiss) uDismiss.hidden = false;

        if (uploadAborted) {
          uploadBtn.textContent = origLabel;
          if (uBar) uBar.classList.add('is-error');
          if (uTitle) uTitle.textContent = 'Upload cancelled';
          if (uDetail) uDetail.textContent = 'Transfer stopped by user.';
        } else if (failedCount > 0) {
          uploadBtn.textContent = origLabel;
          if (uBar) uBar.classList.add('is-error');
          if (uTitle) uTitle.textContent = failedCount + ' of ' + files.length + ' failed';
          if (uDetail) uDetail.textContent = lastErr || 'Could not upload all files.';
        } else {
          uploadBtn.textContent = 'Uploaded!';
          if (uBar) uBar.classList.add('is-done');
          if (uFill) uFill.style.width = '100%';
          if (uPct) uPct.textContent = '100%';
          if (uTitle) uTitle.textContent = 'Uploaded to phone';
          if (uDetail) uDetail.textContent = files.length + (files.length === 1 ? ' file' : ' files') + ' (' + fmtBytes(totalBytesAll) + ') saved to Caster folder.';
          hideUploadTimer = setTimeout(resetUploadBar, 5000);
          setTimeout(() => { uploadBtn.textContent = origLabel; }, 2200);
        }
      };
    }
    const slideBtn = $('btnSlideshow');
    const qualSel = $('qualitySelect');
    const videoEl = $('video');
    const photoEl = $('photo');
    let partyOn = false;
    let partyTimer = null;
    let partyStream = null;
    let slideTimer = null;

    function apiBase() { return current ? base(current) : ''; }
    function curToken() { return current ? (token(current) || '') : ''; }

    async function refreshPlaylists() {
      if (!current || !curToken()) return;
      try {
        const r = await fetch(apiBase() + '/api/playlists?t=' + encodeURIComponent(curToken()));
        const data = await r.json();
        const list = data.playlists || [];
        plDrawer.innerHTML = '';
        if (!list.length) {
          const empty = document.createElement('div');
          empty.textContent = 'No playlists yet. Create playlists from your phone in Caster.';
          plDrawer.appendChild(empty);
        } else {
          const wrap = document.createElement('div');
          wrap.style.cssText = 'display:flex;flex-wrap:wrap;gap:10px;align-items:center';
          list.forEach(pl => {
            const btn = document.createElement('button');
            btn.className = 'chipbtn';
            btn.textContent = pl.name + ' (' + (pl.items ? pl.items.length : 0) + ')';
            btn.onclick = () => {
              // Only what is in the list on screen can be played; a playlist may hold other kinds too.
              const found = (pl.items || [])
                .map(it => it.kind === kind && videos.find(v => String(v.id) === String(it.id)))
                .filter(Boolean);
              if (found.length) play(found[0], found);
              else toast(pl.items && pl.items.length ? 'Open the tab that holds these files, then try again' : pl.name + ' is empty');
            };
            wrap.appendChild(btn);
          });
          plDrawer.appendChild(wrap);
        }
      } catch (_) {}
    }

    if (plBtn && plDrawer) {
      plBtn.onclick = () => {
        plDrawer.hidden = !plDrawer.hidden;
        plBtn.classList.toggle('on', !plDrawer.hidden);
        if (!plDrawer.hidden) refreshPlaylists();
      };
    }

    const partyLockBtn = $('btnWatchPartyLock');
    const partyReactBar = $('partyReactBar');
    const partyChatInput = $('partyChatInput');
    const partyChatSend = $('partyChatSend');
    let partyLocked = false;
    let lastReactionAt = 0;
    let lastChatId = 0;

    function authHeaders() {
      const tok = curToken();
      return tok ? { 'Authorization': 'Bearer ' + tok } : {};
    }

    function applyWatchPartyState(st) {
      if (!st) return;
      partyLocked = !!st.hostLocked;
      if (partyLockBtn) {
        partyLockBtn.hidden = !st.active;
        partyLockBtn.textContent = partyLocked ? 'Host Lock: On' : 'Host Lock: Off';
        partyLockBtn.classList.toggle('on', partyLocked);
      }
      if (partyReactBar) partyReactBar.hidden = !st.active;
      if (st.reactionAtMs && st.reactionAtMs > lastReactionAt && st.lastReaction) {
        lastReactionAt = st.reactionAtMs;
        toast((st.reactionBy || 'Guest') + ': ' + st.lastReaction);
      }
      if (Array.isArray(st.chat)) {
        for (const m of st.chat) {
          if (m && m.id > lastChatId) {
            lastChatId = m.id;
            toast((m.sender || 'Guest') + ': ' + (m.text || ''));
          }
        }
      }
      if (st.active && videoEl && !videoEl.hidden && isOpen()) {
        const drift = Math.abs((videoEl.currentTime || 0) - (st.positionSec || 0));
        if (drift > 1.8) videoEl.currentTime = st.positionSec;
        if (st.playing && videoEl.paused) videoEl.play().catch(() => {});
        if (!st.playing && !videoEl.paused) videoEl.pause();
      }
    }

    async function pollWatchParty() {
      if (!partyOn || !current || !curToken()) return;
      try {
        const r = await fetch(apiBase() + '/api/party', { headers: authHeaders() });
        const st = await r.json();
        applyWatchPartyState(st);
      } catch (_) {}
    }

    function stopWatchPartySync() {
      if (partyTimer) { clearInterval(partyTimer); partyTimer = null; }
      if (partyStream) { partyStream.close(); partyStream = null; }
    }

    function startWatchPartySync() {
      stopWatchPartySync();
      if (!partyOn || !current || !curToken()) return;
      if (typeof EventSource !== 'undefined') {
        try {
          const es = new EventSource(apiBase() + '/api/party/stream?t=' + encodeURIComponent(curToken()));
          partyStream = es;
          es.onmessage = (ev) => {
            try { applyWatchPartyState(JSON.parse(ev.data)); } catch (_) {}
          };
          es.onerror = () => {
            if (partyStream === es) { es.close(); partyStream = null; }
            if (partyOn && !partyTimer) {
              pollWatchParty();
              partyTimer = setInterval(pollWatchParty, 2000);
            }
          };
          return;
        } catch (_) {}
      }
      pollWatchParty();
      partyTimer = setInterval(pollWatchParty, 2000);
    }

    if (partyLockBtn) {
      partyLockBtn.onclick = async () => {
        if (!current || !curToken()) return;
        const nextAction = partyLocked ? 'unlock' : 'lock';
        try {
          const r = await fetch(apiBase() + '/api/party/sync?action=' + nextAction + '&t=' + encodeURIComponent(curToken()));
          if (r.status === 403) { toast('Locked by Watch Party host'); return; }
          if (r.ok) {
            const st = await r.json();
            partyLocked = !!st.hostLocked;
            partyLockBtn.textContent = partyLocked ? 'Host Lock: On' : 'Host Lock: Off';
            partyLockBtn.classList.toggle('on', partyLocked);
            toast(partyLocked ? 'Watch Party locked to host' : 'Watch Party unlocked');
          }
        } catch (_) {}
      };
    }

    if (partyReactBar) {
      partyReactBar.querySelectorAll('.party-react').forEach(btn => {
        btn.onclick = () => {
          if (!current || !curToken()) return;
          fetch(apiBase() + '/api/party/sync?action=react&emoji=' + encodeURIComponent(btn.dataset.e || ''), { headers: authHeaders() }).catch(() => {});
        };
      });
    }

    function sendPartyChat() {
      if (!current || !curToken() || !partyChatInput) return;
      const msg = partyChatInput.value.trim();
      if (!msg) return;
      partyChatInput.value = '';
      fetch(apiBase() + '/api/party/sync?action=chat&msg=' + encodeURIComponent(msg), { headers: authHeaders() }).catch(() => {});
    }
    if (partyChatSend) partyChatSend.onclick = sendPartyChat;
    if (partyChatInput) partyChatInput.onkeydown = (e) => { if (e.key === 'Enter') sendPartyChat(); };

    if (partyBtn) {
      partyBtn.onclick = () => {
        partyOn = !partyOn;
        partyBtn.textContent = partyOn ? 'Watch Party: On' : 'Watch Party: Off';
        partyBtn.classList.toggle('on', partyOn);
        if (partyLockBtn && !partyOn) partyLockBtn.hidden = true;
        if (partyReactBar && !partyOn) partyReactBar.hidden = true;
        stopWatchPartySync();
        if (partyOn) startWatchPartySync();
      };
    }

    if (qualSel) {
      qualSel.onchange = () => {
        if (!videoEl || !videoEl.src) return;
        const u = new URL(videoEl.src, location.href);
        const q = qualSel.value;
        const curV = playQueue[queueIndex];
        if (q === '0') {
          u.searchParams.delete('q');
          if (!curV || autoTranscodedId !== curV.id) u.searchParams.delete('transcode');
        } else {
          u.searchParams.set('q', q);
        }
        const t = getActualTime();           // counts from the start of the video, also on a converted stream
        if (/[?&](q=[1-9]|transcode=)/.test(u.search)) {
          playFrom(u.toString(), t);
        } else {
          u.searchParams.delete('start');
          streamOffset = 0;
          resumeAt = t > 1 ? t : 0;
          silentResume = true;
          videoEl.src = u.toString();
          videoEl.play().catch(() => {});
        }
      };
    }

    let slideAudio = null;
    function stopSlideAudio() {
      if (slideAudio) { try { slideAudio.pause(); } catch (_) {} slideAudio.src = ''; slideAudio = null; }
    }

    if (slideBtn) {
      const obs = new MutationObserver(() => {
        slideBtn.hidden = (kind !== 'i');
        if (kind !== 'i' && slideTimer) {
          clearInterval(slideTimer); slideTimer = null; slideBtn.textContent = 'Slideshow'; stopSlideAudio();
        }
      });
      obs.observe($('kindTabs'), { attributes: true, subtree: true });
      slideBtn.onclick = async () => {
        if (slideTimer) {
          clearInterval(slideTimer);
          slideTimer = null;
          slideBtn.textContent = 'Slideshow';
          stopSlideAudio();
        } else {
          slideBtn.textContent = 'Stop Slideshow';
          slideTimer = setInterval(() => {
            if (isOpen() && photoEl && !photoEl.hidden && $('next')) $('next').click();
            else if (!isOpen()) stopSlideAudio();
          }, 4000);
          if (current && curToken()) {
            try {
              const mr = await fetch(apiBase() + '/api/list?k=a&t=' + encodeURIComponent(curToken()));
              if (mr.ok) {
                const md = await mr.json();
                const firstTrack = (md.videos || [])[0];
                if (firstTrack && slideTimer) {
                  slideAudio = new Audio(apiBase() + '/video/' + firstTrack.id + '?k=a&t=' + encodeURIComponent(curToken()));
                  slideAudio.loop = true;
                  slideAudio.volume = 0.45;
                  slideAudio.play().catch(() => {});
                }
              }
            } catch (_) {}
          }
        }
      };
    }

    // PWA Service Worker registration
    if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost' || location.hostname === '127.0.0.1')) {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }

    // Picture-in-Picture support
    const pipBtn = $('pipBtn');
    if (pipBtn) {
      if (!document.pictureInPictureEnabled) pipBtn.hidden = true;
      pipBtn.onclick = async () => {
        if (!videoEl || videoEl.hidden) return;
        try {
          if (document.pictureInPictureElement) await document.exitPictureInPicture();
          else await videoEl.requestPictureInPicture();
        } catch (_) { toast('Picture-in-Picture unavailable'); }
      };
    }

    // MediaSession hardware/OS media key integration
    if ('mediaSession' in navigator && videoEl) {
      const updateMeta = () => {
        const titleEl = $('playerTitle');
        try {
          navigator.mediaSession.metadata = new MediaMetadata({
            title: (titleEl && titleEl.textContent) || 'Caster Media',
            artist: 'Caster',
          });
        } catch (_) {}
      };
      videoEl.addEventListener('play', () => { updateMeta(); navigator.mediaSession.playbackState = 'playing'; });
      videoEl.addEventListener('pause', () => { navigator.mediaSession.playbackState = 'paused'; });
      const handlers = {
        play: () => safePlay(videoEl),
        pause: () => videoEl.pause(),
        previoustrack: () => $('prev') && $('prev').click(),
        nexttrack: () => $('next') && $('next').click(),
        seekbackward: () => seekBy(-10),
        seekforward: () => seekBy(10),
      };
      Object.entries(handlers).forEach(([k, fn]) => {
        try { navigator.mediaSession.setActionHandler(k, fn); } catch (_) {}
      });
    }

    // Two-way Shared Files Inbox drawer (GET /api/inbox, POST /api/inbox/delete)
    const inboxBtn = $('btnInbox');
    const inboxDrawer = $('inboxDrawer');
    async function loadInbox() {
      if (!inboxDrawer || !current) return;
      inboxDrawer.innerHTML = 'Loading shared files…';
      try {
        const r = await fetch(base(current) + '/api/inbox' + mediaQuery(), { cache: 'no-store' });
        if (!r.ok) { inboxDrawer.innerHTML = 'Could not load shared files.'; return; }
        const items = await r.json();
        if (!Array.isArray(items) || items.length === 0) {
          inboxDrawer.innerHTML = 'No uploaded files yet.';
          return;
        }
        inboxDrawer.innerHTML = '';
        items.forEach(item => {
          const row = document.createElement('div');
          row.style.cssText = 'display:flex;justify-content:space-between;align-items:center;gap:8px;padding:6px 0;border-bottom:1px solid rgba(128,128,128,0.2)';
          const info = document.createElement('span');
          const kb = Math.max(1, Math.round((item.size || 0) / 1024));
          info.textContent = `${item.name} (${kb} KB)`;
          const del = document.createElement('button');
          del.className = 'chipbtn';
          del.type = 'button';
          del.textContent = 'Delete';
          del.onclick = async () => {
            try {
              const dr = await fetch(
                base(current) + '/api/inbox/delete' + mediaQuery() + '&id=' + encodeURIComponent(item.id),
                { method: 'POST' },
              );
              if (dr.ok) { toast('Deleted ' + item.name); loadInbox(); }
              else toast('Could not delete file');
            } catch (_) { toast('Delete failed'); }
          };
          row.appendChild(info);
          row.appendChild(del);
          inboxDrawer.appendChild(row);
        });
      } catch (_) {
        inboxDrawer.innerHTML = 'Could not load shared files.';
      }
    }
    if (inboxBtn && inboxDrawer) {
      inboxBtn.onclick = () => {
        const show = inboxDrawer.hidden;
        inboxDrawer.hidden = !show;
        inboxBtn.classList.toggle('on', show);
        if (show) loadInbox();
      };
    }

    // Lightweight Audio Visualizer ("Sound bars" toggle in player settings)
    const vizBtn = $('smViz');
    const vizCanvas = $('audioViz');
    const vizVal = $('smVizVal');
    let vizOn = false;
    let vizCtx = null;
    let vizAnalyser = null;
    let vizRaf = 0;
    function drawViz() {
      if (!vizOn || !vizAnalyser || !vizCanvas) return;
      const w = vizCanvas.width = vizCanvas.clientWidth || 320;
      const h = vizCanvas.height = vizCanvas.clientHeight || 120;
      const g = vizCanvas.getContext('2d');
      const data = new Uint8Array(vizAnalyser.frequencyBinCount);
      vizAnalyser.getByteFrequencyData(data);
      g.clearRect(0, 0, w, h);
      const bars = 32;
      const step = Math.max(1, Math.floor(data.length / bars));
      const bw = w / bars;
      for (let i = 0; i < bars; i++) {
        const v = data[i * step] / 255;
        const bh = Math.max(4, v * h);
        g.fillStyle = `rgba(99, 102, 241, ${0.45 + v * 0.5})`;
        g.fillRect(i * bw + 2, h - bh, Math.max(2, bw - 4), bh);
      }
      vizRaf = requestAnimationFrame(drawViz);
    }
    if (vizBtn && vizCanvas && videoEl) {
      vizBtn.onclick = () => {
        vizOn = !vizOn;
        if (vizVal) vizVal.textContent = vizOn ? 'On' : 'Off';
        vizCanvas.hidden = !vizOn;
        if (vizOn) {
          try {
            if (!vizCtx) {
              const AC = window.AudioContext || window.webkitAudioContext;
              vizCtx = new AC();
              const src = vizCtx.createMediaElementSource(videoEl);
              vizAnalyser = vizCtx.createAnalyser();
              vizAnalyser.fftSize = 128;
              src.connect(vizAnalyser);
              vizAnalyser.connect(vizCtx.destination);
            }
            if (vizCtx.state === 'suspended') vizCtx.resume();
            drawViz();
          } catch (_) {
            vizOn = false;
            vizCanvas.hidden = true;
            if (vizVal) vizVal.textContent = 'Off';
            toast('Sound bars unavailable for this stream');
          }
        } else {
          if (vizRaf) cancelAnimationFrame(vizRaf);
        }
      };
    }

    // Smooth Fade (audio crossfade transition on track start)
    const cfBtn = $('smCrossfade');
    const cfVal = $('smCrossfadeVal');
    let cfOn = false;
    let cfTimer = null;
    if (cfBtn && videoEl) {
      cfBtn.onclick = () => {
        cfOn = !cfOn;
        if (cfVal) cfVal.textContent = cfOn ? 'On' : 'Off';
        toast('Smooth fade: ' + (cfOn ? 'On' : 'Off'));
      };
      videoEl.addEventListener('play', () => {
        if (!cfOn) return;
        const target = Math.max(0.05, Number(store.get('caster.vol', 1)) || 1);
        if (cfTimer) clearInterval(cfTimer);
        let step = 0;
        const steps = 12;
        videoEl.volume = 0.05;
        cfTimer = setInterval(() => {
          step++;
          const v = Math.min(target, 0.05 + (target - 0.05) * (step / steps));
          videoEl.volume = v;
          if (step >= steps) { clearInterval(cfTimer); cfTimer = null; }
        }, 120);
      });
    }
  })();
})();
