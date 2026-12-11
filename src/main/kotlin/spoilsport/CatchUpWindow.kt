package spoilsport

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The span of Fixtures the site lists: kicked off in the past 7 days, plus all of today's (UK time). */
data class CatchUpWindow(val start: Instant, val end: Instant) {
    operator fun contains(kickOff: Instant): Boolean = !kickOff.isBefore(start) && kickOff.isBefore(end)

    companion object {
        val LENGTH: Duration = Duration.ofDays(7)

        fun at(now: Instant, zone: ZoneId = UK): CatchUpWindow {
            val startOfTomorrow = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
            return CatchUpWindow(start = now.minus(LENGTH), end = startOfTomorrow)
        }
    }
}

val UK: ZoneId = ZoneId.of("Europe/London")
