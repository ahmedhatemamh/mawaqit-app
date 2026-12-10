package work.ahmedhatem.mawaqit.widget

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SmallWidgetTest {
    private val now = Instant.parse("2026-12-07T10:00:00Z")

    @Test fun wholeMinutesAreExact() = assertEquals(5, minutesUntil(now, now.plusSeconds(300)))

    @Test fun partOfAMinuteRoundsUp() = assertEquals(6, minutesUntil(now, now.plusSeconds(301)))

    @Test fun lastSecondsShowOneMinuteNotZero() = assertEquals(1, minutesUntil(now, now.plusSeconds(1)))

    @Test fun aTimeAlreadyReachedStillShowsOneMinute() = assertEquals(1, minutesUntil(now, now.minusSeconds(30)))

    @Test fun longWaitsCountHours() = assertEquals(185, minutesUntil(now, now.plusSeconds(185 * 60L)))

    @Test fun nextMinuteStartIsTheFollowingWholeMinute() {
        assertEquals(Instant.parse("2026-12-07T10:01:00Z"), WidgetUpdater.nextMinuteStart(Instant.parse("2026-12-07T10:00:00Z")))
        assertEquals(Instant.parse("2026-12-07T10:01:00Z"), WidgetUpdater.nextMinuteStart(Instant.parse("2026-12-07T10:00:59.999Z")))
    }
}
