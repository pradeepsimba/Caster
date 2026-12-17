package mano.algo.caster.server

/** Pure JVM helpers for building safe, deduplicated ZIP archives of MediaStore items. */
object ZipStreamHelper {
    private val UNSAFE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

    fun parseIdList(raw: String?, maxCount: Int = 200): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',')
            .asSequence()
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it >= 0L }
            .distinct()
            .take(maxCount)
            .toList()
    }

    fun sanitizeEntryName(rawName: String?, fallback: String = "media"): String {
        val base = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.let { UNSAFE_CHARS.replace(it, "_").trim() }
            ?.takeIf { it.isNotEmpty() && it != "." && it != ".." }
            ?: fallback
        return base.take(180)
    }

    fun deduplicateEntryName(rawName: String?, usedNames: MutableSet<String>, fallback: String = "media"): String {
        val clean = sanitizeEntryName(rawName, fallback)
        if (usedNames.add(clean.lowercase())) return clean
        val dot = clean.lastIndexOf('.')
        val stem = if (dot > 0) clean.substring(0, dot) else clean
        val ext = if (dot > 0) clean.substring(dot) else ""
        var idx = 1
        while (true) {
            val candidate = "$stem ($idx)$ext"
            if (usedNames.add(candidate.lowercase())) return candidate
            idx++
        }
    }
}
