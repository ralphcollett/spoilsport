package spoilsport

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readText
import kotlin.test.assertEquals

/** Replays recorded responses: the first registered URL prefix that matches wins. Unknown URLs are 404s. */
class FakeHttp : Http {
    private val routes = mutableListOf<Pair<String, () -> String?>>()
    val requested = mutableListOf<String>()

    fun on(urlPrefix: String, body: () -> String?) = apply { routes += urlPrefix to body }
    fun onResource(urlPrefix: String, resource: String) = on(urlPrefix) { resource(resource) }

    override fun get(url: String): String? {
        requested += url
        return routes.firstOrNull { url.startsWith(it.first) }?.second?.invoke()
    }
}

fun resource(name: String): String =
    requireNotNull(FakeHttp::class.java.classLoader.getResource(name)) { "Missing test resource $name" }.readText()

/** Scans every generated HTML page, so new pages are covered automatically. */
fun assertNoSpoilersInSite(site: Path, titles: Collection<String> = emptyList()) {
    Files.walk(site).use { paths ->
        paths.filter { it.extension == "html" }.forEach { page ->
            val content = page.readText()
            assertEquals(emptyList(), SpoilerLeakCheck.leaks(content), "scoreline in ${site.relativize(page)}")
            assertEquals(emptyList(), SpoilerLeakCheck.titles(content, titles), "video title in ${site.relativize(page)}")
        }
    }
}
