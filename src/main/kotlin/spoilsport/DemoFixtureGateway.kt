package spoilsport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId

/**
 * Stand-in Fixture source until real Fixture Ingestion (issue #7) lands.
 * Demo Fixtures are dated relative to today so the published site always has something to show.
 */
class DemoFixtureGateway(
    private val clock: Clock,
    private val zone: ZoneId = UK,
    private val json: String = loadResource("demo-fixtures.json"),
) : FixtureGateway {

    @Serializable
    private data class DemoFixture(
        val homeTeam: String,
        val awayTeam: String,
        val competition: String,
        val daysFromToday: Long,
        val kickOff: String,
        val status: FixtureStatus = FixtureStatus.SCHEDULED,
    )

    override fun fixtures(window: CatchUpWindow): List<Fixture> {
        val today = clock.instant().atZone(zone).toLocalDate()
        return Json.decodeFromString<List<DemoFixture>>(json).mapIndexed { index, demo ->
            val kickOff = today.plusDays(demo.daysFromToday).atTime(LocalTime.parse(demo.kickOff)).atZone(zone).toInstant()
            Fixture(
                id = "demo-$index",
                homeTeam = demo.homeTeam,
                awayTeam = demo.awayTeam,
                competition = demo.competition,
                kickOff = kickOff,
                status = demo.status,
            )
        }
    }

    private companion object {
        fun loadResource(name: String): String =
            requireNotNull(DemoFixtureGateway::class.java.classLoader.getResource(name)) { "Missing resource $name" }
                .readText()
    }
}
