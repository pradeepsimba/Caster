package mano.algo.caster.remote

/**
 * Whether the phone's UDP mouse packets actually reach the PC.
 *
 * UDP has no delivery confirmation, and a PC firewall that drops the packets does it silently, so the mouse would be
 * dead while everything else (which uses the normal channel) still works. The PC app therefore says in every poll
 * whether packets arrive (`udp=1` / `udp=0`). Mouse input goes out over UDP only if the PC did not say `0`, and while
 * it says `0` the phone sends a harmless signed probe packet now and then so the PC can notice when UDP starts working
 * (for example after the firewall was fixed). A PC that says nothing (the older Python app) keeps getting UDP.
 */
class UdpPathState(private val clock: () -> Long = { System.currentTimeMillis() }) {

    @Volatile
    private var reported: Boolean? = null
    private var lastProbeMs = 0L

    /** What the PC said in its latest poll: `true`, `false`, or `null` for "not mentioned". */
    fun report(value: Boolean?) {
        reported = value
    }

    /** Forget everything (another PC became the active one, or the PC went away). */
    fun reset() {
        reported = null
        synchronized(this) { lastProbeMs = 0L }
    }

    /** True if mouse input may be sent over UDP. */
    fun usable(): Boolean = reported != false

    /** True at most once per [PROBE_EVERY_MS], and only while the PC says UDP does not arrive. */
    @Synchronized
    fun shouldProbe(): Boolean {
        if (reported != false) return false
        val now = clock()
        if (now - lastProbeMs < PROBE_EVERY_MS) return false
        lastProbeMs = now
        return true
    }

    companion object {
        const val PROBE_EVERY_MS = 1_500L

        /** The `udp` parameter of the PC's poll: "1" = arrives, "0" = does not, anything else = not mentioned. */
        fun parse(param: String?): Boolean? = when (param?.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }
}
