package spoilsport

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.Route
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

/** Browser tests of the Section toggle: men's by default, remembered on the device, on every page. */
class SectionToggleBrowserTest {
    @TempDir lateinit var site: Path
    private lateinit var context: BrowserContext
    private lateinit var page: Page

    private val sunday = Instant.parse("2026-12-06T15:00:00Z")
    private val men = Fixture("bre-mci", "Brentford", "Manchester City", "Premier League", sunday)
    private val women = Fixture("ars-eve-w", "Arsenal", "Everton", "WSL", sunday, section = Sections.WOMEN)

    @BeforeEach
    fun setUp() {
        Build(
            fixtures = { listOf(men, women) },
            clock = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneOffset.UTC),
            previousState = { BuildState(listOf(PairedVideo(women.id, "bwslArsEve", "barclays-wsl", sunday.plusSeconds(9000)))) },
        ).run(site)
        context = browser.newContext()
        context.route("$ORIGIN/**") { route ->
            val file = site.resolve(route.request().url().removePrefix("$ORIGIN/"))
            if (Files.isRegularFile(file)) route.fulfill(Route.FulfillOptions().setContentType("text/html; charset=utf-8").setBodyBytes(Files.readAllBytes(file)))
            else route.fulfill(Route.FulfillOptions().setStatus(404))
        }
        context.route(Regex("^https?://(?!spoilsport\\.test).*").toPattern()) { it.abort() }
        page = context.newPage()
        page.navigate("$ORIGIN/index.html")
    }

    @AfterEach
    fun tearDown() = context.close()

    @Test
    fun `a first visit shows the men's Section`() {
        assertTrue(page.isVisible("[data-fixture-id=bre-mci]"))
        assertFalse(page.isVisible("[data-fixture-id=ars-eve-w]"))
        assertEquals("true", page.getAttribute("nav.section-toggle button[data-section=men]", "aria-pressed"))
    }

    @Test
    fun `the toggle switches Section and the choice is remembered`() {
        page.click("nav.section-toggle button[data-section=women]")
        assertTrue(page.isVisible("[data-fixture-id=ars-eve-w]"))
        assertFalse(page.isVisible("[data-fixture-id=bre-mci]"))

        page.reload()
        assertTrue(page.isVisible("[data-fixture-id=ars-eve-w]"), "still women's after a reload")
        assertEquals("women", page.evaluate("localStorage.getItem('spoilsport.section')"))

        page.click("nav.section-toggle button[data-section=men]")
        page.reload()
        assertTrue(page.isVisible("[data-fixture-id=bre-mci]"))
    }

    @Test
    fun `a watch page shows its own Section, and the toggle leads back to the chosen list`() {
        page.navigate("$ORIGIN/fixtures/ars-eve-w.html")
        assertEquals("true", page.getAttribute("nav.section-toggle button[data-section=women]", "aria-pressed"))

        page.click("nav.section-toggle button[data-section=men]")
        page.waitForURL("$ORIGIN/index.html")
        assertTrue(page.isVisible("[data-fixture-id=bre-mci]"))
        assertEquals("men", page.evaluate("localStorage.getItem('spoilsport.section')"))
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
