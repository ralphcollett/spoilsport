package spoilsport

import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.ZoneId

/**
 * One scheduled run: fetch Fixtures for the Catch-up Window and generate the static site.
 * Throws (and writes nothing) if any page fails the [SpoilerLeakCheck].
 */
class Build(
    private val fixtures: FixtureGateway,
    private val clock: Clock,
    private val zone: ZoneId = UK,
) {
    fun run(outputDir: Path) {
        val now = clock.instant()
        val window = CatchUpWindow.at(now, zone)
        val listed = fixtures.fixtures(window).filter { it.kickOff in window }

        val pages = mapOf(
            "index.html" to ListPage(today = now.atZone(zone).toLocalDate(), zone = zone).render(listed),
        )

        for ((name, content) in pages) {
            val leaks = SpoilerLeakCheck.leaks(content)
            if (leaks.isNotEmpty()) throw SpoilerLeakException(name, leaks)
        }

        Files.createDirectories(outputDir)
        for ((name, content) in pages) {
            Files.writeString(outputDir.resolve(name), content)
        }
    }
}
