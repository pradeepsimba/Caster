package mano.algo.caster.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * What the PC app sends back for the phone's "PC tools": the process list (task manager), the application list
 * (launcher) and the output of commands, all posted to `POST /api/pc-remote/data` as `{"type": ..., ...}`.
 *
 * The PC only collects the process and application lists while the phone says it is looking at them
 * (`GET /api/pc-remote/features`), so a closed dialog costs the PC nothing.
 */
object PcTools {
    /** 200+ processes do not fit the 16 KB stats limit. */
    const val MAX_DATA_BYTES = 256 * 1024
    private const val MAX_PROCS = 400
    private const val MAX_APPS = 1500
    private const val MAX_LOG = 20
    private const val MAX_OUTPUT_CHARS = 64 * 1024

    data class Proc(val pid: Long, val name: String, val cpu: Double, val mem: Double)

    data class RunEntry(
        val id: String,
        val command: String,
        val output: String = "",
        val exit: Int = 0,
        val timedOut: Boolean = false,
        val truncated: Boolean = false,
        val error: Boolean = false,
        val done: Boolean = false,
    )

    private val _processes = MutableStateFlow<List<Proc>>(emptyList())
    val processes: StateFlow<List<Proc>> = _processes.asStateFlow()

    private val _apps = MutableStateFlow<List<String>>(emptyList())
    val apps: StateFlow<List<String>> = _apps.asStateFlow()

    private val _runLog = MutableStateFlow<List<RunEntry>>(emptyList())
    val runLog: StateFlow<List<RunEntry>> = _runLog.asStateFlow()

    @Volatile private var wantTasks = false
    @Volatile private var wantApps = false

    /** The last lists are kept after a dialog closes, so it opens filled next time and is then refreshed. */
    fun setWantTasks(want: Boolean) {
        wantTasks = want
    }

    fun setWantApps(want: Boolean) {
        wantApps = want
    }

    /** The lists belong to one computer: forget them when the phone leaves it. */
    fun clearLists() {
        _processes.value = emptyList()
        _apps.value = emptyList()
    }

    /** Whether a text field has the keyboard focus on the PC, as far as the PC app can tell. */
    private val _textFocused = MutableStateFlow(false)
    val textFocused: StateFlow<Boolean> = _textFocused.asStateFlow()

    fun featuresJson(): String = """{"tasks":$wantTasks,"apps":$wantApps}"""

    /** Handles one `POST /api/pc-remote/data` body. Unknown or malformed data is ignored. */
    fun onData(body: String) {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return
        when (o.optString("type")) {
            "processes" -> if (wantTasks) _processes.value = parseProcesses(o.optJSONArray("items"))
            "apps" -> if (wantApps) _apps.value = parseApps(o.optJSONArray("items"))
            "run_output" -> onRunOutput(o)
            "text_focus" -> _textFocused.value = o.optBoolean("focused")
        }
    }

    fun parseProcesses(items: JSONArray?): List<Proc> {
        if (items == null) return emptyList()
        val out = ArrayList<Proc>(minOf(items.length(), MAX_PROCS))
        for (i in 0 until minOf(items.length(), MAX_PROCS)) {
            val p = items.optJSONObject(i) ?: continue
            val pid = p.optLong("pid", -1)
            val name = p.optString("name").trim()
            if (pid < 0 || name.isEmpty()) continue
            out.add(Proc(pid, name.take(200), p.optDouble("cpu", 0.0), p.optDouble("mem", 0.0)))
        }
        return out
    }

    fun parseApps(items: JSONArray?): List<String> {
        if (items == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until minOf(items.length(), MAX_APPS)) {
            val n = items.optString(i).trim()
            if (n.isNotEmpty()) out.add(n.take(300))
        }
        return out
    }

    private fun onRunOutput(o: JSONObject) {
        val id = o.optString("id")
        if (id.isEmpty()) return
        val list = _runLog.value
        val existing = list.firstOrNull { it.id == id } ?: return // only answers to commands this phone sent
        val updated = existing.copy(
            output = o.optString("output").take(MAX_OUTPUT_CHARS),
            exit = o.optInt("exit", 0),
            timedOut = o.optBoolean("timedOut", false),
            truncated = o.optBoolean("truncated", false),
            error = o.optBoolean("error", false),
            done = true,
        )
        _runLog.value = list.map { if (it.id == id) updated else it }
    }

    // ---- what the phone sends ----

    /** The URI if [text] is a plain http(s) link the PC may open, else null. */
    fun validWebLink(text: String): String? {
        val s = text.trim()
        if (s.isEmpty() || s.length > 2048) return null
        val uri = runCatching { URI(s) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return s
    }

    /** Sends the link to the PC. Returns false if it is not an http(s) link. */
    fun openLinkOnPc(text: String): Boolean {
        val link = validWebLink(text) ?: return false
        PcWifiFileBridge.sendOpenUrl(link)
        return true
    }

    fun launchOnPc(appName: String) {
        if (appName.isNotBlank()) PcWifiFileBridge.sendLaunchApp(appName.trim())
    }

    fun killOnPc(pid: Long) {
        if (pid <= 0) return
        PcWifiFileBridge.sendKillProcess(pid)
        // Gone from the list at once; the PC's next report puts it back if it did not close.
        _processes.value = _processes.value.filterNot { it.pid == pid }
    }

    private val idChars = ('a'..'z') + ('0'..'9')

    /** Sends a command line to run once on the PC and tracks its output in [runLog]. Returns the entry's id. */
    fun runOnPc(commandLine: String): String? {
        val command = commandLine.trim().replace('\r', ' ').replace('\n', ' ')
        if (command.isEmpty() || command.length > 4000) return null
        val id = (1..10).map { idChars.random() }.joinToString("")
        _runLog.value = (listOf(RunEntry(id = id, command = command)) + _runLog.value).take(MAX_LOG)
        PcWifiFileBridge.sendRunCommand(id, command)
        return id
    }

    fun clearRunLog() {
        _runLog.value = emptyList()
    }
}
