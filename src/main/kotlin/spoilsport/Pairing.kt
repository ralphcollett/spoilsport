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

/**
 * A Source's test, on title and upload time, for whether one of its videos is a Fixture's Highlights.
 * See GLOSSARY.md. Length and playability are checked by [Pairing] for every Source alike.
 */
fun interface PairingRule {
    fun matches(fixture: Fixture, upload: Upload): Boolean
}

/** The Pairing Rules a Source can use, named in sources.json. */
@Serializable
enum class PairingRuleKind {
    /** Uploaded within a day of kick-off; the title says "highlights" and names both teams. */
    STANDARD,

    /** As [STANDARD], for channels whose highlights titles don't say "highlights" (e.g. the Emirates FA Cup). */
    UNLABELLED,

    /**
     * For free-text titles (e.g. ESPN UK): names a Featured Team, uploaded between 90 minutes and 12 hours after
     * kick-off. Such channels also talk about the other Section's football, so the title must mark the Section.
     */
    LOOSE,
}

/** Reads video titles: team names (with Aliases), the women's marker, and words that mean "not the Highlights". */
class Titles(private val aliases: Aliases, private val featuredTeams: Set<String>) {

    fun names(title: String, team: String, section: String): Boolean {
        val text = normalised(title)
        if (aliases.namesFor(team, section).any { containsWord(text, normalised(it)) }) return true
        // Opponents from outside the Featured Teams go by many names ("RB Leipzig", "Leipzig"): any distinctive word will do.
        return team !in featuredTeams && significantWords(team).any { containsWord(text, it) }
    }

    fun namesFeaturedTeam(title: String, fixture: Fixture): Boolean =
        listOf(fixture.homeTeam, fixture.awayTeam).any { it in featuredTeams && names(title, it, fixture.section) }

    fun saysHighlights(title: String) = containsWord(normalised(title), "highlights")

    fun saysWomen(title: String): Boolean = normalised(title).split(" ").any { it in WOMEN_MARKERS }

    /** Other uploads about the same Fixture that are never its Highlights (see GLOSSARY.md: Highlights). */
    fun isOtherFootage(title: String): Boolean {
        val text = normalised(title)
        return NOT_HIGHLIGHTS.any { containsWord(text, it) }
    }

    private fun significantWords(team: String) = normalised(team).split(" ").filter { it.length >= 4 && it !in GENERIC_WORDS }

    private fun containsWord(text: String, phrase: String) = phrase.isNotEmpty() && " $text ".contains(" $phrase ")

    private fun normalised(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private companion object {
        val WOMEN_MARKERS = setOf("women", "womens", "wfc", "lionesses", "wsl", "ladies")
        val NOT_HIGHLIGHTS = listOf(
            "extended", "key moments", "live", "full match", "press conference", "preview", "reaction", "interview", "shorts",
            // Other teams of the same club, and old Fixtures re-shown.
            "academy", "youth", "u18", "u18s", "u21", "u21s", "u23", "u23s", "classic",
        )
        val GENERIC_WORDS = setOf("real", "club", "city", "united", "town", "sporting", "athletic", "atletico", "saint", "football", "calcio")
    }
}

class PairingRules(private val titles: Titles) {
    fun forSource(source: Source): PairingRule = when (source.rule) {
        PairingRuleKind.STANDARD -> PairingRule { fixture, upload ->
            withinADay(fixture, upload) && titles.saysHighlights(upload.title) && bothNamed(fixture, upload)
        }
        PairingRuleKind.UNLABELLED -> PairingRule { fixture, upload -> withinADay(fixture, upload) && bothNamed(fixture, upload) }
        PairingRuleKind.LOOSE -> PairingRule { fixture, upload ->
            val sinceKickOff = Duration.between(fixture.kickOff, upload.publishedAt)
            sinceKickOff >= Duration.ofMinutes(90) && sinceKickOff < Duration.ofHours(12) && titles.namesFeaturedTeam(upload.title, fixture)
        }
    }

    private fun withinADay(fixture: Fixture, upload: Upload) =
        !upload.publishedAt.isBefore(fixture.kickOff) && upload.publishedAt.isBefore(fixture.kickOff.plus(Pairing.UPLOAD_WINDOW))

