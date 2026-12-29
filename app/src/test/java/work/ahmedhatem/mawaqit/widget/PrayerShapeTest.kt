package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class PrayerShapeTest {
    @Test fun aSmallSquareIsTheCountdown() = assertEquals(PrayerShape.SMALL, prayerShape(110f, 70f))

    @Test fun theSmallestSizeIsStillTheCountdown() = assertEquals(PrayerShape.SMALL, prayerShape(70f, 70f))

    @Test fun aWideShortOneIsTheStrip() {
        assertEquals(PrayerShape.STRIP, prayerShape(250f, 70f))
        assertEquals(PrayerShape.STRIP, prayerShape(180f, 109f))
        assertEquals(PrayerShape.SMALL, prayerShape(179f, 109f))
    }

    @Test fun aNarrowHighOneIsTheList() {
        assertEquals(PrayerShape.TALL, prayerShape(110f, 136f))
        assertEquals(PrayerShape.TALL, prayerShape(249f, 400f))
        assertEquals(PrayerShape.SMALL, prayerShape(110f, 135f))
        assertEquals(PrayerShape.SMALL, prayerShape(109f, 300f))
    }

    @Test fun wideAndHighIsTheLargeOne() {
        assertEquals(PrayerShape.LARGE, prayerShape(250f, 110f))
        assertEquals(PrayerShape.LARGE, prayerShape(400f, 600f))
        assertEquals(PrayerShape.STRIP, prayerShape(250f, 109f))
    }

    @Test fun onlyTheLooksWithACountdownCountMinutes() {
        assertEquals(listOf(PrayerShape.SMALL, PrayerShape.LARGE), PrayerShape.entries.filter { it.countsMinutes })
    }
}
