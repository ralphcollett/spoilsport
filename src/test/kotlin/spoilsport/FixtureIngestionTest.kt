package spoilsport

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fixture Ingestion against ESPN scoreboard responses recorded for 5–13 December 2026 (trimmed, scores removed),
 * using the real sections.json. Dates with nothing recorded answer 404, which counts as no Fixtures.
 */
class FixtureIngestionTest {
    @TempDir lateinit var site: Path

    // Sunday 13 December 2026, 10:00 UK: today's Fixtures haven't kicked off; the window starts 6 Dec 10:00.
    private val now = Instant.parse("2026-12-13T10:00:00Z")
    private val base = "https://site.api.espn.com/apis/site/v2/sports/soccer"

    /** Serves recorded scoreboards; [overrides] replace a "league/yyyyMMdd" response. */
    private class RecordedEspn(private val overrides: Map<String, String> = emptyMap()) : Http {
        val requested = mutableListOf<String>()

        override fun get(url: String): String? {
            requested += url
            val league = url.substringAfter("/soccer/").substringBefore("/scoreboard")
            val date = url.substringAfter("dates=")
            return overrides["$league/$date"]
                ?: FakeHttp::class.java.classLoader.getResource("espn/$league-$date.json")?.readText()
        }
    }

    @Test
    fun `lists every Featured Team's Fixtures in the window, across leagues and cups`() {
        val list = build(RecordedEspn())

        assertEquals("Tottenham Hotspur v Arsenal", list.teams("espn-401879209"), "Premier League, 6 Dec 16:30")
        assertEquals("Chelsea v London City Lionesses", list.teams("espn-401902848"), "WSL")
        assertEquals("Arsenal v Real Madrid", list.teams("espn-401915367"), "Champions League v a non-Featured side")
        assertEquals("Jagiellonia Bialystok v Crystal Palace", list.teams("espn-401915496"), "Europa League away")
        assertEquals("Crystal Palace v Manchester United", list.teams("espn-401879207"), "today, not yet played")
    }

    @Test
    fun `leaves out Fixtures without a Featured Team, and those outside the window`() {
        val list = build(RecordedEspn())

        assertNull(list.fixture("espn-401915284"), "Bayern Munich v Slavia Prague")
        assertNull(list.fixture("espn-401934671"), "Women's FA Cup, Nottingham Forest v Sunderland: not WSL teams")
        assertNull(list.fixture("espn-401934699"), "Fulham v Watford in the Women's FA Cup is not the men's Featured Team")
        assertNull(list.fixture("espn-401879213"), "Chelsea v Liverpool kicked off on 5 Dec, before the window")
    }

    @Test
    fun `names Competitions as configured`() {
        val fixtures = gateway(RecordedEspn()).fixtures(CatchUpWindow.at(now)).associateBy { it.id }

        assertEquals("Premier League", fixtures.getValue("espn-401879209").competition)
        assertEquals("WSL", fixtures.getValue("espn-401902848").competition)
        assertEquals("Champions League", fixtures.getValue("espn-401915367").competition)
    }

    @Test
    fun `puts each Fixture in its Competition's Section`() {
        val fixtures = gateway(RecordedEspn()).fixtures(CatchUpWindow.at(now)).associateBy { it.id }

        assertEquals(Sections.MEN, fixtures.getValue("espn-401879209").section, "Premier League")
        assertEquals(Sections.MEN, fixtures.getValue("espn-401915367").section, "Champions League")
        assertEquals(Sections.WOMEN, fixtures.getValue("espn-401902848").section, "WSL")
    }

    @Test
    fun `cached Fixtures take their Section and Competition name from the configuration`() {
        build(RecordedEspn())
        val cachedBeforeSections = state().let { st ->
            st.copy(fixtureDays = st.fixtureDays.map { day -> day.copy(fixtures = day.fixtures.map { it.copy(section = Sections.MEN, competition = "old name") }) })
        }
        val list = build(RecordedEspn(), now = now.plus(Duration.ofHours(1)), previous = cachedBeforeSections)

        val wsl = list.selectFirst("#section-women [data-fixture-id=espn-401902851]")
        assertTrue(wsl != null, "a settled WSL day from the cache is in the women's list")
        assertTrue("old name" !in list.select("h3").map { it.text() })
    }

    @Test
    fun `lists each Section's Fixtures and Competitions on its own`() {
        val list = build(RecordedEspn())
        val men = list.selectFirst("#section-men")!!
        val women = list.selectFirst("#section-women")!!

        assertTrue(men.selectFirst("[data-fixture-id=espn-401879209]") != null, "Premier League in the men's list")
        assertNull(women.selectFirst("[data-fixture-id=espn-401879209]"))
        assertTrue(women.selectFirst("[data-fixture-id=espn-401902848]") != null, "WSL in the women's list")
        assertNull(men.selectFirst("[data-fixture-id=espn-401902848]"))
        assertEquals(setOf("WSL"), women.select("section.competition h3").map { it.text() }.toSet())
        assertTrue("WSL" !in men.select("section.competition h3").map { it.text() })
        assertEquals("men", list.selectFirst("html")!!.attr("data-section"), "men's by default")
        assertEquals(listOf("Men's", "Women's"), list.select("nav.section-toggle button").map { it.text() })
    }

