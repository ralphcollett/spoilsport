package spoilsport

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.options.WaitForSelectorState
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Browser tests of a generated watch page (the spec's second test seam). The site is served from the Build's
 * output, and YouTube's IFrame API is replaced by a stub that the tests drive through `window.__yt`.
 */
class WatchPageBrowserTest {
    @TempDir
    lateinit var site: Path

    private lateinit var context: BrowserContext
    private lateinit var page: Page
    private val requests = mutableListOf<String>()

    @BeforeEach
    fun setUp() {
        buildSite()
        context = browser.newContext()
        context.route("$ORIGIN/**") { route ->
            val file = site.resolve(route.request().url().removePrefix("$ORIGIN/"))
            if (Files.isRegularFile(file)) route.fulfill(com.microsoft.playwright.Route.FulfillOptions()
                .setContentType("text/html; charset=utf-8").setBodyBytes(Files.readAllBytes(file)))
            else route.fulfill(com.microsoft.playwright.Route.FulfillOptions().setStatus(404))
        }
        context.route("https://www.youtube.com/iframe_api") { route ->
            route.fulfill(com.microsoft.playwright.Route.FulfillOptions()
                .setContentType("text/javascript").setBody(resource("browser/youtube-iframe-api-stub.js")))
        }
        // Anything else on the internet is blocked: the tests must not depend on it.
        context.route(Regex("^https?://(?!spoilsport\\.test).*").toPattern()) { route ->
            if (route.request().url() != "https://www.youtube.com/iframe_api") route.abort() else route.fallback()
        }
        page = context.newPage()
        page.onRequest { requests += it.url() }
        page.navigate("$ORIGIN/fixtures/bre-mci.html")
    }

    @AfterEach
    fun tearDown() = context.close()

    @Test
    fun `shows the warning and contacts nobody at YouTube before the click`() {
        assertTrue(page.isVisible("#warning"))
        assertTrue("title" in page.textContent("#warning")!!)
        assertTrue(requests.none { "youtube" in it }, "requests before click: $requests")
        assertEquals(0, page.locator("iframe").count())
    }

    @Test
    fun `clicking play creates the player with controls hidden`() {
        play()

        assertEquals("skyBreMci01", page.evaluate("__yt.options.videoId"))
        assertEquals(0, page.evaluate("__yt.options.playerVars.controls"))
        assertEquals("https://www.youtube-nocookie.com", page.evaluate("__yt.options.host"))
    }

    @Test
    fun `nothing is drawn over the player`() {
        play()

        assertEquals(listOf("IFRAME"), page.evaluate("[...document.getElementById('player').children].map(e => e.tagName)"))
    }

    @Test
    fun `keeps playing until about 10 seconds before the end`() {
        play()
        page.evaluate("__yt.time = 109")
        page.waitForTimeout(600.0)

        assertEquals(1, page.locator("#yt-stub").count())
        assertFalse(page.evaluate("__yt.stopped") as Boolean)
    }

    @Test
    fun `stops 10 seconds before the end, removes the player and shows Finished`() {
        play()
        page.evaluate("__yt.time = 110")
        page.waitForSelector("#finished")

        assertTrue(page.evaluate("__yt.stopped") as Boolean)
        assertTrue(page.evaluate("__yt.destroyed") as Boolean)
        assertEquals(0, page.locator("#player").count(), "player container removed")
        assertEquals(0, page.locator("iframe").count())
        assertEquals("../index.html", page.getAttribute("#finished a", "href"))
    }

    @Test
    fun `also finishes if the video ends before the timer notices`() {
        play()
        page.evaluate("__yt.end()")
        page.waitForSelector("#finished")

        assertEquals(0, page.locator("iframe").count())
    }

    @Test
    fun `player is at least YouTube's minimum size on a small phone`() {
        page.setViewportSize(320, 640)
        val box = page.locator("#player").boundingBox()!!

        assertTrue(box.width >= 200 && box.height >= 200, "player was ${box.width} x ${box.height}")
    }

    private fun play() {
        page.click("#play")
        page.waitForSelector("#yt-stub", Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED))
    }

    private fun buildSite() {
        val http = FakeHttp()
            .onResource("https://www.googleapis.com/youtube/v3/playlistItems", "youtube/sky-matchday-playlist.json")
            .onResource("https://www.googleapis.com/youtube/v3/videos", "youtube/sky-matchday-videos.json")
        val fixture = Fixture("bre-mci", "Brentford", "Manchester City", "Premier League", Instant.parse("2026-12-06T15:00:00Z"))
        Build(
            fixtures = { listOf(fixture) },
            clock = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneOffset.UTC),
            videos = YouTubeDataApi(http, apiKey = "test-key"),
            sources = Config.sources(),
            aliases = Config.aliases(),
        ).run(site)
    }

    companion object {
        private const val ORIGIN = "http://spoilsport.test"
        private lateinit var playwright: Playwright
        private lateinit var browser: Browser

        @JvmStatic
        @BeforeAll
        fun launch() {
            playwright = Playwright.create()
            browser = playwright.chromium().launch()
        }

        @JvmStatic
        @AfterAll
        fun close() {
            browser.close()
            playwright.close()
        }
    }
}
