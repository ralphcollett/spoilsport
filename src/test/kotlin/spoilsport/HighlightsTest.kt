package spoilsport

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Build-level tests for Source Polling and Pairing: the whole Build runs against the real YouTube Data API
 * gateway, replaying recorded responses for a Sunday 3pm round of Sky Sports Premier League uploads.
 */
class HighlightsTest {
    @TempDir
    lateinit var site: Path

    private val now = Instant.parse("2026-12-07T09:00:00Z") // Monday morning, catching up.
    private val stateUrl = "https://example.test/spoilsport/state.json"
    private val sky = Config.sources().single { it.id == "sky-sports-premier-league" }

    private val fixtures = listOf(
        fixture("bre-mci", "Brentford", "Manchester City", "2026-12-06T15:00:00Z"),
        fixture("ful-avl", "Fulham", "Aston Villa", "2026-12-06T15:00:00Z"),
        fixture("ars-eve", "Arsenal", "Everton", "2026-12-06T15:00:00Z"),
        fixture("che-wol", "Chelsea", "Wolverhampton Wanderers", "2026-12-06T15:00:00Z"),
        fixture("liv-tot", "Liverpool", "Tottenham Hotspur", "2026-12-06T17:30:00Z"),
        fixture("new-bha", "Newcastle United", "Brighton & Hove Albion", "2026-12-06T17:30:00Z"),
        fixture("lc-tie", "Brentford", "Manchester City", "2026-12-06T19:45:00Z", competition = "League Cup"),
    )

    private val matchdayTitles = Regex("\"title\": \"([^\"]+)\"").findAll(resource("youtube/sky-matchday-playlist.json"))
        .map { it.groupValues[1] }.toList()

    private fun matchdayHttp() = FakeHttp()
        .onResource("https://www.googleapis.com/youtube/v3/playlistItems", "youtube/sky-matchday-playlist.json")
        .onResource("https://www.googleapis.com/youtube/v3/videos", "youtube/sky-matchday-videos.json")

    @Test
    fun `pairs each same-afternoon upload with the right Fixture`() {
        runBuild(matchdayHttp())

        assertEquals(
            mapOf("bre-mci" to "skyBreMci01", "ful-avl" to "skyFulAvl02", "liv-tot" to "skyLivTot04"),
            state().pairings.associate { it.fixtureId to it.videoId },
        )
    }

    @Test
    fun `rejects Shorts, press conferences, previews and later extended cuts`() {
        runBuild(matchdayHttp())
        val paired = state().pairings.map { it.videoId }.toSet()

        for (rejected in listOf("skyBreMciSh", "skyPepPress", "skyBreMciX3", "skyPreview7")) {
            assertFalse(rejected in paired, "$rejected should not be paired")
        }
    }

    @Test
    fun `only pairs embeddable videos that play in the UK`() {
        runBuild(matchdayHttp())
        val list = page("index.html")

        assertEquals("No Highlights yet", list.state("ars-eve"), "blocked in GB")
        assertEquals("No Highlights yet", list.state("che-wol"), "not embeddable")
    }

    @Test
    fun `only pairs Fixtures in the Source's Competitions`() {
        runBuild(matchdayHttp())

        assertEquals("No Highlights yet", page("index.html").state("lc-tie"))
    }

    @Test
    fun `Available Fixtures link to a watch page and others do not`() {
        runBuild(matchdayHttp())
        val list = page("index.html")

        assertEquals("Watch highlights", list.state("bre-mci"))
        assertEquals("fixtures/bre-mci.html", list.selectFirst("[data-fixture-id=bre-mci] a.watch")!!.attr("href"))
        assertNull(list.selectFirst("[data-fixture-id=ars-eve] a"))
        assertFalse(Files.exists(site.resolve("fixtures/ars-eve.html")))
    }

