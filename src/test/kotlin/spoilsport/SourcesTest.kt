package spoilsport

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Build-level tests for every kind of Source in sources.json, using the title styles each channel really uses
 * (seen on the channels in December 2026). The weekend: Saturday 5 and Sunday 6 December; we catch up on Monday.
 */
class SourcesTest {
    @TempDir lateinit var site: Path

    private val now = Instant.parse("2026-12-07T09:00:00Z")
    private val api = "https://www.googleapis.com/youtube/v3"
    private val sources = Config.sources()

    private val fixtures = listOf(
        fixture("ars-eve", "Arsenal", "Everton", "Premier League", "2026-12-06T14:00:00Z"),
        fixture("ars-eve-w", "Arsenal", "Everton", "WSL", "2026-12-06T12:00:00Z", Sections.WOMEN),
        fixture("che-liv-w", "Chelsea", "Liverpool", "WSL", "2026-12-06T12:30:00Z", Sections.WOMEN),
        fixture("mun-rbl", "Manchester United", "RB Leipzig", "Champions League", "2026-12-06T20:00:00Z"),
        fixture("liv-wat-w", "Liverpool", "Watford", "Women's FA Cup", "2026-12-06T13:30:00Z", Sections.WOMEN),
        fixture("cry-nts", "Crystal Palace", "Notts County", "FA Cup", "2026-12-06T15:00:00Z"),
        fixture("eng-ukr-w", "England", "Ukraine", "Women's World Cup Qualifiers", "2026-12-06T13:00:00Z", Sections.WOMEN),
        fixture("eng-srb", "England", "Serbia", "World Cup Qualifiers", "2026-12-06T17:00:00Z"),
        fixture("che-bar-w", "Chelsea", "Barcelona", "Women's Champions League", "2026-12-06T17:45:00Z", Sections.WOMEN),
        fixture("mci-tot-w", "Manchester City", "Tottenham Hotspur", "WSL", "2026-12-06T14:00:00Z", Sections.WOMEN),
        fixture("cry-mun", "Crystal Palace", "Manchester United", "Premier League", "2026-12-06T16:30:00Z"),
    )

    private val channels = mapOf(
        // Club channel posting for both Sections: "(score)" style, women's titles say "Women".
        "club-arsenal" to listOf(
            video("arsMen0001", "HIGHLIGHTS | Arsenal v Everton (2-2) | Premier League", "2026-12-06T17:10:00Z"),
            video("arsWomen01", "HIGHLIGHTS | Arsenal Women v Everton (1-0)", "2026-12-06T15:05:00Z"),
        ),
        // Women-only competition channel: titles don't say "Women".
        "barclays-wsl" to listOf(video("bwslCheLiv", "Late Drama at Kingsmeadow | Chelsea v Liverpool | Highlights", "2026-12-06T15:00:00Z")),
        // Both Sections, score in the title; opponents from outside the Featured Teams go by short names.
        "tnt-sports-football" to listOf(
            video("tntPredict", "What are your predictions for Crystal Palace vs Man United this weekend 🔮", "2026-12-06T21:00:00Z"),
            video("tntMunRbl1", "Man United Survive Late Onslaught 😅 | Man United 2-1 Leipzig | UEFA Champions League Highlights", "2026-12-06T22:40:00Z"),
            video("tntLivWatW", "Five-Goal Thriller 🔥 | Liverpool 3-2 Watford | Women's FA Cup Fourth Round Highlights", "2026-12-06T15:40:00Z"),
        ),
        // Never says "highlights"; also posts Key Moments, which are never the Highlights.
        "emirates-fa-cup" to listOf(
            video("facKeyMmts", "Crystal Palace v Notts County | Key Moments | Emirates FA Cup 26-27", "2026-12-06T17:00:00Z"),
            video("facCryNts1", "Mateta Double Sends Palace Through! 👏 | Crystal Palace 2-1 Notts County | Emirates FA Cup 26-27", "2026-12-07T08:00:00Z"),
        ),
        // Both Sections: the Lionesses are England's women's team.
        "england" to listOf(
            video("engLiveW01", "LIVE MATCH | England v Ukraine | Women | FIFA World Cup Qualifier", "2026-12-06T12:30:00Z", minutes = 130),
            video("engUkrW001", "A PERFECT Lionesses Home Display 🤩 England 3-0 Ukraine | FIFA Women's World Cup Qualifier Highlights", "2026-12-06T16:00:00Z"),
            video("engSrb0001", "Kane At The Double! | England 2-0 Serbia | World Cup Qualifier Highlights", "2026-12-06T19:30:00Z"),
        ),
        // Never says "highlights"; streams whole Fixtures live too.
        "bbc-womens-football" to listOf(
            video("bbcLiveMci", "🔴 LIVE: Man City v Tottenham Hotspur | Women's Super League | Full Match", "2026-12-06T14:05:00Z", minutes = 15),
            video("bbcMciTot1", "Shaw Double Sinks Spurs | Man City 2-0 Tottenham Hotspur | WSL", "2026-12-06T16:10:00Z"),
        ),
        // Academy sides and old Fixtures re-shown are never the senior team's Highlights.
        "club-manchester-united" to listOf(
            video("munU18Rbl1", "Man Utd U18s 3-1 Leipzig | Highlights | The Academy", "2026-12-06T21:00:00Z"),
            video("munCryOld1", "OLISE MASTERCLASS 🪄🔥 | Crystal Palace 1-0 Manchester United | Classic Premier League Highlights", "2026-12-06T17:00:00Z"),
            video("munCryMun1", "HIGHLIGHTS | Crystal Palace 1-2 Man Utd | Premier League", "2026-12-06T19:00:00Z"),
        ),
        // Free-text titles; the channel also talks about men's football.
        "espn-uk" to listOf(
            video("espnNicol1", "‘STRUGGLING BIG TIME!’ Steve Nicol calls out Chelsea after defeat | ESPN FC", "2026-12-06T21:00:00Z"),
            video("espnCheBar", "Chelsea and Barcelona share the spoils at Stamford Bridge | UEFA Women's Champions League", "2026-12-06T20:30:00Z"),
        ),
    )

