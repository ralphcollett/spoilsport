package spoilsport

import kotlinx.serialization.Serializable
import java.time.Instant

/** A single scheduled competitive meeting of two teams in a Competition. See GLOSSARY.md. */
@Serializable
data class Fixture(
    val id: String,
    val homeTeam: String,
    val awayTeam: String,
    val competition: String,
    @Serializable(with = InstantSerializer::class) val kickOff: Instant,
    val status: FixtureStatus = FixtureStatus.SCHEDULED,
    val section: String = Sections.MEN,
)

/** The names of the two Sections, as used in sections.json, sources.json and aliases.json. */
object Sections {
    const val MEN = "Men's"
    const val WOMEN = "Women's"
}

enum class FixtureStatus {
    SCHEDULED,
    POSTPONED,
    ABANDONED,
}
