package spoilsport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One official YouTube channel the site watches for Highlights. See GLOSSARY.md.
 *
 * A broadcaster or competition channel covers the [competitions] listed; a club channel names its [club] and covers
 * that team's Fixtures in any Competition. The channel is given by [channelId] or, until that's known, its [handle].
 */
@Serializable
data class Source(
    val id: String,
    val name: String,
    val channelId: String? = null,
    val handle: String? = null,
    val competitions: Set<String> = emptySet(),
    val club: String? = null,
    val sections: Set<String> = setOf(Sections.MEN),
    val tier: Int = 1,
    val rule: PairingRuleKind = PairingRuleKind.STANDARD,
) {
    init {
        require(channelId != null || handle != null) { "Source $id needs a channelId or a handle" }
    }

    fun covers(fixture: Fixture): Boolean =
        fixture.section in sections &&
            if (club != null) fixture.homeTeam == club || fixture.awayTeam == club else fixture.competition in competitions

    /**
     * Whether a title must say which Section it's about: women's videos say "Women", "Lionesses" and so on, men's don't.
     * True for Sources posting for both Sections, and for loose ones, whose channels discuss football of either.
     */
    val marksSections: Boolean get() = sections.size > 1 || rule == PairingRuleKind.LOOSE
}

/** Other names a team goes by in video titles. An Alias with a [section] applies only to that Section's team. */
@Serializable
data class TeamAliases(val team: String, val aliases: List<String>, val section: String? = null)

class Aliases(entries: List<TeamAliases>) {
    private val entries = entries.toList()

    /** The team's own name first, then its Aliases. */
    fun namesFor(team: String, section: String? = null): List<String> =
        listOf(team) + entries.filter { it.team == team && (it.section == null || section == null || it.section == section) }.flatMap { it.aliases }
}

object Config {
    private val json = Json { ignoreUnknownKeys = true }

    fun sources(): List<Source> = json.decodeFromString(resource("sources.json"))

    fun aliases(): Aliases = Aliases(json.decodeFromString(resource("aliases.json")))

    fun sections(): List<SectionConfig> = json.decodeFromString(resource("sections.json"))

    /** Every Featured Team's name, in either Section. */
    fun featuredTeamNames(): Set<String> = sections().flatMap { it.featuredTeams }.map { it.name }.toSet()

    private fun resource(name: String): String =
        requireNotNull(Config::class.java.classLoader.getResource(name)) { "Missing resource $name" }.readText()
}
