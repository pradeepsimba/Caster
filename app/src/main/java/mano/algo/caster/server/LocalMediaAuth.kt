package mano.algo.caster.server

import fi.iki.elonen.NanoHTTPD

/**
 * Token and PC-remote key extraction & cookie helpers for [LocalMediaServer].
 *
 * Supports:
 * - `Authorization: Bearer <token>` header (preferred for API calls so tokens stay out of URLs)
 * - `Cookie: caster_token=<token>` (set as `HttpOnly; SameSite=Lax` on pairing approval)
 * - `?t=<token>` query parameter (retained for `<video>`, `<img>`, and legacy clients)
 */
internal object LocalMediaAuth {

    const val TOKEN_COOKIE = "caster_token"

    fun extractToken(session: NanoHTTPD.IHTTPSession): String? {
        val auth = session.headers["authorization"]?.trim()
        if (!auth.isNullOrEmpty() && auth.startsWith("Bearer ", ignoreCase = true)) {
            val bearer = auth.substring(7).trim()
            if (bearer.isNotEmpty()) return bearer
        }
        val cookieHeader = session.headers["cookie"]
        if (!cookieHeader.isNullOrEmpty()) {
            for (part in cookieHeader.split(';')) {
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0 && trimmed.substring(0, eq).trim() == TOKEN_COOKIE) {
                    val value = trimmed.substring(eq + 1).trim()
                    if (value.isNotEmpty()) return value
                }
            }
        }
        return session.parameters["t"]?.firstOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun extractPcKey(session: NanoHTTPD.IHTTPSession): String? {
        val headerKey = session.headers["x-caster-key"]?.trim()
        if (!headerKey.isNullOrEmpty()) return headerKey
        val auth = session.headers["authorization"]?.trim()
        if (!auth.isNullOrEmpty() && auth.startsWith("Bearer ", ignoreCase = true)) {
            val bearer = auth.substring(7).trim()
            if (bearer.isNotEmpty()) return bearer
        }
        return session.parameters["k"]?.firstOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun attachTokenCookie(response: NanoHTTPD.Response, token: String, secure: Boolean = false) {
        val flags = buildString {
            append("$TOKEN_COOKIE=$token; Path=/; HttpOnly; SameSite=Lax")
            if (secure) append("; Secure")
        }
        response.addHeader("Set-Cookie", flags)
    }
}
