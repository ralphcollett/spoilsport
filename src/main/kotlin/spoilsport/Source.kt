package spoilsport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One official YouTube channel the site watches for Highlights. See GLOSSARY.md. */
@Serializable
data class Source(
    val id: String,
    val name: String,
    val channelId: String,
    val competitions: Set<String>,
) {
    fun covers(fixture: Fixture): Boolean = fixture.competition in competitions
}

/** Other names a Featured Team goes by in video titles. */
@Serializable
data class TeamAliases(val team: String, val aliases: List<String>)

class Aliases(entries: List<TeamAliases>) {
    private val byTeam = entries.associate { it.team to it.aliases }

    /** The team's own name first, then its Aliases. */
    fun namesFor(team: String): List<String> = listOf(team) + byTeam[team].orEmpty()
}

object Config {
    private val json = Json { ignoreUnknownKeys = true }

    fun sources(): List<Source> = json.decodeFromString(resource("sources.json"))

    fun aliases(): Aliases = Aliases(json.decodeFromString(resource("aliases.json")))

    fun sections(): List<SectionConfig> = json.decodeFromString(resource("sections.json"))

    private fun resource(name: String): String =
        requireNotNull(Config::class.java.classLoader.getResource(name)) { "Missing resource $name" }.readText()
}
