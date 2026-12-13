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
)

enum class FixtureStatus {
    SCHEDULED,
    POSTPONED,
    ABANDONED,
}