    @Test
    fun `each kind of Source pairs its own title style with the right Fixture`() {
        runBuild(fakeYouTube())

        assertEquals(
            mapOf(
                "ars-eve" to "arsMen0001",
                "ars-eve-w" to "arsWomen01",
                "che-liv-w" to "bwslCheLiv",
                "mun-rbl" to "tntMunRbl1",
                "liv-wat-w" to "tntLivWatW",
                "cry-nts" to "facCryNts1",
                "eng-ukr-w" to "engUkrW001",
                "eng-srb" to "engSrb0001",
                "che-bar-w" to "espnCheBar",
                "mci-tot-w" to "bbcMciTot1",
                "cry-mun" to "munCryMun1",
            ),
            state().pairings.associate { it.fixtureId to it.videoId },
        )
    }

    @Test
    fun `no page shows any of the titles`() {
        runBuild(fakeYouTube())

        assertNoSpoilersInSite(site, titles = channels.values.flatten().map { it.title })
    }

    @Test
    fun `channels given by handle are looked up once and remembered`() {
        val first = fakeYouTube()
        runBuild(first)
        val handles = sources.mapNotNull { it.handle }
        assertTrue(first.requested.count { "/channels" in it } in 1..handles.size)
        assertEquals("UCarsenal", state().channels["@arsenal"])

        val second = fakeYouTube()
        runBuild(second, previous = state().copy(pairings = emptyList()))
        assertEquals(emptyList(), second.requested.filter { "/channels" in it && "arsenal" in it })
    }

    @Test
    fun `only polls Sources while a Fixture they cover is waiting, and only looks up promising videos`() {
        val http = fakeYouTube()
        runBuild(http)

        val polled = http.requested.filter { "/playlistItems" in it }.map { it.substringAfter("playlistId=").substringBefore("&") }
        assertTrue("UUNAf1k0yIjyGu3k9BwAg3lg" in polled, "Sky Sports Premier League covers Arsenal v Everton")
        val detailIds = http.requested.filter { "/videos" in it }.flatMap { it.substringAfter("id=").substringBefore("&").split(",") }
        for (unpromising in listOf("tntPredict", "facKeyMmts", "espnNicol1")) {
            assertTrue(unpromising !in detailIds, "$unpromising needn't be looked up")
        }

        // Once everything is paired, the next run polls nothing at all.
        val later = fakeYouTube()
        runBuild(later, at = now.plusSeconds(900), previous = state())
        val stillWaiting = Pairing.awaitingHighlights(fixtures, state().pairings.map { it.fixtureId }.toSet(), now)
        val expected = sources.filter { s -> stillWaiting.any { s.covers(it) } }.size
        assertEquals(expected, later.requested.count { "/playlistItems" in it })
    }

