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
        page.navigate("$ORIGIN/fixtures/bre-mci.html")
    }

    @AfterEach
    fun tearDown() = context.close()

    @Test
    fun `starts playing as the page loads, with controls hidden`() {
        play()

        assertEquals("skyBreMci01", page.evaluate("__yt.options.videoId"))
        assertEquals(0, page.evaluate("__yt.options.playerVars.controls"))
        assertEquals(1, page.evaluate("__yt.options.playerVars.autoplay"))
        assertEquals("https://www.youtube-nocookie.com", page.evaluate("__yt.options.host"))
        assertTrue(page.isHidden("#play"), "no play button when autoplay works")
    }

    @Test
    fun `the spoiler shield covers the top of the player and explains itself`() {
        play()
        val shield = page.locator("#shield").boundingBox()!!
        val player = page.locator("#player").boundingBox()!!

        assertTrue(page.isVisible("#shield"))
        assertTrue("spoilers" in page.textContent("#shield")!!.lowercase() && "title" in page.textContent("#shield")!!)
        assertEquals(player.y, shield.y, 0.5)
        assertEquals(player.width, shield.width, 0.5)
        assertTrue(shield.height >= 60, "tall enough to cover the title bar: ${shield.height}")
        assertTrue(shield.height < player.height / 2, "leaves the picture visible")
    }

    @Test
    fun `the Shield carries the spoiler warning, in pale yellow, with nothing above the player`() {
        play()
        val text = page.textContent("#shield")!!

        assertTrue("start straight away" in text && "score" in text, text)
        assertEquals(0, page.locator(".warning, #warning").count(), "no separate warning above the player")
        assertEquals("rgb(255, 246, 214)", style("#shield", "backgroundColor"))
        assertEquals("rgb(224, 176, 0)", style("#shield", "borderBottomColor"))
    }

    @Test
    fun `on a small phone the Shield still fits its message and leaves the picture visible`() {
        page.setViewportSize(360, 640)
        play()
        val shield = page.locator("#shield").boundingBox()!!
        val player = page.locator("#player").boundingBox()!!
        val text = page.locator("#shield p").boundingBox()!!

        assertTrue(text.y + text.height <= shield.y + shield.height + 0.5, "message fits inside the Shield")
        assertTrue(shield.height < player.height / 2, "Shield ${shield.height} of player ${player.height}")
    }

    private fun style(selector: String, property: String) =
        page.evaluate("getComputedStyle(document.querySelector('$selector')).$property") as String

    @Test
    fun `the shield stays while the title shows, fades, and comes back on pause`() {
        play()
        page.evaluate("__yt.time = 7")
        page.waitForTimeout(400.0)
        assertFalse(faded(), "still in the first seconds")

        page.evaluate("__yt.time = 8")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")

        page.evaluate("__yt.pause()")
        assertFalse(faded(), "back while paused")
        page.evaluate("__yt.resume(); __yt.time = 11")
        page.waitForTimeout(400.0)
        assertFalse(faded(), "title shows briefly after resuming")
        page.evaluate("__yt.time = 12")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")
    }

    @Test
    fun `YouTube's More videos strip is covered whenever the title may be showing`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        val player = page.locator("#player").boundingBox()!!
        val patch = page.locator("#more-videos").boundingBox()!!
        assertFalse(moreVideosFaded())
        assertEquals(player.x + player.width, patch.x + patch.width, 0.5)
        assertEquals(player.y + player.height, patch.y + patch.height, 0.5)
        page.click("#fullscreen", Page.ClickOptions().setTrial(true)) // still reachable, on top of the patch

        page.click("#shield-close")
        assertFalse(moreVideosFaded(), "closing the Shield doesn't uncover other results")
        page.evaluate("__yt.time = 8")
        page.waitForFunction("document.getElementById('more-videos').classList.contains('faded')")

        page.evaluate("__yt.pause()")
        assertFalse(moreVideosFaded(), "back on pause")
        assertTrue(faded(), "the Shield stays closed")
        page.evaluate("__yt.resume(); __yt.time = 12")
        page.waitForFunction("document.getElementById('more-videos').classList.contains('faded')")
    }

    @Test
    fun `the viewer can uncover the More videos strip for good`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        assertTrue("can show other scores" in page.textContent("#more-videos")!!)

        page.click("#more-videos-show")
        assertTrue(moreVideosFaded())
        assertFalse(faded(), "the Shield stays")
        page.evaluate("__yt.pause()")
        assertTrue(moreVideosFaded(), "stays uncovered on pause")
        page.waitForSelector("#more-videos", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
    }

    @Test
    fun `the patches fit their messages and buttons on a small phone`() {
        page.setViewportSize(360, 640)
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        page.evaluate("document.getElementById('fullscreen').textContent = 'Exit full screen'") // its longest label
        val patch = page.locator("#more-videos").boundingBox()!!
        val text = page.locator("#more-videos span").boundingBox()!!
        val show = page.locator("#more-videos-show").boundingBox()!!
        val fullscreen = page.locator("#fullscreen").boundingBox()!!

        assertTrue(text.y >= patch.y && text.y + text.height <= patch.y + patch.height, "text $text in patch $patch")
        assertTrue(show.x + show.width <= fullscreen.x, "Show clear of the full screen button")
    }

    private fun moreVideosFaded() = page.evaluate("document.getElementById('more-videos').classList.contains('faded')") as Boolean

    @Test
    fun `the viewer can close the shield for good`() {
        play()
        page.click("#shield-close")
        assertTrue(faded())

        page.evaluate("__yt.pause()")
        assertTrue(faded(), "stays closed on pause")
    }

    @Test
    fun `the Curtain covers the whole player until the Highlights are playing`() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.navigate("$ORIGIN/fixtures/bre-mci.html")
        page.waitForSelector("#play", Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(5000.0))

        val curtain = page.locator("#curtain").boundingBox()!!
        val player = page.locator("#player").boundingBox()!!
        assertEquals(player.x, curtain.x, 0.5)
        assertEquals(player.y, curtain.y, 0.5)
        assertEquals(player.width, curtain.width, 0.5)
        assertEquals(player.height, curtain.height, 0.5)
        assertEquals("rgb(255, 246, 214)", style("#curtain", "backgroundColor"))
        for ((x, y) in listOf(0.1 to 0.1, 0.5 to 0.5, 0.9 to 0.9)) {
            val on = page.evaluate("document.elementFromPoint(${player.x + player.width * x}, ${player.y + player.height * y}).closest('#curtain') !== null")
            assertEquals(true, on, "YouTube's player shows through at ($x, $y)")
        }
        assertTrue(page.locator("#curtain #play").isVisible(), "the play button is on the Curtain")

        page.click("#play")
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
    }

    @Test
    fun `the Curtain lifts only once playback has started, and doesn't come back on pause`() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.navigate("$ORIGIN/fixtures/bre-mci.html")
        page.waitForSelector("#play", Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(5000.0))
        page.evaluate("__yt.state(YT.PlayerState.BUFFERING)")
        assertTrue(page.isVisible("#curtain"), "still covered while buffering")

        page.evaluate("__yt.resume()")
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        page.evaluate("__yt.pause()")
        assertTrue(page.isHidden("#curtain"), "the paused frame stays visible")
        assertTrue(page.isVisible("#shield"), "the Shield comes back instead")
    }

    @Test
    fun `with autoplay, the Curtain is gone as soon as the Highlights play`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
    }

    @Test
    fun `once playing, the mouse never reaches YouTube's player`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        assertFalse(onYouTube(0.5, 0.5), "middle of the picture")
        assertFalse(onYouTube(0.5, 0.05), "under the Shield")

        page.evaluate("__yt.time = 8")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")
        assertFalse(onYouTube(0.5, 0.05), "where the title shows, once the Shield has faded")
        assertFalse(onYouTube(0.05, 0.95), "bottom corner")
        assertEquals("-1", page.getAttribute("#yt-stub", "tabindex"), "YouTube's player can't take keyboard focus")
    }

    @Test
    fun `clicking the picture plays and pauses`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        val playsBefore = page.evaluate("__yt.playCalls") as Int

        clickPicture()
        page.waitForFunction("__yt.pauseCalls === 1 && __yt.current === YT.PlayerState.PAUSED")
        page.waitForFunction("!document.getElementById('shield').classList.contains('faded')")
        clickPicture()
        page.waitForFunction("__yt.playCalls === ${playsBefore + 1}")
    }

    @Test
    fun `Space and K play and pause`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        val playsBefore = page.evaluate("__yt.playCalls") as Int

        page.keyboard().press("Space")
        page.waitForFunction("__yt.pauseCalls === 1 && __yt.current === YT.PlayerState.PAUSED")
        page.keyboard().press("k")
        page.waitForFunction("__yt.playCalls === ${playsBefore + 1} && __yt.current === YT.PlayerState.PLAYING")
        page.keyboard().press("K")
        page.waitForFunction("__yt.pauseCalls === 2")
        assertEquals(0.0, (page.evaluate("window.scrollY") as Number).toDouble(), "Space doesn't scroll the page")
    }

    @Test
    fun `full screen enlarges the whole player, Shield included`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        assertTrue(page.isVisible("#fullscreen"))

        page.click("#fullscreen")
        page.waitForFunction("document.fullscreenElement && document.fullscreenElement.id === 'player'")
        assertEquals("Exit full screen", page.textContent("#fullscreen"))
        assertTrue(page.isVisible("#shield"), "the Shield is still over the title")
        assertFalse(onYouTube(0.5, 0.5), "the layer still takes the mouse")

        page.click("#fullscreen")
        page.waitForFunction("document.fullscreenElement === null")
        assertEquals("Full screen", page.textContent("#fullscreen"))
    }

    @Test
    fun `the Shield comes back when the pointer leaves the player, then fades again`() {
        play()
        page.evaluate("__yt.time = 8")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")
        val box = page.locator("#player").boundingBox()!!
        page.mouse().move(box.x + box.width / 2, box.y + box.height / 2)

        page.mouse().move(box.x + box.width / 2, box.y + box.height + 40)
        assertFalse(faded(), "back as the pointer leaves")
        page.evaluate("__yt.time = 11")
        page.waitForTimeout(400.0)
        assertFalse(faded(), "while YouTube may still show the title")
        page.evaluate("__yt.time = 12")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")
    }

    @Test
    fun `the Shield stays while another window or tab has focus, and fades once the viewer is back`() {
        play()
        page.evaluate("__yt.time = 8")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")

        page.evaluate("window.dispatchEvent(new Event('blur'))")
        assertFalse(faded(), "back when focus moves elsewhere")
        page.evaluate("__yt.time = 30")
        page.waitForTimeout(400.0)
        assertFalse(faded(), "stays however long the viewer is away")

        page.evaluate("window.dispatchEvent(new Event('focus'))")
        page.evaluate("__yt.time = 33")
        page.waitForTimeout(400.0)
        assertFalse(faded(), "covers the first seconds after coming back")
        page.evaluate("__yt.time = 34")
        page.waitForFunction("document.getElementById('shield').classList.contains('faded')")
    }

    @Test
    fun `a Shield closed for good stays closed when focus moves away`() {
        play()
        page.click("#shield-close")
        page.evaluate("window.dispatchEvent(new Event('blur'))")
        assertTrue(faded())
    }

    /** Whether the point, as a fraction of the player's size, would reach YouTube's player. */
    private fun onYouTube(x: Double, y: Double): Boolean {
        val box = page.locator("#player").boundingBox()!!
        return page.evaluate("document.elementFromPoint(${box.x + box.width * x}, ${box.y + box.height * y}).id === 'yt-stub'") as Boolean
    }

    private fun clickPicture() {
        val box = page.locator("#player").boundingBox()!!
        page.mouse().click(box.x + box.width / 2, box.y + box.height * 0.6)
    }

    @Test
    fun `the play button and a loading message are on the Curtain straight away`() {
        page.addInitScript("window.__ytSlowReady = true")
        page.reload()
        page.waitForSelector("#yt-stub", Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED))

        assertTrue(page.locator("#curtain #play").isVisible(), "no waiting for autoplay to fail")
        assertEquals("Loading the highlights…", page.textContent("#curtain-status"))
        assertEquals("status", page.getAttribute("#curtain-status", "role"), "announced to screen readers")
    }

    @Test
    fun `a click before YouTube's player is ready plays as soon as it is`() {
        page.addInitScript("window.__ytSlowReady = true")
        page.reload()
        page.waitForSelector("#yt-stub", Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED))

        page.click("#play")
        assertEquals("Starting the highlights…", page.textContent("#curtain-status"))
        assertTrue(page.isVisible("#curtain"), "still covered until playing")
        assertEquals(0, page.evaluate("__yt.playCalls"))

        page.evaluate("__yt.ready()")
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
    }

    @Test
    fun `if autoplay doesn't start, the Curtain asks the viewer to press play`() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.reload()
        page.waitForFunction("document.getElementById('curtain-status').textContent === 'Press play to start the highlights.'",
            null, Page.WaitForFunctionOptions().setTimeout(5000.0))
        assertTrue(page.isVisible("#play"))
    }

    @Test
    fun `while YouTube buffers, the Curtain says the highlights are starting`() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.reload()
        page.waitForFunction("__yt.playCalls > 0")
        page.evaluate("__yt.state(YT.PlayerState.BUFFERING)")
        assertEquals("Starting the highlights…", page.textContent("#curtain-status"))
        assertTrue(page.isVisible("#curtain"))
    }

    @Test
    fun `connections to YouTube are warmed up while the page loads`() {
        val hosts = page.locator("head link[rel=preconnect]").all().map { it.getAttribute("href") }.toSet()
        assertTrue(setOf("https://www.youtube.com", "https://www.youtube-nocookie.com").all { it in hosts }, hosts.toString())
    }

    @Test
    fun `offers a play button if the browser blocks autoplay`() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.reload()
        page.waitForSelector("#play", Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(5000.0))

        page.click("#play")
        page.waitForSelector("#play", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        assertEquals(2, page.evaluate("__yt.playCalls"))
        assertTrue(page.isVisible("#shield"))
    }

    @Test
    fun `an advert before the Highlights is shown and can be clicked, then the Curtain covers the gap`() {
        waitingToStart()
        page.evaluate("__yt.progress(0, 20)")
        assertTrue(page.isVisible("#curtain"), "still covered until the advert is really playing")

        page.evaluate("__yt.progress(1, 20)")
        assertTrue(page.isHidden("#curtain"))
        assertTrue(onYouTube(0.5, 0.5), "clicks reach the advert")
        assertFalse(onYouTube(0.95, 0.9), "the skip countdown shows the cover image, so it's covered")
        assertTrue(page.isHidden("#more-videos"), "only the smaller corner patch during adverts")
        assertTrue(page.isVisible(".advert-note"))
        assertTrue("Advert from YouTube" in page.textContent(".advert-note")!!)
        assertFalse(onYouTube(0.5, 0.05), "the Shield stays over the title")
        assertEquals(null, page.getAttribute("#yt-stub", "tabindex"), "the keyboard can reach the skip button")

        page.evaluate("__yt.progress(6, 20)")
        assertTrue(onYouTube(0.95, 0.9), "the skip button can be clicked")

        page.evaluate("__yt.progress(0, 120)")
        assertTrue(page.isVisible("#curtain"), "covers the cover image after the advert")
        assertEquals("-1", page.getAttribute("#yt-stub", "tabindex"))

        page.evaluate("__yt.resume()")
        assertTrue(page.isHidden("#curtain"))
        assertTrue(page.isHidden(".advert-note"))
        assertFalse(onYouTube(0.5, 0.5), "the layer is back")
    }

    @Test
    fun `the Curtain comes back just before an advert ends, and lifts again for a second advert`() {
        waitingToStart()
        page.evaluate("__yt.progress(19, 20)")
        page.waitForTimeout(1500.0)
        assertTrue(page.isHidden("#curtain"), "an advert the viewer has paused stays in view")
        page.evaluate("__yt.progress(19.4, 20)")
        assertTrue(page.isVisible("#curtain"))

        page.evaluate("__yt.progress(1, 15)")
        assertTrue(page.isHidden("#curtain"))
        assertFalse(onYouTube(0.95, 0.9), "its skip countdown is covered too")
    }

    @Test
    fun `an advert part way through shows even with the Shield closed, without bringing the Curtain back`() {
        play()
        page.waitForSelector("#curtain", Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN))
        page.click("#shield-close")
        page.evaluate("__yt.progress(1, 20)")
        assertTrue(page.isVisible(".advert-note"))
        assertEquals("1", style("#shield", "opacity"))
        assertTrue(onYouTube(0.5, 0.5))

        page.evaluate("__yt.progress(40, 120)")
        assertTrue(page.isHidden("#curtain"))
        assertTrue(page.isHidden(".advert-note"))
        assertTrue(faded(), "stays closed")
    }

    @Test
    fun `the video's own progress isn't taken for an advert`() {
        waitingToStart()
        page.evaluate("__yt.progress(1, 120.4)")
        assertTrue(page.isVisible("#curtain"))
    }

    @Test
    fun `if the start is slow, the Curtain says an advert may be playing`() {
        page.addInitScript("window.__ytSlowReady = true")
        page.reload()
        page.waitForSelector("#yt-stub", Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED))
        page.click("#play")
        page.evaluate("__yt.events.onStateChange = null; __yt.ready()") // never reports that it's playing
        page.waitForFunction("document.getElementById('curtain-status').textContent.includes('advert')",
            null, Page.WaitForFunctionOptions().setTimeout(7000.0))
        assertTrue(page.isVisible("#curtain"))
    }

    /** The player is ready but the Highlights haven't started, as while YouTube plays an advert. */
    private fun waitingToStart() {
        page.addInitScript("window.__ytAutoplayBlocked = true")
        page.reload()
        page.waitForFunction("window.__yt && __yt.playCalls > 0")
    }

    @Test
    fun `plays right to the end`() {
        play()
        page.evaluate("__yt.time = __yt.duration - 0.1")
        page.waitForTimeout(600.0)

        assertEquals(1, page.locator("#yt-stub").count())
        assertFalse(page.evaluate("__yt.stopped") as Boolean)
        assertEquals(0, page.locator("#finished").count())
    }

    @Test
    fun `removes the player and shows Finished when the video ends`() {
        play()
        page.evaluate("__yt.end()")
        page.waitForSelector("#finished")

        assertTrue(page.evaluate("__yt.destroyed") as Boolean)
        assertEquals(0, page.locator("#player").count(), "player container removed")
        assertEquals(0, page.locator("iframe").count())
        assertEquals("../index.html", page.getAttribute("#finished a", "href"))
    }

    @Test
    fun `player is at least YouTube's minimum size on a small phone`() {
        page.setViewportSize(320, 640)
        val box = page.locator("#player").boundingBox()!!

        assertTrue(box.width >= 200 && box.height >= 200, "player was ${box.width} x ${box.height}")
    }

    /** Waits for the player to load and start, as it does on its own. */
    private fun play() {
        page.waitForSelector("#yt-stub", Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED))
        page.waitForFunction("__yt.playCalls > 0")
    }

    private fun faded() = page.evaluate("document.getElementById('shield').classList.contains('faded')") as Boolean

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
