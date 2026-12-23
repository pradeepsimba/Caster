package mano.algo.caster.server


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

    fun extractToken(session: MediaRequest): String? {
        var bearer: String? = null
        val auth = session.headers["authorization"]?.trim()
        if (!auth.isNullOrEmpty() && auth.startsWith("Bearer ", ignoreCase = true)) {
            bearer = auth.substring(7).trim().takeIf { it.isNotEmpty() }
        }
        var cookie: String? = null
        val cookieHeader = session.headers["cookie"]
        if (!cookieHeader.isNullOrEmpty()) {
            for (part in cookieHeader.split(';')) {
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0 && trimmed.substring(0, eq).trim() == TOKEN_COOKIE) {
                    cookie = trimmed.substring(eq + 1).trim().takeIf { it.isNotEmpty() }
                    break
                }
            }
        }
        val query = session.parameters["t"]?.firstOrNull()?.takeIf { it.isNotEmpty() }
        return pickToken(bearer, query, cookie) { PairingManager.clientOf(it) != null }
    }

    /**
     * Which of the passes a request carries to use. A browser can hold an old pass in its cookie (from an earlier approval that
     * has since been replaced) while the page asks with the new one in the address; the cookie must not win then. The first
     * pass the phone still knows is used; if none is known the first one given, so the answer is still "not allowed".
     */
    internal fun pickToken(bearer: String?, query: String?, cookie: String?, isKnown: (String) -> Boolean): String? {
        val candidates = listOfNotNull(bearer, query, cookie)
        return candidates.firstOrNull(isKnown) ?: candidates.firstOrNull()
    }

    fun extractPcKey(session: MediaRequest): String? {
        val headerKey = session.headers["x-caster-key"]?.trim()
        if (!headerKey.isNullOrEmpty()) return headerKey
        val auth = session.headers["authorization"]?.trim()
        if (!auth.isNullOrEmpty() && auth.startsWith("Bearer ", ignoreCase = true)) {
            val bearer = auth.substring(7).trim()
            if (bearer.isNotEmpty()) return bearer
        }
        return session.parameters["k"]?.firstOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun attachTokenCookie(response: Response, token: String, secure: Boolean = false) {
        val flags = buildString {
            append("$TOKEN_COOKIE=$token; Path=/; HttpOnly; SameSite=Lax")
            if (secure) append("; Secure")
        }
        response.addHeader("Set-Cookie", flags)
    }
}