    private fun bothNamed(fixture: Fixture, upload: Upload) =
        titles.names(upload.title, fixture.homeTeam, fixture.section) && titles.names(upload.title, fixture.awayTeam, fixture.section)
}

/**
 * Pairing with Source Ranking: one video per Fixture, chosen by tier (1 beats 2 beats 3), then earliest upload.
 * A Fixture paired from a lower tier switches when a better-tier video turns up; same-tier uploads never replace it.
 * Video details are only fetched for uploads whose title already qualifies.
 */
class Pairing(private val sources: List<Source>, private val titles: Titles) {
    private val rules = PairingRules(titles)
    private val sourcesById = sources.associateBy { it.id }

    fun pair(
        fixtures: List<Fixture>,
        uploads: List<Upload>,
        details: (Collection<String>) -> Map<String, VideoDetails>,
        existing: Map<String, PairedVideo>,
        now: Instant,
    ): Map<String, PairedVideo> {
        val paired = existing.toMutableMap()

        val candidates = contested(fixtures, existing, now).associateWith { fixture ->
            val toBeat = existing[fixture.id]?.let { tierOf(it.sourceId) } ?: Int.MAX_VALUE
            uploads.filter { upload ->
                val source = sourcesById[upload.sourceId] ?: return@filter false
                source.tier < toBeat &&
                    source.covers(fixture) &&
                    (!source.marksSections || titles.saysWomen(upload.title) == (fixture.section == Sections.WOMEN)) &&
                    !titles.isOtherFootage(upload.title) &&
                    rules.forSource(source).matches(fixture, upload)
            }
        }.filterValues { it.isNotEmpty() }
        if (candidates.isEmpty()) return paired

        val info = details(candidates.values.flatten().map { it.videoId }.distinct())
        for ((fixture, uploadsForFixture) in candidates) {
            val usedElsewhere = paired.filterKeys { it != fixture.id }.values.map { it.videoId }.toSet()
            val best = uploadsForFixture
                .filter { it.videoId !in usedElsewhere }
                .filter { upload -> info[upload.videoId]?.let(::watchable) == true }
                .minWithOrNull(compareBy({ tierOf(it.sourceId) }, { it.publishedAt })) ?: continue
            paired[fixture.id] = PairedVideo(fixture.id, best.videoId, best.sourceId, best.publishedAt)
        }
        return paired
    }

    /**
     * Whether to poll a Source this run: while a played Fixture it covers has no Highlights, or only Highlights from
     * a lower tier, until the Source has been polled at least once after that Fixture's upload window closed.
     * A new Source catches up in one poll. Returns the earliest such kick-off (how far back to look), or null.
     */
    fun pollFrom(source: Source, fixtures: List<Fixture>, existing: Map<String, PairedVideo>, lastPolled: Instant?, now: Instant): Instant? =
        contested(fixtures, existing, now).filter { fixture ->
            source.covers(fixture) &&
                source.tier < (existing[fixture.id]?.let { tierOf(it.sourceId) } ?: Int.MAX_VALUE) &&
                (lastPolled == null || lastPolled.isBefore(fixture.kickOff.plus(UPLOAD_WINDOW)))
        }.minOfOrNull { it.kickOff }

    fun shouldPoll(source: Source, fixtures: List<Fixture>, existing: Map<String, PairedVideo>, lastPolled: Instant?, now: Instant): Boolean =
        pollFrom(source, fixtures, existing, lastPolled, now) != null

    /** Played Fixtures (not Postponed or Abandoned) whose Highlights could still be found or bettered. */
    private fun contested(fixtures: List<Fixture>, existing: Map<String, PairedVideo>, now: Instant): List<Fixture> =
        fixtures
            .filter { it.status == FixtureStatus.SCHEDULED && !it.kickOff.isAfter(now) }
            .filter { fixture -> existing[fixture.id]?.let { tierOf(it.sourceId) > BEST_TIER } ?: true }
            .sortedBy { it.kickOff }

    /** A Pairing from a Source no longer configured ranks below every tier, so any configured Source replaces it. */
    private fun tierOf(sourceId: String) = sourcesById[sourceId]?.tier ?: Int.MAX_VALUE

    private fun watchable(video: VideoDetails) =
        video.isPublic && video.embeddable && video.playableInUk && video.duration >= SHORTEST && video.duration <= LONGEST

    companion object {
        const val BEST_TIER = 1

        /** Typical highlights length: rules out Shorts and full replays. */
        val SHORTEST: Duration = Duration.ofMinutes(2)
        val LONGEST: Duration = Duration.ofMinutes(20)

        /** How long after kick-off a Source has to upload the Highlights (the Pairing Rules' latest upload time). */
        val UPLOAD_WINDOW: Duration = Duration.ofHours(24)
    }
}
