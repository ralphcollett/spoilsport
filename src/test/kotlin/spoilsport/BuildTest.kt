package spoilsport

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Build-level tests: the whole Build runs in-process with a fake Fixture gateway and a fixed clock,
 * and assertions are made on the generated site only.
 */
class BuildTest {
    @TempDir
    lateinit var site: Path

    // Thursday 11 December 2026, 10:00 UK time (GMT).
    private val now = Instant.parse("2026-12-11T10:00:00Z")

    @Test
    fun `lists Fixtures from the past 7 days and all of today, and nothing else`() {
        val page = build(
            fixture("six-days-ago", "Arsenal", "Everton", at = "2026-12-05T15:00:00Z"),
            fixture("exactly-7-days", "Fulham", "Aston Villa", at = "2026-12-04T10:00:00Z"),
            fixture("just-over-7-days", "Chelsea", "Wolves", at = "2026-12-04T09:59:00Z"),
            fixture("later-today", "Liverpool", "Spurs", at = "2026-12-11T20:00:00Z"),
            fixture("tomorrow", "Brentford", "Burnley", at = "2026-12-12T00:00:00Z"),
        )

        assertEquals(
            setOf("six-days-ago", "exactly-7-days", "later-today"),
            page.select("[data-fixture-id]").map { it.attr("data-fixture-id") }.toSet(),
        )
    }

    @Test
    fun `every page has the warning-sign favicon`() {
        val fixture = fixture("pl-1", "Arsenal", "Everton", at = "2026-12-10T20:00:00Z")
        val list = build(fixture)
        val watch = Jsoup.parse(WatchPage(UK).render(fixture, PairedVideo("pl-1", "abc123", "sky-sports-premier-league", Instant.parse("2026-12-10T23:00:00Z"))))

        for (page in listOf(list, watch)) {
            val icon = page.selectFirst("head link[rel=icon]")!!
            assertEquals("image/svg+xml", icon.attr("type"))
            assertTrue(icon.attr("href").startsWith("data:image/svg+xml,"), "inlined, so watch pages in fixtures/ get it too")
        }
    }

    @Test
    fun `every page carries the same generic share preview, never a Fixture or video`() {
        val fixture = fixture("pl-1", "Arsenal", "Everton", at = "2026-12-10T20:00:00Z")
        val list = build(fixture)
        val watch = Jsoup.parse(WatchPage(UK).render(fixture, PairedVideo("pl-1", "abc123", "sky-sports-premier-league", Instant.parse("2026-12-10T23:00:00Z"))))

        fun share(page: Document) = page.select("head meta[property^=og:], head meta[name^=twitter:], head meta[name=description]")
            .map { (it.attr("property").ifEmpty { it.attr("name") }) to it.attr("content") }
        assertEquals(share(list), share(watch), "identical on list and watch pages")
        val preview = share(list).toMap()
        assertEquals("Spoilsport", preview["og:title"])
        assertTrue(preview.containsKey("og:description") && preview.containsKey("twitter:card"))
        for (content in preview.values) {
            assertFalse("Arsenal" in content || "Everton" in content || "abc123" in content, content)
        }
        assertEquals("Spoilsport", watch.title(), "the browser tab and bookmarks don't name the Fixture either")
        assertTrue(watch.select("meta[property=og:image], meta[property=og:video], meta[property=og:url]").isEmpty(), "nothing about the video")
    }

    @Test
    fun `every page says it's built for UK viewers and can't guarantee no spoilers`() {
        val fixture = fixture("pl-1", "Arsenal", "Everton", at = "2026-12-10T20:00:00Z")
        val list = build(fixture)
        val watch = Jsoup.parse(WatchPage(UK).render(fixture, PairedVideo("pl-1", "abc123", "sky-sports-premier-league", Instant.parse("2026-12-10T23:00:00Z"))))

        for (page in listOf(list, watch)) {
            assertTrue("UK viewers" in page.selectFirst("footer #notice-uk")!!.text())
            assertTrue("can't guarantee" in page.selectFirst("footer #notice-spoilers")!!.text())
        }
    }