    @Test
    fun `marks Postponed and Abandoned Fixtures`() {
        val http = RecordedEspn(
            mapOf(
                "eng.1/20261212" to scoreboard(event("401878743", "2026-12-12T15:00Z", "STATUS_POSTPONED", "364" to "Liverpool", "357" to "Leeds United")),
                "eng.w.1/20261211" to scoreboard(event("401902851", "2026-12-11T19:00Z", "STATUS_ABANDONED", "19972" to "Everton", "19973" to "Arsenal")),
            ),
        )
        val list = build(http)

        assertEquals("Postponed", list.state("espn-401878743"))
        assertEquals("Abandoned", list.state("espn-401902851"))
    }

    @Test
    fun `a Postponed Fixture moves to its new date when rescheduled`() {
        val postponed = scoreboard(event("401878743", "2026-12-12T15:00Z", "STATUS_POSTPONED", "364" to "Liverpool", "357" to "Leeds United"))
        val firstRun = build(RecordedEspn(mapOf("eng.1/20261212" to postponed)), now = now.plus(Duration.ofDays(1)).minus(Duration.ofHours(8)))
        assertEquals("Postponed", firstRun.state("espn-401878743"))

        // Later that week it's rearranged for the Wednesday; 12 Dec is settled and comes from the state.
        val rearranged = scoreboard(event("401878743", "2026-12-16T19:30Z", "STATUS_SCHEDULED", "364" to "Liverpool", "357" to "Leeds United"))
        val later = Instant.parse("2026-12-16T18:00:00Z")
        val list = build(RecordedEspn(mapOf("eng.1/20261212" to postponed, "eng.1/20261216" to rearranged)), now = later, previous = state())

        val fixture = list.fixture("espn-401878743")!!
        assertEquals("No Highlights yet", fixture.selectFirst(".state")!!.text())
        assertEquals("19:30", fixture.selectFirst(".kick-off")!!.text())
        assertEquals(1, list.select("[data-fixture-id=espn-401878743]").size)
    }

    @Test
    fun `a later run reuses settled dates and only asks about today and yesterday's played Fixtures`() {
        val first = RecordedEspn()
        build(first)
        val competitions = Config.sections().sumOf { it.competitions.size }
        assertEquals(competitions * 9, first.requested.size, "first run asks about 5–13 Dec for every Competition")

        val second = RecordedEspn()
        build(second, now = now.plus(Duration.ofHours(1)), previous = state())
        assertEquals(
            setOf("eng.1/scoreboard?dates=20261212", "eng.1/scoreboard?dates=20261213", "eng.w.1/scoreboard?dates=20261212", "eng.w.1/scoreboard?dates=20261213"),
            second.requested.map { it.removePrefix("$base/") }.toSet(),
        )
    }

    @Test
    fun `the published state holds Fixtures but never scores`() {
        build(RecordedEspn(mapOf("eng.1/20261206" to resource("espn/eng.1-20261206.json").replace("\"name\": \"STATUS_FULL_TIME\"", "\"name\": \"STATUS_FULL_TIME\", \"score\": \"3-1\""))))
        val state = site.resolve(BuildState.FILE_NAME).readText()

        assertTrue("Tottenham Hotspur" in state)
        assertFalse("score" in state.lowercase())
        assertEquals(emptyList(), SpoilerLeakCheck.leaks(state))
    }

    private fun gateway(http: Http, at: Instant = now) = EspnFixtures(http, Config.sections(), Clock.fixed(at, ZoneOffset.UTC))

    private fun build(http: Http, now: Instant = this.now, previous: BuildState = BuildState()): Document {
        Build(fixtures = gateway(http, now), clock = Clock.fixed(now, ZoneOffset.UTC), previousState = { previous }).run(site)
        assertNoSpoilersInSite(site)
        return Jsoup.parse(site.resolve("index.html").readText())
    }

    private fun state() = BuildState.fromJson(site.resolve(BuildState.FILE_NAME).readText())

    private fun Document.fixture(id: String) = selectFirst("[data-fixture-id=$id]")
    private fun Document.teams(id: String) = fixture(id)?.selectFirst(".teams")?.text()
    private fun Document.state(id: String) = fixture(id)?.selectFirst(".state")?.text()

    private fun scoreboard(vararg events: String) = """{"events": [${events.joinToString()}]}"""

    private fun event(id: String, date: String, status: String, home: Pair<String, String>, away: Pair<String, String>) = """
        {"id": "$id", "date": "$date", "status": {"type": {"name": "$status"}}, "competitions": [{"competitors": [
          {"homeAway": "home", "team": {"id": "${home.first}", "displayName": "${home.second}"}},
          {"homeAway": "away", "team": {"id": "${away.first}", "displayName": "${away.second}"}}
        ]}]}
    """
}
