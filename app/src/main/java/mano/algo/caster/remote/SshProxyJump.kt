package mano.algo.caster.remote

import android.content.Context

data class JumpHostSpec(
    val host: String,
    val port: Int = 22,
    val username: String = "",
) {
    fun format(): String = buildString {
        if (username.isNotBlank()) append("$username@")
        append(host)
        if (port != 22) append(":$port")
    }
}

/**
 * Parses SSH ProxyJump specifications (`host`, `host:port`, `user@host`, or `user@host:port`)
 * and stores per-profile jump host overrides in private SharedPreferences.
 */
object SshProxyJump {
    private const val PREFS = "caster_jump_hosts"

    fun parse(raw: String): JumpHostSpec? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val at = trimmed.indexOf('@')
        val user = if (at > 0) trimmed.substring(0, at) else ""
        val hostPart = if (at >= 0) trimmed.substring(at + 1) else trimmed
        if (hostPart.isBlank()) return null
        val colon = hostPart.lastIndexOf(':')
        return if (colon > 0 && colon < hostPart.length - 1 && hostPart.indexOf(':') == colon) {
            val port = hostPart.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: 22
            JumpHostSpec(host = hostPart.substring(0, colon).trim(), port = port, username = user.trim())
        } else {
            JumpHostSpec(host = hostPart.trim(), port = 22, username = user.trim())
        }
    }

    fun saveForProfile(context: Context, profileId: String, raw: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val spec = parse(raw)
        if (spec == null) {
            prefs.edit().remove(profileId).apply()
        } else {
            prefs.edit().putString(profileId, spec.format()).apply()
        }
    }

    fun getForProfile(context: Context, profileId: String): JumpHostSpec? {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(profileId, null) ?: return null
        return parse(raw)
    }
}
