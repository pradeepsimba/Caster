"""Minimal pure-Python QR Code encoder (Byte mode, ECC Level L, Versions 1-10) for Tkinter Canvas."""

# GF(256) with primitive polynomial 0x11D
_EXP = [0] * 512
_LOG = [0] * 256
_x = 1
for _i in range(255):
    _EXP[_i] = _x
    _LOG[_x] = _i
    _x <<= 1
    if _x & 0x100:
        _x ^= 0x11D
for _i in range(255, 512):
    _EXP[_i] = _EXP[_i - 255]

# (version, total_codewords, data_codewords_L, ec_codewords_per_block_L, num_blocks_L, alignment_positions)
_VERSIONS = [
    (1, 26, 19, 7, 1, []),
    (2, 44, 34, 10, 1, [6, 18]),
    (3, 70, 55, 15, 1, [6, 22]),
    (4, 100, 80, 20, 1, [6, 26]),
    (5, 134, 108, 26, 1, [6, 30]),
    (6, 172, 136, 18, 2, [6, 34]),
    (7, 196, 156, 20, 2, [6, 22, 38]),
    (8, 242, 194, 24, 2, [6, 24, 42]),
    (9, 292, 232, 30, 2, [6, 26, 46]),
    (10, 346, 274, 18, 4, [6, 28, 50]),
]


def _gf_mul(a: int, b: int) -> int:
    if a == 0 or b == 0:
        return 0
    return _EXP[_LOG[a] + _LOG[b]]


def _rs_gen_poly(degree: int) -> list[int]:
    poly = [1]
    for i in range(degree):
        nxt = [0] * (len(poly) + 1)
        factor = _EXP[i]
        for j, c in enumerate(poly):
            nxt[j] ^= c
            nxt[j + 1] ^= _gf_mul(c, factor)
        poly = nxt
    return poly


def _rs_encode(data: list[int], ec_len: int) -> list[int]:
    gen = _rs_gen_poly(ec_len)
    rem = list(data) + [0] * ec_len
    for i in range(len(data)):
        coef = rem[i]
        if coef != 0:
            for j in range(len(gen)):
                rem[i + j] ^= _gf_mul(gen[j], coef)
    return rem[len(data) :]


def _format_bits(mask: int) -> int:
    # ECC Level L = 01 -> 5-bit data = (01 << 3) | mask
    data = (1 << 3) | mask
    rem = data << 10
    poly = 0x537
    for bit in range(14, 9, -1):
        if rem & (1 << bit):
            rem ^= poly << (bit - 10)
    return ((data << 10) | rem) ^ 0x5412


def _version_bits(ver: int) -> int:
    rem = ver << 12
    poly = 0x1F25
    for bit in range(17, 11, -1):
        if rem & (1 << bit):
            rem ^= poly << (bit - 12)
    return (ver << 12) | rem