    @Test
    fun `groups by day newest first, labelling today and yesterday`() {
        val page = build(
            fixture("a", "Arsenal", "Everton", at = "2026-12-08T19:45:00Z"),
            fixture("b", "Fulham", "Aston Villa", at = "2026-12-11T20:00:00Z"),
            fixture("c", "Chelsea", "Wolves", at = "2026-12-10T15:00:00Z"),
        )

        assertEquals(listOf("Today", "Yesterday", "Tuesday 8 December"), page.select("section.day > h2").map { it.text() })
    }

    @Test
    fun `groups each day by Competition`() {
        val page = build(
            fixture("pl-1", "Arsenal", "Everton", at = "2026-12-10T15:00:00Z"),
            fixture("lc", "Chelsea", "Wolves", at = "2026-12-10T19:45:00Z", competition = "League Cup"),
            fixture("pl-2", "Fulham", "Aston Villa", at = "2026-12-10T17:30:00Z"),
        )

        val competitions = page.select("section.competition")
        assertEquals(listOf("League Cup", "Premier League"), competitions.map { it.selectFirst("h3")!!.text() })
        assertEquals(listOf("pl-1", "pl-2"), competitions[1].select("[data-fixture-id]").map { it.attr("data-fixture-id") })
    }

    @Test
    fun `shows both teams and kick-off in UK time`() {
        // 22 August 2026 is in British Summer Time (UTC+1).
        val summer = Instant.parse("2026-08-23T09:00:00Z")
        val page = build(fixture("bst", "Arsenal", "Everton", at = "2026-08-22T14:00:00Z"), now = summer)

        val item = page.selectFirst("[data-fixture-id=bst]")!!
        assertEquals("15:00", item.selectFirst(".kick-off")!!.text())
        assertEquals("Arsenal v Everton", item.selectFirst(".teams")!!.text())
    }

    @Test
    fun `labels Postponed and Abandoned Fixtures, and others neutrally`() {
        val page = build(
            fixture("p", "Arsenal", "Everton", at = "2026-12-10T15:00:00Z", status = FixtureStatus.POSTPONED),
            fixture("x", "Fulham", "Aston Villa", at = "2026-12-10T15:00:00Z", status = FixtureStatus.ABANDONED),
            fixture("s", "Chelsea", "Wolves", at = "2026-12-10T15:00:00Z"),
        )

        assertEquals("Postponed", page.selectFirst("[data-fixture-id=p] .state")!!.text())
        assertEquals("Abandoned", page.selectFirst("[data-fixture-id=x] .state")!!.text())
        assertEquals("No Highlights yet", page.selectFirst("[data-fixture-id=s] .state")!!.text())
    }

    @Test
    fun `escapes team names`() {
        val page = build(fixture("e", "Brighton & Hove Albion", "<script>", at = "2026-12-10T15:00:00Z"))

        assertEquals("Brighton & Hove Albion v <script>", page.selectFirst(".teams")!!.text())
        assertTrue(page.select("main script").isEmpty())
    }

    @Test
    fun `refuses to publish a page that contains a scoreline`() {
        val leaky = fixture("leak", "Arsenal 2-1 Chelsea", "Everton", at = "2026-12-10T15:00:00Z")

        assertFailsWith<SpoilerLeakException> { runBuild(listOf(leaky)) }
        assertFalse(Files.exists(site.resolve("index.html")), "nothing should be written when a leak is found")
    }

    @Test
    fun `spoiler-leak check spots scorelines but not dates or kick-off times`() {
        assertEquals(listOf("2-1"), SpoilerLeakCheck.leaks("Arsenal 2-1 Chelsea"))
        assertEquals(listOf("3 – 3"), SpoilerLeakCheck.leaks("drew 3 – 3"))
        assertEquals(emptyList(), SpoilerLeakCheck.leaks("2026-12-11 at 15:00, Tuesday 8 December"))
    }

    private fun build(vararg fixtures: Fixture, now: Instant = this.now): Document {
        runBuild(fixtures.toList(), now)
        assertNoSpoilersInSite(site)
        return Jsoup.parse(site.resolve("index.html").readText())
    }

    private fun runBuild(fixtures: List<Fixture>, now: Instant = this.now) {
        Build(fixtures = { fixtures }, clock = Clock.fixed(now, ZoneOffset.UTC)).run(site)
    }

    private fun fixture(
        id: String,
        home: String,
        away: String,
        at: String,
        competition: String = "Premier League",
        status: FixtureStatus = FixtureStatus.SCHEDULED,
    ) = Fixture(id, home, away, competition, Instant.parse(at), status)
}
