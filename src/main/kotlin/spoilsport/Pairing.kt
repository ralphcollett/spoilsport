package spoilsport

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.time.Duration
import java.time.Instant

/** A Fixture's Highlights: the video paired with it, and where it came from. */
@Serializable
data class PairedVideo(
    val fixtureId: String,
    val videoId: String,
    val sourceId: String,
    @Serializable(with = InstantSerializer::class) val uploadedAt: Instant,
)

/** A Source's test for whether one of its videos is a Fixture's Highlights. See GLOSSARY.md. */
fun interface PairingRule {
    fun matches(fixture: Fixture, upload: Upload, details: VideoDetails): Boolean
}

/**
 * The default Pairing Rule: uploaded within a day of kick-off, both teams named in the title (by name or Alias),
 * the title says "highlights", and the video is a typical highlights length (rules out Shorts and full replays).
 */
class DefaultPairingRule(
    private val aliases: Aliases,
    private val window: Duration = Duration.ofHours(24),
    private val shortest: Duration = Duration.ofMinutes(2),
    private val longest: Duration = Duration.ofMinutes(20),
) : PairingRule {
    override fun matches(fixture: Fixture, upload: Upload, details: VideoDetails): Boolean {
        val title = normalised(upload.title)
        return !upload.publishedAt.isBefore(fixture.kickOff) &&
            upload.publishedAt.isBefore(fixture.kickOff.plus(window)) &&
            details.duration >= shortest && details.duration <= longest &&
            containsWord(title, "highlights") &&
            names(fixture.homeTeam, title) && names(fixture.awayTeam, title)
    }

    private fun names(team: String, title: String) = aliases.namesFor(team).any { containsWord(title, normalised(it)) }

    private fun containsWord(text: String, phrase: String) = " $text ".contains(" $phrase ")

    private fun normalised(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
}

/**
 * Pairing: finds Highlights for Fixtures that have none yet. One video per Fixture; within this ticket's single
 * Source the earliest qualifying upload wins. Existing Pairings are kept.
 */
class Pairing(private val sources: List<Source>, private val rule: PairingRule) {
    fun pair(
        fixtures: List<Fixture>,
        uploads: List<Upload>,
        details: Map<String, VideoDetails>,
        existing: Map<String, PairedVideo>,
        now: Instant,
    ): Map<String, PairedVideo> {
        val paired = existing.toMutableMap()
        val usedVideos = existing.values.map { it.videoId }.toMutableSet()
        val sourcesById = sources.associateBy { it.id }

        val unpaired = fixtures
            .filter { it.id !in paired && it.status == FixtureStatus.SCHEDULED && !it.kickOff.isAfter(now) }
            .sortedBy { it.kickOff }

        for (fixture in unpaired) {
            val best = uploads
                .filter { it.videoId !in usedVideos }
                .filter { sourcesById[it.sourceId]?.covers(fixture) == true }
                .filter { upload ->
                    val info = details[upload.videoId] ?: return@filter false
                    info.isPublic && info.embeddable && info.playableInUk && rule.matches(fixture, upload, info)
                }
                .minByOrNull { it.publishedAt } ?: continue

            paired[fixture.id] = PairedVideo(fixture.id, best.videoId, best.sourceId, best.publishedAt)
            usedVideos += best.videoId
        }
        return paired
    }
}
