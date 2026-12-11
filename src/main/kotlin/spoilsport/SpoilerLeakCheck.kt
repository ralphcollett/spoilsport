package spoilsport

/**
 * Last line of defence: finds anything in generated output that looks like a scoreline ("2-1", "2 – 1").
 * Digits joined to other digits or hyphens (dates such as 2026-12-11) are ignored.
 */
object SpoilerLeakCheck {
    private val scoreline = Regex("""(?<![\d\-–])\d{1,2}\s?[-–]\s?\d{1,2}(?![\d\-–])""")

    fun leaks(content: String): List<String> = scoreline.findAll(content).map { it.value }.toList()

    /** Any of the given video titles appearing in the content, raw or HTML-escaped. */
    fun titles(content: String, titles: Collection<String>): List<String> {
        val haystack = content.lowercase()
        return titles.filter { title ->
            title.isNotBlank() && (title.lowercase() in haystack || title.escaped().lowercase() in haystack)
        }
    }
}

class SpoilerLeakException(page: String, leaks: List<String>) :
    IllegalStateException("Possible spoiler in $page: ${leaks.joinToString()}")
