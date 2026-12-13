package spoilsport

import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.ZoneId

/**
 * One scheduled run: fetch Fixtures for the Catch-up Window, poll Sources for Highlights, and generate the
 * static site plus the state the next run needs. Writes nothing if any page fails the [SpoilerLeakCheck].
 */
class Build(
    private val fixtures: FixtureGateway,
    private val clock: Clock,
    private val videos: VideoGateway = VideoGateway.None,
    private val sources: List<Source> = emptyList(),
    private val aliases: Aliases = Aliases(emptyList()),
    private val featuredTeams: Set<String> = Config.featuredTeamNames(),
    private val previousState: () -> BuildState = { BuildState() },
    private val zone: ZoneId = UK,
) {
    fun run(outputDir: Path) {
        val now = clock.instant()
        val window = CatchUpWindow.at(now, zone)
        val previous = previousState()
        val fetched = fixtures.refresh(window, previous.fixtureDays)
        val listed = fetched.fixtures.filter { it.kickOff in window }
        val listedIds = listed.map { it.id }.toSet()

        // Keep earlier Pairings and alternatives only for Fixtures still in the Catch-up Window, and re-check them:
        // Highlights that are no longer watchable are Withdrawn, falling back to the next-best alternative.
        val pairing = Pairing(sources, Titles(aliases, featuredTeams))
        val stored = PairingResult(
            previous.pairings.filter { it.fixtureId in listedIds }.associateBy { it.fixtureId },
            previous.alternatives.filter { it.fixtureId in listedIds },
        )
        val rechecked = if (videos === VideoGateway.None || (stored.pairings.isEmpty() && stored.alternatives.isEmpty())) stored
        else pairing.recheck(stored.pairings, stored.alternatives, videos.details((stored.pairings.values + stored.alternatives).map { it.videoId }))
        for (gone in rechecked.withdrawn) {
            println("Withdrawn ${gone.fixtureId} (${gone.sourceId}): " + (rechecked.pairings[gone.fixtureId]?.let { "fell back to ${it.sourceId}" } ?: "no fallback"))
        }
        val existing = rechecked.pairings

        // Only poll Sources that could still supply Highlights for a Fixture waiting for them: keeps quota use low.
        val channels = previous.channels.filterKeys { handle -> sources.any { it.handle == handle } }.toMutableMap()
        val polled = previous.polledAt.filterKeys { id -> sources.any { it.id == id } }.toMutableMap()
        val uploads = sources.flatMap { source ->
            val since = pairing.pollFrom(source, listed, existing, polled[source.id], now) ?: return@flatMap emptyList()
            val channelId = source.channelId ?: source.handle?.let { handle -> channels[handle] ?: resolve(handle)?.also { channels[handle] = it } }
            if (channelId == null) emptyList() else videos.uploads(source, channelId, since).also { polled[source.id] = now }
        }
        val result = pairing.pair(listed, uploads, videos::details, existing, rechecked.alternatives, now)
        val pairings = result.pairings

        val pages = buildMap {
            put("index.html", ListPage(today = now.atZone(zone).toLocalDate(), zone = zone).render(listed, pairings.keys))
            val watchPage = WatchPage(zone)
            for (fixture in listed) {
                val video = pairings[fixture.id] ?: continue
                put(fixture.watchPage, watchPage.render(fixture, video))
            }
        }

        val pairedTitles = uploads.filter { upload -> pairings.values.any { it.videoId == upload.videoId } }.map { it.title }
        for ((name, content) in pages) {
            val leaks = SpoilerLeakCheck.leaks(content) + SpoilerLeakCheck.titles(content, pairedTitles)
            if (leaks.isNotEmpty()) throw SpoilerLeakException(name, leaks)
        }

        Files.createDirectories(outputDir)
        for ((name, content) in pages) {
            val file = outputDir.resolve(name)
            Files.createDirectories(file.parent)
            Files.writeString(file, content)
        }
        Files.writeString(outputDir.resolve(BuildState.FILE_NAME), BuildState(
            pairings = pairings.values.sortedBy { it.fixtureId },
            fixtureDays = fetched.days,
            channels = channels.toSortedMap(),
            polledAt = polled.toSortedMap(),
            alternatives = result.alternatives.sortedWith(compareBy({ it.fixtureId }, { it.videoId })),
        ).toJson())
    }

    private fun resolve(handle: String): String? {
        if (videos === VideoGateway.None) return null
        val channelId = videos.channelId(handle)
        if (channelId == null) System.err.println("No YouTube channel found for $handle") else println("Resolved $handle to $channelId")
        return channelId
    }
}
