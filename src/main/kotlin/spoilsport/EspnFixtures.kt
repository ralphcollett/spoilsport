package spoilsport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Fixture Ingestion from ESPN's public scoreboard JSON (see docs/adr/0004-fixtures-from-espn.md): one request per
 * Competition per date. Dates whose results are settled are reused from the previous run, so a normal run only
 * asks about today (and yesterday until midday), and only often for Competitions with Featured Teams playing.
 */
class EspnFixtures(
    private val http: Http,
    private val sections: List<SectionConfig>,
    private val clock: Clock,
    private val zone: ZoneId = UK,
    private val baseUrl: String = "https://site.api.espn.com/apis/site/v2/sports/soccer",
) : FixtureGateway {
    private val featured = sections.flatMap { section -> section.featuredTeams.map { it.espnId } }.toSet()

    override fun fixtures(window: CatchUpWindow): List<Fixture> = refresh(window, emptyList()).fixtures

    override fun refresh(window: CatchUpWindow, cached: List<FixtureDay>): FixtureRefresh {
        val now = clock.instant()
        val today = now.atZone(zone).toLocalDate()
        // ESPN files Fixtures under US dates, which can be a day behind the UK's, so look one day further back.
        val dates = generateSequence(window.start.atZone(zone).toLocalDate().minusDays(1)) { it.plusDays(1) }
            .takeWhile { !it.isAfter(today) }
            .toList()
        val previous = cached.associateBy { it.feed to it.date }

        val days = sections.flatMap { section -> section.competitions.map { section.section to it } }.flatMap { (section, competition) ->
            dates.map { date ->
                previous[competition.espn to date]?.takeUnless { isStale(it, now) }
                    // Section and name always come from today's configuration, not from what was cached.
                    ?.let { day -> day.copy(fixtures = day.fixtures.map { it.copy(section = section, competition = competition.name) }) }
                    ?: fetch(section, competition, date, now)
            }
        }

        // A rescheduled Fixture keeps its id: the most recently fetched date wins, so it moves to its new date.
        val fixtures = days.sortedBy { it.fetchedAt }
            .flatMap { it.fixtures }
            .associateBy { it.id }
            .values
            .filter { it.kickOff in window }
        return FixtureRefresh(fixtures, days)
    }

    private fun isStale(day: FixtureDay, now: Instant): Boolean {
        val settled = !day.fetchedAt.isBefore(day.date.plusDays(1).atStartOfDay(zone).toInstant().plus(SETTLED_AFTER))
        return when {
            settled -> false
            day.fixtures.isNotEmpty() -> true
            else -> !Duration.between(day.fetchedAt, now).minus(QUIET_REFRESH).isNegative
        }
    }

    private fun fetch(section: String, competition: CompetitionFeed, date: LocalDate, now: Instant): FixtureDay {
        val body = http.get("$baseUrl/${competition.espn}/scoreboard?dates=${date.format(DateTimeFormatter.BASIC_ISO_DATE)}")
        val events = body?.let { json.decodeFromString<Scoreboard>(it).events }.orEmpty()
        return FixtureDay(competition.espn, date, now, events.mapNotNull { it.toFixture(section, competition.name) })
    }

    private fun Event.toFixture(section: String, competitionName: String): Fixture? {
        val sides = competitions.firstOrNull()?.competitors ?: return null
        val home = sides.firstOrNull { it.homeAway == "home" } ?: return null
        val away = sides.firstOrNull { it.homeAway == "away" } ?: return null
        if (home.team.id !in featured && away.team.id !in featured) return null
        return Fixture(
            id = "espn-$id",
            homeTeam = home.team.displayName,
            awayTeam = away.team.displayName,
            competition = competitionName,
            kickOff = OffsetDateTime.parse(date).toInstant(),
            status = when (status.type.name) {
                "STATUS_POSTPONED", "STATUS_CANCELED" -> FixtureStatus.POSTPONED
                "STATUS_ABANDONED" -> FixtureStatus.ABANDONED
                else -> FixtureStatus.SCHEDULED
            },
            section = section,
        )
    }

    // Only the fields needed are read. Scores are deliberately never parsed.
    @Serializable private data class Scoreboard(val events: List<Event> = emptyList())
    @Serializable private data class Event(val id: String, val date: String, val status: Status, val competitions: List<Competition> = emptyList())
    @Serializable private data class Status(val type: StatusType)
    @Serializable private data class StatusType(val name: String)
    @Serializable private data class Competition(val competitors: List<Competitor> = emptyList())
    @Serializable private data class Competitor(val homeAway: String, val team: Team)
    @Serializable private data class Team(val id: String, val displayName: String)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** A date's statuses are taken as final once this long after it ends (UK), covering US-dated late kick-offs. */
        val SETTLED_AFTER: Duration = Duration.ofHours(12)

        /** How often to re-check an unsettled date on which no Featured Team was playing when last asked. */
        val QUIET_REFRESH: Duration = Duration.ofHours(3)
    }
}