def encode_qr(text: str) -> list[list[bool]]:
    raw = text.encode("utf-8")
    ver_info = None
    for v in _VERSIONS:
        # 4 bits mode + 8/16 bits len + data + 4 bits terminator
        len_bits = 8 if v[0] <= 9 else 16
        cap_bits = v[2] * 8
        needed = 4 + len_bits + len(raw) * 8
        if needed <= cap_bits:
            ver_info = v
            break
    if ver_info is None:
        raise ValueError("Payload too long for QR v1-10")

    ver, _, data_cw, ec_per_blk, num_blks, align = ver_info
    size = ver * 4 + 17

    # Build bit stream
    bits: list[int] = []

    def push(val: int, width: int):
        for b in range(width - 1, -1, -1):
            bits.append((val >> b) & 1)

    push(0b0100, 4)  # Byte mode
    push(len(raw), 8 if ver <= 9 else 16)
    for byte in raw:
        push(byte, 8)
    rem_bits = data_cw * 8 - len(bits)
    push(0, min(4, rem_bits))
    while len(bits) % 8 != 0:
        bits.append(0)
    pad_bytes = [0xEC, 0x11]
    idx = 0
    while len(bits) < data_cw * 8:
        push(pad_bytes[idx % 2], 8)
        idx += 1

    codewords = [0] * data_cw
    for i in range(data_cw):
        v = 0
        for b in range(8):
            v = (v << 1) | bits[i * 8 + b]
        codewords[i] = v

    # Split into blocks and compute ECC
    short_len = data_cw // num_blks
    long_cnt = data_cw % num_blks
    blocks: list[list[int]] = []
    ecs: list[list[int]] = []
    pos = 0
    for b in range(num_blks):
        blen = short_len + (1 if b >= num_blks - long_cnt else 0)
        blk = codewords[pos : pos + blen]
        pos += blen
        blocks.append(blk)
        ecs.append(_rs_encode(blk, ec_per_blk))

    interleaved: list[int] = []
    max_blk = max(len(b) for b in blocks)
    for i in range(max_blk):
        for blk in blocks:
            if i < len(blk):
                interleaved.append(blk[i])
    for i in range(ec_per_blk):
        for ec in ecs:
            interleaved.append(ec[i])

    all_bits: list[int] = []
    for cw in interleaved:
        for b in range(7, -1, -1):
            all_bits.append((cw >> b) & 1)

    # Matrix setup
    grid = [[False] * size for _ in range(size)]
    func = [[False] * size for _ in range(size)]

    def set_func(r: int, c: int, val: bool):
        grid[r][c] = val
        func[r][c] = True

    def place_finder(r0: int, c0: int):
        for dr in range(-1, 8):
            for dc in range(-1, 8):
                r, c = r0 + dr, c0 + dc
                if 0 <= r < size and 0 <= c < size:
                    in_outer = 0 <= dr <= 6 and 0 <= dc <= 6
                    on_border = dr in (0, 6) or dc in (0, 6)
                    in_inner = 2 <= dr <= 4 and 2 <= dc <= 4
                    set_func(r, c, in_outer and (on_border or in_inner))

    place_finder(0, 0)
    place_finder(0, size - 7)
    place_finder(size - 7, 0)

    # Alignment patterns
    for r in align:
        for c in align:
            if func[r][c]:
                continue
            for dr in range(-2, 3):
                for dc in range(-2, 3):
                    set_func(r + dr, c + dc, max(abs(dr), abs(dc)) != 1)

    # Timing patterns
    for i in range(8, size - 8):
        val = i % 2 == 0
        if not func[6][i]:
            set_func(6, i, val)
        if not func[i][6]:
            set_func(i, 6, val)

    # Dark module + reserve format/version areas
    set_func(size - 8, 8, True)
    for i in range(9):
        if not func[8][i]:
            set_func(8, i, False)
        if not func[i][8]:
            set_func(i, 8, False)
    for i in range(8):
        if not func[8][size - 1 - i]:
            set_func(8, size - 1 - i, False)
        if not func[size - 1 - i][8]:
            set_func(size - 1 - i, 8, False)

    if ver >= 7:
        vbits = _version_bits(ver)
        for i in range(18):
            bit = bool((vbits >> i) & 1)
            r, c = i // 3, size - 11 + (i % 3)
            set_func(r, c, bit)
            set_func(c, r, bit)

    # Place data bits (mask 0: (r + c) % 2 == 0)
    mask = 0
    bit_idx = 0
    up = True
    col = size - 1
    while col > 0:
        if col == 6:
            col -= 1
        rows = range(size - 1, -1, -1) if up else range(size)
        for row in rows:
            for dc in (0, -1):
                c = col + dc
                if not func[row][c]:
                    b = all_bits[bit_idx] if bit_idx < len(all_bits) else 0
                    bit_idx += 1
                    if (row + c) % 2 == 0:
                        b ^= 1
                    grid[row][c] = bool(b)
        up = not up
        col -= 2

    # Write format info for mask 0
    fmt = _format_bits(mask)
    for i in range(15):
        bit = bool((fmt >> i) & 1)
        if i < 6:
            grid[i][8] = bit
        elif i < 8:
            grid[i + 1][8] = bit
        else:
            grid[size - 15 + i][8] = bit

        if i < 8:
            grid[8][size - 1 - i] = bit
        elif i < 9:
            grid[8][7] = bit
        else:
            grid[8][14 - i] = bit

    return grid
