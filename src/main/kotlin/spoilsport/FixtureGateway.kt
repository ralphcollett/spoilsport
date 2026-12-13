package spoilsport

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/** Where the Build gets Fixtures from. */
fun interface FixtureGateway {
    fun fixtures(window: CatchUpWindow): List<Fixture>

    /**
     * Like [fixtures], but reusing what an earlier run already fetched. Gateways that cache override this;
     * the days they return are handed to the next run through [BuildState].
     */
    fun refresh(window: CatchUpWindow, cached: List<FixtureDay>): FixtureRefresh = FixtureRefresh(fixtures(window), emptyList())
}

data class FixtureRefresh(val fixtures: List<Fixture>, val days: List<FixtureDay>)

/** The Featured Teams' Fixtures one feed reported for one date, and when it was asked. Never holds scores. */
@Serializable
data class FixtureDay(
    val feed: String,
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    @Serializable(with = InstantSerializer::class) val fetchedAt: Instant,
    val fixtures: List<Fixture>,
)
