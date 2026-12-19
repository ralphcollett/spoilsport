package spoilsport

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Renders the Fixture list: one list per Section (men's and women's, see [SectionToggle]), each grouped by day
 * (newest first), then by Competition.
 */
class ListPage(private val today: LocalDate, private val zone: ZoneId = UK) {
    private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)

    fun render(fixtures: List<Fixture>, available: Set<String> = emptySet()): String {
        val body = SectionToggle.ORDER.joinToString("\n") { section ->
            val slug = SectionToggle.slug(section)
            """<div class="section-list" id="section-$slug" data-section="$slug">
              |<h2 class="visually-hidden">${section.escaped()}</h2>
              |${renderSection(fixtures.filter { it.section == section }, available)}
              |</div>""".trimMargin()
        }

        return """
            |<!DOCTYPE html>
            |<html lang="en-GB" data-section="men">
            |<head>
            |<meta charset="utf-8">
            |<meta name="viewport" content="width=device-width, initial-scale=1">
            |<title>Spoilsport</title>
            |${Favicon.link}
            |${SiteNotices.shareMetadata}
            |${SectionToggle.rememberedSectionScript}
            |<style>
            |body { font-family: system-ui, sans-serif; margin: 0 auto; max-width: 40rem; padding: 1rem; line-height: 1.4; }
            |h2 { margin-top: 2rem; border-bottom: 1px solid #ccc; }
            |h3 { font-size: 1rem; color: #555; margin-bottom: 0.25rem; }
            |ul { list-style: none; padding: 0; margin: 0; }
            |li { display: flex; gap: 0.75rem; padding: 0.5rem 0; border-bottom: 1px solid #eee; }
            |.kick-off { font-variant-numeric: tabular-nums; color: #555; }
            |.teams { flex: 1; }
            |.state { color: #777; font-size: 0.9rem; }
            |.state a.watch { font-weight: 600; }
            |.section-list { display: none; }
            |html[data-section="men"] #section-men, html[data-section="women"] #section-women { display: block; }
            |.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
            |${SectionToggle.css}
            |${SiteNotices.css}
            |</style>
            |</head>
            |<body>
            |<header><h1>Spoilsport</h1>
            |${SectionToggle.nav()}
            |</header>
            |<main>
            |$body
            |</main>
            |${SiteNotices.footer}
            |${SectionToggle.script}
            |</body>
            |</html>
            |""".trimMargin()
    }

    private fun renderSection(fixtures: List<Fixture>, available: Set<String>): String {
        val days = fixtures
            .groupBy { it.kickOff.atZone(zone).toLocalDate() }
            .toSortedMap(reverseOrder())
        if (days.isEmpty()) return """<p class="empty">No Fixtures in the last 7 days.</p>"""
        return days.entries.joinToString("\n") { (day, dayFixtures) -> renderDay(day, dayFixtures, available) }
    }

    private fun renderDay(day: LocalDate, fixtures: List<Fixture>, available: Set<String>): String {
        val competitions = fixtures.groupBy { it.competition }.toSortedMap()
        val sections = competitions.entries.joinToString("\n") { (competition, inCompetition) ->
            val items = inCompetition.sortedWith(compareBy({ it.kickOff }, { it.homeTeam }))
                .joinToString("\n") { renderFixture(it, it.id in available) }
            """<section class="competition"><h3>${competition.escaped()}</h3>
              |<ul>
              |$items
              |</ul></section>""".trimMargin()
        }
        return """<section class="day"><h2>${dayLabel(day).escaped()}</h2>
                 |$sections
                 |</section>""".trimMargin()
    }

    private fun renderFixture(fixture: Fixture, isAvailable: Boolean): String {
        val kickOff = fixture.kickOff.atZone(zone).format(timeFormat)
        val state = when {
            fixture.status == FixtureStatus.POSTPONED -> "Postponed"
            fixture.status == FixtureStatus.ABANDONED -> "Abandoned"
            isAvailable -> """<a class="watch" href="${fixture.watchPage.escaped()}">Watch highlights</a>"""
            else -> "No Highlights yet"
        }
        return """<li class="fixture" data-fixture-id="${fixture.id.escaped()}">""" +
            """<span class="kick-off">$kickOff</span>""" +
            """<span class="teams">${fixture.homeTeam.escaped()} v ${fixture.awayTeam.escaped()}</span>""" +
            """<span class="state">$state</span></li>"""
    }

    private fun dayLabel(day: LocalDate): String = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(dayFormat)
    }
}

internal fun String.escaped(): String = buildString {
    for (c in this@escaped) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }
}