    @Test
    fun `a newly added Source catches up on Fixtures whose upload window has already closed`() {
        val wednesday = Instant.parse("2026-12-09T09:00:00Z")
        runBuild(fakeYouTube(), at = wednesday)

        assertEquals("tntMunRbl1", state().pairings.single { it.fixtureId == "mun-rbl" }.videoId)
    }

    @Test
    fun `a Source is polled until it has been checked once after a waiting Fixture's upload window closed`() {
        val tnt = sources.single { it.id == "tnt-sports-football" }
        val kickOff = Instant.parse("2026-12-06T20:00:00Z")
        val waiting = listOf(fixture("mun-rbl", "Manchester United", "RB Leipzig", "Champions League", kickOff.toString()))

        assertTrue(Pairing.shouldPoll(tnt, waiting, lastPolled = null), "never polled")
        assertTrue(Pairing.shouldPoll(tnt, waiting, lastPolled = kickOff.plusSeconds(3600)), "polled during the window")
        assertTrue(!Pairing.shouldPoll(tnt, waiting, lastPolled = kickOff.plusSeconds(25 * 3600)), "checked after the window closed")
        assertTrue(!Pairing.shouldPoll(sources.single { it.id == "barclays-wsl" }, waiting, lastPolled = null), "doesn't cover it")
    }

    private data class Video(val id: String, val title: String, val publishedAt: String, val minutes: Int)

    private fun video(id: String, title: String, publishedAt: String, minutes: Int = 6) = Video(id, title, publishedAt, minutes)

    /** Each Source's channel is "UC" + its id (handles resolve the same way); unlisted channels have empty playlists. */
    private fun fakeYouTube(): FakeHttp {
        val http = FakeHttp()
        val all = channels.values.flatten()
        http.on("$api/videos") { detailsJson(all) }
        for (source in sources) {
            val channelId = source.channelId ?: "UC" + source.id.removePrefix("club-").replace("-", "")
            source.handle?.let { handle -> http.on("$api/channels?part=id&forHandle=${java.net.URLEncoder.encode(handle, Charsets.UTF_8)}") { """{"items": [{"id": "$channelId"}]}""" } }
            http.on("$api/playlistItems?part=snippet,contentDetails&maxResults=50&playlistId=UU${channelId.removePrefix("UC")}") {
                playlistJson(channels[source.id].orEmpty())
            }
        }
        http.on("$api/channels") { """{"items": []}""" }
        return http
    }

    private fun playlistJson(videos: List<Video>) = videos.joinToString(prefix = """{"items": [""", postfix = "]}") {
        """{"snippet": {"title": ${quote(it.title)}, "publishedAt": "${it.publishedAt}"}, "contentDetails": {"videoId": "${it.id}", "videoPublishedAt": "${it.publishedAt}"}}"""
    }

    private fun detailsJson(videos: List<Video>) = videos.joinToString(prefix = """{"items": [""", postfix = "]}") {
        """{"id": "${it.id}", "contentDetails": {"duration": "PT${it.minutes}M"}, "status": {"embeddable": true, "privacyStatus": "public"}}"""
    }

    private fun quote(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun runBuild(http: FakeHttp, at: Instant = now, previous: BuildState = BuildState()) {
        Build(
            fixtures = { fixtures },
            clock = Clock.fixed(at, ZoneOffset.UTC),
            videos = YouTubeDataApi(http, apiKey = "test-key"),
            sources = sources,
            aliases = Config.aliases(),
            previousState = { previous },
        ).run(site)
    }

    private fun state() = BuildState.fromJson(site.resolve(BuildState.FILE_NAME).readText())

    private fun fixture(id: String, home: String, away: String, competition: String, at: String, section: String = Sections.MEN) =
        Fixture(id, home, away, competition, Instant.parse(at), section = section)
}
