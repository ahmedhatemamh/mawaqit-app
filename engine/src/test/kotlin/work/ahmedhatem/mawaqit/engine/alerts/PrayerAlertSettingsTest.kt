package work.ahmedhatem.mawaqit.engine.alerts

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class PrayerAlertSettingsTest {
    @Test fun everythingStartsOff() {
        assertTrue(PrayerAlertSettings().toRules().isEmpty())
        assertEquals(false, PrayerAlertSettings().of(AlertPrayer.ASR).enabled)
    }

    @Test fun asrOnMakesBeforeAndAtAlarms() {
        val rules = PrayerAlertSettings().with(AlertPrayer.ASR, PrayerAlert(true, 30)).toRules()
        assertEquals(listOf("prayer-ASR-before", "prayer-ASR-at"), rules.map { it.id })
        assertEquals(listOf(-30, 0), rules.map { it.offsetMinutes })
        assertTrue(rules.all { it.kind == AlertKind.ALARM && it.targets == setOf(AlertTarget.ASR) })
    }

    @Test fun fajrAlsoAsksBeforeSunrise() {
        val rules = PrayerAlertSettings().with(AlertPrayer.FAJR, PrayerAlert(true, 10)).toRules()
        val sunrise = rules.single { it.id == PrayerAlertSettings.SUNRISE_ID }
        assertEquals(setOf(AlertTarget.SUNRISE), sunrise.targets)
        assertEquals(-10, sunrise.offsetMinutes)
        assertEquals(3, rules.size)
    }

    @Test fun allFiveOnGivesValidRules() {
        val all = AlertPrayer.entries.fold(PrayerAlertSettings()) { s, p -> s.with(p, PrayerAlert(true, 60)) }
        val rules = all.toRules()
        assertEquals(11, rules.size)
        assertTrue(AlertRules.problems(rules).isEmpty())
    }

    @Test fun roundTripKeepsEnabledPrayersAndMinutes() {
        val s = PrayerAlertSettings().with(AlertPrayer.DHUHR, PrayerAlert(true, 5)).with(AlertPrayer.ISHA, PrayerAlert(true, 15))
        assertEquals(s, PrayerAlertSettings.fromRules(s.toRules()))
    }

    @Test fun switchedOffPrayerProducesNoRules() {
        val s = PrayerAlertSettings().with(AlertPrayer.ASR, PrayerAlert(false, 30))
        assertTrue(s.toRules().isEmpty())
    }

    @Test fun foreignRulesAndOddMinutesAreIgnoredOnRead() {
        val foreign = AlertRule("mine", AlertKind.ALARM, setOf(AlertTarget.ASR), -7)
        val odd = AlertRule("prayer-ASR-before", AlertKind.ALARM, setOf(AlertTarget.ASR), -7)
        assertEquals(PrayerAlertSettings(), PrayerAlertSettings.fromRules(listOf(foreign, odd)))
    }

    @Test fun disabledBeforeRuleReadsAsOff() {
        val rule = AlertRule("prayer-ASR-before", AlertKind.ALARM, setOf(AlertTarget.ASR), -15, enabled = false)
        assertEquals(false, PrayerAlertSettings.fromRules(listOf(rule)).of(AlertPrayer.ASR).enabled)
    }

    @Test fun mergeKeepsForeignRulesAndReplacesOwn() {
        val foreign = AlertRule("mine", AlertKind.REMINDER, setOf(AlertTarget.ASR), -5)
        val stale = AlertRule("prayer-ASR-before", AlertKind.ALARM, setOf(AlertTarget.ASR), -60)
        val merged = PrayerAlertSettings().with(AlertPrayer.ASR, PrayerAlert(true, 10)).mergeInto(listOf(foreign, stale))
        assertEquals(listOf("mine", "prayer-ASR-before", "prayer-ASR-at"), merged.map { it.id })
        assertEquals(-10, merged[1].offsetMinutes)
    }

    @Test fun switchingOffRemovesOwnRulesOnly() {
        val foreign = AlertRule("mine", AlertKind.REMINDER, setOf(AlertTarget.ASR), -5)
        val own = PrayerAlertSettings().with(AlertPrayer.ASR, PrayerAlert(true, 10)).toRules()
        assertEquals(listOf("mine"), PrayerAlertSettings().mergeInto(listOf(foreign) + own).map { it.id })
    }
}
