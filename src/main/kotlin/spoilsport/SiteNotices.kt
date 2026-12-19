package spoilsport

/**
 * What every page says about the site itself: the notices that set expectations (built for UK viewers, ADR 0001;
 * reduces spoilers but can't guarantee none) and the share preview. The preview is identical on every page, so a
 * shared link never shows a played Fixture's team names or anything about a video.
 */
object SiteNotices {
    const val SHARE_TITLE = "Spoilsport"
    const val SHARE_DESCRIPTION = "Football highlights without the score. Catch up on the last week's Fixtures without spoilers."

    val shareMetadata: String = listOf(
        """<meta name="description" content="$SHARE_DESCRIPTION">""",
        """<meta property="og:type" content="website">""",
        """<meta property="og:site_name" content="$SHARE_TITLE">""",
        """<meta property="og:title" content="$SHARE_TITLE">""",
        """<meta property="og:description" content="$SHARE_DESCRIPTION">""",
        """<meta name="twitter:card" content="summary">""",
        """<meta name="twitter:title" content="$SHARE_TITLE">""",
        """<meta name="twitter:description" content="$SHARE_DESCRIPTION">""",
    ).joinToString("\n")

    val css = """footer.notices { margin-top: 2.5rem; padding-top: 0.75rem; border-top: 1px solid #ddd; color: #666; font-size: 0.85rem; }
        |footer.notices p { margin: 0.25rem 0; }""".trimMargin()

    val footer = """<footer class="notices">
        |<p id="notice-uk">Spoilsport is built for UK viewers. Highlights may not play in other countries.</p>
        |<p id="notice-spoilers">It reduces spoilers but can't guarantee none: a score can still slip through in a video or on YouTube's player.</p>
        |</footer>""".trimMargin()
}
