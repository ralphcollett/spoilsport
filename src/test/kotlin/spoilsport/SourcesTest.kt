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

        // After one last check once every upload window has closed, nothing is polled any more.
        val wednesday = Instant.parse("2026-12-09T09:00:00Z")
        runBuild(fakeYouTube(), at = wednesday, previous = state())
        val after = fakeYouTube()
        runBuild(after, at = wednesday.plusSeconds(900), previous = state())
        assertEquals(0, after.requested.count { "/playlistItems" in it })
    }

    @Test
    fun `a newly added Source catches up on Fixtures whose upload window has already closed`() {
        val wednesday = Instant.parse("2026-12-09T09:00:00Z")
        runBuild(fakeYouTube(), at = wednesday)

        assertEquals("tntMunRbl1", state().pairings.single { it.fixtureId == "mun-rbl" }.videoId)
    }

    @Test
    fun `catching up pages back through a busy channel's uploads, but no further than needed`() {
        val wednesday = Instant.parse("2026-12-09T09:00:00Z")
        val recentClips = (1..50).map { video("tntClip%04d".format(it), "Haaland voice note #$it", "2026-12-08T23:%02d:00Z".format(it % 60)) }
        val http = fakeYouTube(
            channels = mapOf("tnt-sports-football" to recentClips),
            olderPages = mapOf(
                "tnt-sports-football" to listOf(
                    channels.getValue("tnt-sports-football"),
                    listOf(video("tntOld0001", "Older", "2026-12-01T12:00:00Z")),
                    listOf(video("tntOld0002", "Older still", "2026-11-24T12:00:00Z")),
                ),
            ),
        )
        runBuild(http, at = wednesday)

        assertEquals("tntMunRbl1", highlights("mun-rbl"))
        val tntPages = http.requested.filter { "/playlistItems" in it && "UU4i_9WvfPRTuRWEaWyfKuFw" in it }
        assertEquals(3, tntPages.size, "page 3 reaches back past TNT's earliest waiting kick-off (Sunday 13:30), so no page 4")
    }

    @Test
    fun `a Source is polled until it has been checked once after a waiting Fixture's upload window closed`() {
        val pairing = Pairing(sources, Titles(Config.aliases(), Config.featuredTeamNames()))
        val tnt = sources.single { it.id == "tnt-sports-football" }
        val kickOff = Instant.parse("2026-12-06T20:00:00Z")
        val played = listOf(fixture("mun-rbl", "Manchester United", "RB Leipzig", "Champions League", kickOff.toString()))
        val monday = kickOff.plusSeconds(13 * 3600)
        fun polls(source: Source, lastPolled: Instant?, existing: Map<String, PairedVideo> = emptyMap()) =
            pairing.shouldPoll(source, played, existing, lastPolled, monday)

        assertTrue(polls(tnt, lastPolled = null), "never polled")
        assertTrue(polls(tnt, lastPolled = kickOff.plusSeconds(3600)), "polled during the window")
        assertTrue(!polls(tnt, lastPolled = kickOff.plusSeconds(25 * 3600)), "checked after the window closed")
        assertTrue(!polls(sources.single { it.id == "barclays-wsl" }, lastPolled = null), "doesn't cover it")

        val fromClub = mapOf("mun-rbl" to PairedVideo("mun-rbl", "munClub001", "club-manchester-united", kickOff.plusSeconds(7200)))
        assertTrue(polls(tnt, lastPolled = kickOff.plusSeconds(3600), existing = fromClub), "could still beat a club video")
        val fromTnt = mapOf("mun-rbl" to PairedVideo("mun-rbl", "tntMunRbl1", tnt.id, kickOff.plusSeconds(9600)))
        assertTrue(!polls(tnt, lastPolled = kickOff.plusSeconds(3600), existing = fromTnt), "can't beat its own tier")
        assertTrue(!polls(sources.single { it.id == "club-manchester-united" }, lastPolled = null, existing = fromTnt), "club is a lower tier")
    }

    // Source Ranking, on the WSL's Arsenal v Everton (12:00): Barclays WSL is tier 1, Sky Sports WSL and BBC tier 2,
    // the Arsenal channel tier 3.
    private val club = video("arsWomen01", "HIGHLIGHTS | Arsenal Women v Everton (1-0)", "2026-12-06T13:55:00Z")
    private val sky = video("skyArsEveW", "Russo Rocket! | Arsenal 1-0 Everton | WSL Highlights", "2026-12-06T14:10:00Z")
    private val bbc = video("bbcArsEveW", "Russo Rocket Sinks Toffees | Arsenal 1-0 Everton | WSL", "2026-12-06T14:05:00Z")
    private val barclays = video("bwslArsEve", "Russo Rocket Sinks Toffees | Arsenal v Everton | Highlights | Barclays WSL 26/27", "2026-12-06T14:30:00Z")

    @Test
    fun `a higher tier beats a lower one, whatever the upload order`() {
        runBuild(fakeYouTube(mapOf("club-arsenal" to listOf(club), "sky-sports-wsl" to listOf(sky), "barclays-wsl" to listOf(barclays))))

        assertEquals("bwslArsEve", highlights("ars-eve-w"))
    }

    @Test
    fun `within a tier the earliest upload wins, and a later one doesn't replace it`() {
        runBuild(fakeYouTube(mapOf("bbc-womens-football" to listOf(bbc))), at = Instant.parse("2026-12-06T14:20:00Z"))
        assertEquals("bbcArsEveW", highlights("ars-eve-w"))

        // By the next run BBC's video has dropped out of its busy playlist; Sky's, of the same tier, mustn't take over.
        runBuild(fakeYouTube(mapOf("sky-sports-wsl" to listOf(sky))), previous = state())
        assertEquals("bbcArsEveW", highlights("ars-eve-w"))
    }

    @Test
    fun `a later higher-tier upload replaces the Highlights on the next run`() {
        runBuild(fakeYouTube(mapOf("club-arsenal" to listOf(club))), at = Instant.parse("2026-12-06T14:00:00Z"))
        assertEquals("arsWomen01", highlights("ars-eve-w"))

        runBuild(fakeYouTube(mapOf("club-arsenal" to listOf(club), "sky-sports-wsl" to listOf(sky))), at = Instant.parse("2026-12-06T14:15:00Z"), previous = state())
        assertEquals("skyArsEveW", highlights("ars-eve-w"))

        runBuild(fakeYouTube(mapOf("club-arsenal" to listOf(club), "sky-sports-wsl" to listOf(sky), "barclays-wsl" to listOf(barclays))), previous = state())
        assertEquals("bwslArsEve", highlights("ars-eve-w"))

        // The watch page offers just the one video, and none of the others is mentioned anywhere.
        val watch = org.jsoup.Jsoup.parse(site.resolve("fixtures/ars-eve-w.html").readText())
        assertEquals(1, watch.select("[data-video]").size)
        assertEquals("bwslArsEve", String(java.util.Base64.getDecoder().decode(watch.selectFirst("#player")!!.attr("data-video"))))
        assertNoSpoilersInSite(site, titles = listOf(club, sky, barclays).map { it.title })
        java.nio.file.Files.walk(site).use { files ->
            files.filter { it.toString().endsWith(".html") }.forEach { page ->
                for (other in listOf("arsWomen01", "skyArsEveW")) {
                    val encoded = java.util.Base64.getEncoder().encodeToString(other.toByteArray())
                    assertTrue(other !in page.readText() && encoded !in page.readText(), "$other appears in $page")
                }
            }
        }
    }

    // Withdrawn Highlights (issue #6), on the same Fixture: Barclays WSL's video is paired, the others are alternatives.
    private val allFour = mapOf("club-arsenal" to listOf(club), "sky-sports-wsl" to listOf(sky), "bbc-womens-football" to listOf(bbc), "barclays-wsl" to listOf(barclays))

    @Test
    fun `removed Highlights are Withdrawn and fall back to the next best`() = assertFallsBack("removed")

    @Test
    fun `private Highlights are Withdrawn and fall back to the next best`() = assertFallsBack("private")

    @Test
    fun `Highlights no longer embeddable are Withdrawn and fall back to the next best`() = assertFallsBack("not embeddable")

    @Test
    fun `Highlights blocked in the UK are Withdrawn and fall back to the next best`() = assertFallsBack("blocked in GB")

    private fun assertFallsBack(cause: String) {
        runBuild(fakeYouTube(allFour))
        assertEquals("bwslArsEve", highlights("ars-eve-w"))

        runBuild(fakeYouTube(allFour, broken = mapOf("bwslArsEve" to cause)), at = now.plusSeconds(900), previous = state())

        assertEquals("bbcArsEveW", highlights("ars-eve-w"), "tier 2, earlier than Sky's")
        val watch = org.jsoup.Jsoup.parse(site.resolve("fixtures/ars-eve-w.html").readText())
        assertEquals("bbcArsEveW", String(java.util.Base64.getDecoder().decode(watch.selectFirst("#player")!!.attr("data-video"))))
        assertTrue(state().alternatives.none { it.videoId == "bwslArsEve" }, "a Withdrawn video isn't kept to fall back on")
    }

    @Test
    fun `without an alternative, a Withdrawn Fixture goes back to No Highlights yet`() {
        val onlyBarclays = mapOf("barclays-wsl" to listOf(barclays))
        runBuild(fakeYouTube(onlyBarclays))
        assertEquals("bwslArsEve", highlights("ars-eve-w"))

        val out = site.resolve("next")
        Build(
            fixtures = { fixtures },
            clock = Clock.fixed(now.plusSeconds(900), ZoneOffset.UTC),
            videos = YouTubeDataApi(fakeYouTube(onlyBarclays, broken = mapOf("bwslArsEve" to "removed")), apiKey = "test-key"),
            sources = sources,
            aliases = Config.aliases(),
            previousState = { state() },
        ).run(out)

        val list = org.jsoup.Jsoup.parse(out.resolve("index.html").readText())
        assertEquals("No Highlights yet", list.selectFirst("[data-fixture-id=ars-eve-w] .state")!!.text())
        assertTrue(!java.nio.file.Files.exists(out.resolve("fixtures/ars-eve-w.html")), "no broken player to land on")
    }

    @Test
    fun `a Withdrawn video isn't paired again while it stays unwatchable`() {
        val duringTheWindow = Instant.parse("2026-12-06T15:00:00Z")
        runBuild(fakeYouTube(mapOf("barclays-wsl" to listOf(barclays))), at = duringTheWindow)
        assertEquals("bwslArsEve", highlights("ars-eve-w"))

        // Still in Barclays WSL's playlist, and the Source is still polled, but now private.
        val broken = fakeYouTube(mapOf("barclays-wsl" to listOf(barclays)), broken = mapOf("bwslArsEve" to "private"))
        runBuild(broken, at = duringTheWindow.plusSeconds(900), previous = state())
        assertEquals(null, highlights("ars-eve-w"))
        runBuild(broken, at = duringTheWindow.plusSeconds(1800), previous = state())
        assertEquals(null, highlights("ars-eve-w"))
        assertTrue(broken.requested.any { "/playlistItems" in it }, "the Source was polled")
    }

    private fun highlights(fixtureId: String) = state().pairings.singleOrNull { it.fixtureId == fixtureId }?.videoId

    private data class Video(val id: String, val title: String, val publishedAt: String, val minutes: Int)

    private fun video(id: String, title: String, publishedAt: String, minutes: Int = 6) = Video(id, title, publishedAt, minutes)

    /** Each Source's channel is "UC" + its id (handles resolve the same way); unlisted channels have empty playlists. */
    /** [olderPages] are a channel's further pages of uploads, reached with "&pageToken=p2", "p3" and so on. */
    /** [broken] makes videos unwatchable: "removed", "private", "not embeddable" or "blocked in GB". */
    private fun fakeYouTube(
        channels: Map<String, List<Video>> = this.channels,
        olderPages: Map<String, List<List<Video>>> = emptyMap(),
        broken: Map<String, String> = emptyMap(),
    ): FakeHttp {
        val http = FakeHttp()
        // Videos still exist after dropping off a playlist, so details cover every video in the test.
        val all = (channels.values.flatten() + olderPages.values.flatten().flatten() + this.channels.values.flatten() + listOf(club, sky, bbc, barclays))
            .distinctBy { it.id }
        http.on("$api/videos") { detailsJson(all, broken) }
        for (source in sources) {
            val channelId = source.channelId ?: "UC" + source.id.removePrefix("club-").replace("-", "")
            source.handle?.let { handle -> http.on("$api/channels?part=id&forHandle=${java.net.URLEncoder.encode(handle, Charsets.UTF_8)}") { """{"items": [{"id": "$channelId"}]}""" } }
            val playlist = "$api/playlistItems?part=snippet,contentDetails&maxResults=50&playlistId=UU${channelId.removePrefix("UC")}"
            val pages = listOf(channels[source.id].orEmpty()) + olderPages[source.id].orEmpty()
            // Later pages first: their URLs extend the first page's, and the first matching route wins.
            for (n in pages.indices.reversed()) {
                val next = if (n + 1 < pages.size) "p${n + 2}" else null
                http.on(if (n == 0) playlist else "$playlist&key=test-key&pageToken=p${n + 1}") { playlistJson(pages[n], next) }
            }
        }
        http.on("$api/channels") { """{"items": []}""" }
        return http
    }

    private fun playlistJson(videos: List<Video>, nextPageToken: String? = null) = videos.joinToString(
        prefix = """{${nextPageToken?.let { "\"nextPageToken\": \"$it\", " } ?: ""}"items": [""", postfix = "]}",
    ) {
        """{"snippet": {"title": ${quote(it.title)}, "publishedAt": "${it.publishedAt}"}, "contentDetails": {"videoId": "${it.id}", "videoPublishedAt": "${it.publishedAt}"}}"""
    }

    private fun detailsJson(videos: List<Video>, broken: Map<String, String> = emptyMap()) =
        videos.filter { broken[it.id] != "removed" }.joinToString(prefix = """{"items": [""", postfix = "]}") {
            val cause = broken[it.id]
            val region = if (cause == "blocked in GB") """, "regionRestriction": {"blocked": ["GB", "IE"]}""" else ""
            val embeddable = cause != "not embeddable"
            val privacy = if (cause == "private") "private" else "public"
            """{"id": "${it.id}", "contentDetails": {"duration": "PT${it.minutes}M"$region}, "status": {"embeddable": $embeddable, "privacyStatus": "$privacy"}}"""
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