    @Test
    fun `watch page shows only teams, Competition and kick-off, and loads the player on click`() {
        runBuild(matchdayHttp())
        val watch = page("fixtures/bre-mci.html")

        assertEquals("Brentford v Manchester City", watch.selectFirst("h1.teams")!!.text())
        assertEquals("Premier League", watch.selectFirst(".competition")!!.text())
        assertEquals("Sunday 6 December, 15:00", watch.selectFirst(".kick-off")!!.text())
        assertTrue(watch.select("iframe").isEmpty(), "no player before the click")
        assertTrue(watch.select("img").isEmpty(), "no thumbnail")
        assertEquals("Play highlights", watch.selectFirst("#play")!!.text())
        assertEquals("skyBreMci01", String(Base64.getDecoder().decode(watch.selectFirst("#player")!!.attr("data-video"))))
        assertTrue("controls: 0" in watch.select("script").html())
    }

    @Test
    fun `no page contains a scoreline or any video title`() {
        runBuild(matchdayHttp())

        assertNoSpoilersInSite(site, titles = matchdayTitles)
    }

    @Test
    fun `keeps Highlights once the upload has dropped out of the Source's playlist`() {
        runBuild(matchdayHttp())
        val firstState = site.resolve(BuildState.FILE_NAME).readText()

        val later = FakeHttp()
            .onResource("https://www.googleapis.com/youtube/v3/playlistItems", "youtube/empty-playlist.json")
            .onResource("https://www.googleapis.com/youtube/v3/videos", "youtube/sky-matchday-videos.json")
            .on(stateUrl) { firstState }
        runBuild(later, now = now.plusSeconds(3600))

        assertEquals("Watch highlights", page("index.html").state("bre-mci"))
        assertEquals(BuildState.fromJson(firstState).pairings, state().pairings)
    }

    @Test
    fun `drops state for Fixtures that have left the Catch-up Window`() {
        val old = BuildState(listOf(PairedVideo("long-gone", "oldVideo001", sky.id, Instant.parse("2026-11-20T17:00:00Z"))))
        val http = matchdayHttp().on(stateUrl) { old.toJson() }

        runBuild(http)

        assertFalse(state().pairings.any { it.fixtureId == "long-gone" })
    }

    @Test
    fun `without a YouTube key the Build still runs and keeps existing Highlights`() {
        val previous = BuildState(listOf(PairedVideo("ful-avl", "skyFulAvl02", sky.id, Instant.parse("2026-12-06T17:21:40Z"))))
        val build = Build(
            fixtures = { fixtures },
            clock = Clock.fixed(now, ZoneOffset.UTC),
            videos = VideoGateway.None,
            sources = listOf(sky),
            aliases = Config.aliases(),
            previousState = { previous },
        )
        build.run(site)

        assertEquals("Watch highlights", page("index.html").state("ful-avl"))
        assertEquals("No Highlights yet", page("index.html").state("bre-mci"))
    }

    @Test
    fun `polls the uploads playlist and batches video details, never search`() {
        val http = matchdayHttp()
        runBuild(http)

        assertEquals(1, http.requested.count { "/playlistItems" in it && "playlistId=UUNAf1k0yIjyGu3k9BwAg3lg" in it })
        assertEquals(1, http.requested.count { "/videos" in it })
        assertTrue(http.requested.none { "/search" in it })
    }

    private fun runBuild(http: FakeHttp, now: Instant = this.now) {
        Build(
            fixtures = { fixtures },
            clock = Clock.fixed(now, ZoneOffset.UTC),
            videos = YouTubeDataApi(http, apiKey = "test-key"),
            sources = listOf(sky),
            aliases = Config.aliases(),
            previousState = { PublishedState(http, stateUrl).load() },
        ).run(site)
    }

    private fun state() = BuildState.fromJson(site.resolve(BuildState.FILE_NAME).readText())

    private fun page(name: String): Document = Jsoup.parse(site.resolve(name).readText())

    private fun Document.state(fixtureId: String) = selectFirst("[data-fixture-id=$fixtureId] .state")!!.text()

    private fun fixture(id: String, home: String, away: String, at: String, competition: String = "Premier League") =
        Fixture(id, home, away, competition, Instant.parse(at))
}
