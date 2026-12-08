package work.ahmedhatem.mawaqit.alerts

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.CityFinder
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator
import work.ahmedhatem.mawaqit.engine.alerts.AlertKind
import work.ahmedhatem.mawaqit.engine.alerts.AlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.AlertRole
import work.ahmedhatem.mawaqit.engine.alerts.AlertRule
import work.ahmedhatem.mawaqit.engine.alerts.AlertTarget
import work.ahmedhatem.mawaqit.settings.Place
import work.ahmedhatem.mawaqit.settings.Settings

class AlertSchedulerTest {
    private class FakeBackend(var exact: Boolean = true) : AlarmBackend {
        val scheduled = mutableListOf<Pair<FiredAlert, Instant>>()
        var cancels = 0
        override fun schedule(alert: FiredAlert, at: Instant): Boolean {
            scheduled += alert to at
            return exact
        }
        override fun cancel() { cancels++ }
    }

    private val day = LocalDate.of(2026, 11, 25)
    private val settings = Settings()
    private val now = EgyptClock.toInstant(day.atStartOfDay().plusMinutes(60)) // 01:00

    private fun asr(day: LocalDate, place: Place = settings.place): Instant {
        val minute = PrayerCalculator.timesFor(day, place.latitude, place.longitude)[Prayer.ASR]
        return EgyptClock.toInstant(day.atStartOfDay().plusMinutes(minute.toLong()))
    }

    // 60 minutes is the longest repeat: the question is not asked again inside the 30 to 90 minutes these tests look at.
    private fun rule(id: String = "r", offset: Int = -30, enabled: Boolean = true, kind: AlertKind = AlertKind.ALARM, repeat: Int = 60) =
        AlertRule(id, kind, setOf(AlertTarget.ASR), offset, enabled = enabled, repeatEveryMinutes = repeat)

    private fun plan(backend: AlarmBackend, rules: List<AlertRule>, s: Settings = settings, prayed: Set<Pair<LocalDate, Prayer>> = emptySet(), at: Instant = now) =
        AlertScheduler(backend).reschedule(rules, s, prayed, at)

    @Test
    fun theNextAlertIsTheOnlyAlarmSetAndItIsExactlyOnTime() {
        val backend = FakeBackend()
        val result = plan(backend, listOf(rule()))
        val (alert, at) = backend.scheduled.single()
        assertEquals(asr(day).minusSeconds(30 * 60), at)
        assertEquals(-30, alert.offsetMinutes)
        assertEquals(AlertRole.BEFORE, alert.role)
        assertTrue(result is Plan.Scheduled && result.exact)
        assertEquals(0, backend.cancels)
    }

    @Test
    fun whenThePhoneAllowsOnlyAnApproximateAlarmThePlanSaysSo() {
        val result = plan(FakeBackend(exact = false), listOf(rule()))
        assertTrue(result is Plan.Scheduled && !result.exact)
    }

    @Test
    fun noRulesDisabledOrBrokenRulesCancelThePendingAlarm() {
        for (rules in listOf(emptyList(), listOf(rule(enabled = false)), listOf(rule(offset = -181)))) {
            val backend = FakeBackend()
            assertEquals(Plan.None, plan(backend, rules))
            assertEquals(1, backend.cancels)
            assertTrue(backend.scheduled.isEmpty())
        }
    }

    @Test
    fun afterTheAlertFiredThePlanMovesToTheNextDay() {
        val backend = FakeBackend()
        plan(backend, listOf(rule()), at = asr(day).minusSeconds(30 * 60))
        assertEquals(asr(day.plusDays(1)).minusSeconds(30 * 60), backend.scheduled.single().second)
    }

    @Test
    fun anAnswerIPrayedSkipsThatQuestion() {
        val rules = listOf(rule(kind = AlertKind.ALARM, offset = -30).copy(targets = setOf(AlertTarget.MAGHRIB)))
        val backend = FakeBackend()
        plan(backend, rules, prayed = setOf(day to Prayer.ASR))
        val tomorrow = PrayerCalculator.timesFor(day.plusDays(1), settings.place.latitude, settings.place.longitude)[Prayer.MAGHRIB]
        assertEquals(
            EgyptClock.toInstant(day.plusDays(1).atStartOfDay().plusMinutes(tomorrow.toLong())).minusSeconds(30 * 60),
            backend.scheduled.single().second,
        )
    }

    @Test
    fun aDifferentCityPlansADifferentMinute() {
        val aswan = Place.ofCity(CityFinder.nearest(24.09, 32.9).name)!!
        assertNotEquals(settings.place.label, aswan.label)
        val here = FakeBackend().also { plan(it, listOf(rule())) }
        val there = FakeBackend().also { plan(it, listOf(rule()), s = Settings(aswan)) }
        assertEquals(asr(day, aswan).minusSeconds(30 * 60), there.scheduled.single().second)
        assertNotEquals(here.scheduled.single().second, there.scheduled.single().second)
    }

    @Test
    fun theEarliestOfSeveralRulesWins() {
        val backend = FakeBackend()
        plan(backend, listOf(rule("late", -10), rule("early", -90)))
        assertEquals("early", backend.scheduled.single().first.ruleId)
    }

    @Test
    fun alertsAtTheSameMomentAreAllShownNotOnlyTheFirst() {
        // A reminder and an alarm 30 minutes before Asr fall on the same minute: one alarm clock entry, two notifications.
        val rules = listOf(rule("alarm"), rule("reminder", kind = AlertKind.REMINDER))
        val backend = FakeBackend()
        plan(backend, rules)
        val first = backend.scheduled.single().first
        val others = AlertScheduler(backend).companionsOf(first, rules, settings, emptySet())
        assertEquals(1, others.size)
        assertNotEquals(first.ruleId, others.single().ruleId)
        assertEquals(first.atMillis, others.single().atMillis)
    }

    @Test
    fun aloneAlertHasNoCompanionsAndAnAnsweredQuestionIsNotAskedAgain() {
        val backend = FakeBackend()
        val rules = listOf(rule("a"), rule("b", offset = -45))
        plan(backend, rules)
        val first = backend.scheduled.single().first
        assertEquals("b", first.ruleId)
        assertTrue(AlertScheduler(backend).companionsOf(first, rules, settings, emptySet()).isEmpty())

        // An alarm (asks about Dhuhr) and a reminder at the same minute: once Dhuhr is answered only the reminder remains.
        val both = listOf(rule("alarm"), rule("reminder", kind = AlertKind.REMINDER))
        val prayed = setOf(day to Prayer.DHUHR)
        val b2 = FakeBackend()
        plan(b2, both, prayed = prayed)
        val only = b2.scheduled.single().first
        assertEquals("reminder", only.ruleId)
        assertEquals(asr(day).minusSeconds(30 * 60), b2.scheduled.single().second)
        assertTrue(AlertScheduler(b2).companionsOf(only, both, settings, prayed).isEmpty())
    }

    @Test
    fun aOneDayRuleMoreThanTwoWeeksAheadIsStillScheduled() {
        val far = day.plusDays(100)
        val rule = AlertRule("far", AlertKind.REMINDER, setOf(AlertTarget.ASR), -30, recurrence = work.ahmedhatem.mawaqit.engine.alerts.Recurrence.Once(far))
        val backend = FakeBackend()
        val result = plan(backend, listOf(rule))
        assertTrue(result is Plan.Scheduled)
        assertEquals(asr(far).minusSeconds(30 * 60), backend.scheduled.single().second)
        assertEquals(0, backend.cancels)
    }

    @Test
    fun theLimitsOfTheOffsetAreEnforcedWhenPlanning() {
        for (offset in listOf(-180, 0, 180)) {
            val backend = FakeBackend()
            assertTrue("offset $offset is allowed", plan(backend, listOf(rule(offset = offset))) is Plan.Scheduled)
        }
        for (offset in listOf(-181, 181)) {
            val backend = FakeBackend()
            assertEquals("offset $offset is refused", Plan.None, plan(backend, listOf(rule(offset = offset))))
            assertTrue(backend.scheduled.isEmpty())
        }
    }

    @Test
    fun aOneDayRuleInThePastCancelsThePendingAlarm() {
        val past = AlertRule("old", AlertKind.REMINDER, setOf(AlertTarget.ASR), -30, recurrence = work.ahmedhatem.mawaqit.engine.alerts.Recurrence.Once(day.minusDays(3)))
        val backend = FakeBackend()
        assertEquals(Plan.None, plan(backend, listOf(past)))
        assertEquals(1, backend.cancels)
        assertTrue(backend.scheduled.isEmpty())
    }

    private fun at(day: LocalDate, prayer: Prayer): Instant {
        val minute = PrayerCalculator.timesFor(day, settings.place.latitude, settings.place.longitude)[prayer]
        return EgyptClock.toInstant(day.atStartOfDay().plusMinutes(minute.toLong()))
    }

    @Test
    fun alertsThatFellDueWhileTheAlarmWasLateAreShownToo() {
        val rules = listOf(rule("first", offset = -30, kind = AlertKind.REMINDER), rule("second", offset = -29, kind = AlertKind.REMINDER))
        val backend = FakeBackend()
        plan(backend, rules)
        val first = backend.scheduled.single().first
        assertEquals("first", first.ruleId)
        val scheduler = AlertScheduler(backend)
        // On time: only the alert itself.
        assertTrue(scheduler.companionsOf(first, rules, settings, emptySet()).isEmpty())
        // Delivered five minutes late: the alert due one minute after it is not lost.
        val late = Instant.ofEpochMilli(first.atMillis).plusSeconds(5 * 60)
        assertEquals(listOf("second"), scheduler.companionsOf(first, rules, settings, emptySet(), late).map { it.ruleId })
        // Not yet due at delivery time: not shown (it is planned as the next alarm instead).
        val early = Instant.ofEpochMilli(first.atMillis).plusSeconds(30)
        assertTrue(scheduler.companionsOf(first, rules, settings, emptySet(), early).isEmpty())
    }

    @Test
    fun aShownAlertDisappearsAtTheNextPrayerTime() {
        val shownAt = at(day, Prayer.ASR).minusSeconds(60 * 60)
        assertEquals(at(day, Prayer.ASR), AlertScheduler.expiryAfter(shownAt, settings))
        // After Isha the next prayer is tomorrow's Fajr.
        val night = at(day, Prayer.ISHA).plusSeconds(60 * 60)
        assertEquals(at(day.plusDays(1), Prayer.FAJR), AlertScheduler.expiryAfter(night, settings))
    }

    @Test
    fun aShownAlertNeverDisappearsBeforeTheMinimumEvenWhenThePrayerIsNear() {
        val shownAt = at(day, Prayer.ASR).minusSeconds(60)
        assertEquals(shownAt.plusSeconds(AlertScheduler.MIN_VISIBLE_MINUTES * 60), AlertScheduler.expiryAfter(shownAt, settings))
        assertEquals(15L, AlertScheduler.MIN_VISIBLE_MINUTES)
    }

    @Test
    fun aQuestionAlreadyAnsweredIsNotShownEvenIfTheAlarmWasSetBefore() {
        val backend = FakeBackend()
        plan(backend, listOf(rule("alarm")))
        val asrBefore = backend.scheduled.single().first // asks about Dhuhr on `day`
        val scheduler = AlertScheduler(backend)
        assertTrue(!scheduler.isAnswered(asrBefore, emptySet()))
        assertTrue(scheduler.isAnswered(asrBefore, setOf(day to Prayer.DHUHR)))
        assertTrue(!scheduler.isAnswered(asrBefore, setOf(day.minusDays(1) to Prayer.DHUHR, day to Prayer.ASR)))
        // Before Fajr the question is about yesterday's Isha.
        val fajr = AlertRule("fajr", AlertKind.ALARM, setOf(AlertTarget.FAJR), -30)
        val b2 = FakeBackend()
        plan(b2, listOf(fajr))
        val fajrAlert = b2.scheduled.single().first
        assertTrue(scheduler.isAnswered(fajrAlert, setOf(day.minusDays(1) to Prayer.ISHA)))
        assertTrue(!scheduler.isAnswered(fajrAlert, setOf(day to Prayer.ISHA)))
        // A reminder or an "after" alert asks nothing.
        val reminder = FiredAlert("r", AlertKind.REMINDER, AlertTarget.ASR, AlertRole.BEFORE, -30, null, asr(day).toEpochMilli())
        assertTrue(!scheduler.isAnswered(reminder, setOf(day to Prayer.DHUHR)))
    }

    @Test
    fun anAlertThatFellDueWhilePhoneWasOffIsOverdueUntilTheNextPrayerTime() {
        val rules = listOf(rule("r", offset = -30, kind = AlertKind.REMINDER))
        val due = asr(day).minusSeconds(30 * 60)
        val scheduler = AlertScheduler(FakeBackend())
        val handled = due.minusSeconds(30 * 60)
        // Phone came back 20 minutes late: shown.
        assertEquals(listOf("r"), scheduler.overdue(rules, settings, emptySet(), handled, due.plusSeconds(20 * 60)).map { it.ruleId })
        // On the exact moment of the prayer the alert has expired (its own next prayer time): not shown.
        assertTrue(scheduler.overdue(rules, settings, emptySet(), handled, asr(day).plusSeconds(60)).isEmpty())
        // Not yet due: nothing is overdue.
        assertTrue(scheduler.overdue(rules, settings, emptySet(), handled, due.minusSeconds(60)).isEmpty())
    }

    @Test
    fun anAlertAlreadyHandledOrAnsweredIsNeverOverdue() {
        val rules = listOf(rule("alarm", offset = -30, kind = AlertKind.ALARM))
        val due = asr(day).minusSeconds(30 * 60)
        val scheduler = AlertScheduler(FakeBackend())
        val now = due.plusSeconds(10 * 60)
        // Handled after it fell due (shown, or left out on purpose): not shown again.
        assertTrue(scheduler.overdue(rules, settings, emptySet(), due, now).isEmpty())
        assertTrue(scheduler.overdue(rules, settings, emptySet(), now, now).isEmpty())
        // A clock set back leaves handled in the future: nothing is overdue and nothing breaks.
        assertTrue(scheduler.overdue(rules, settings, emptySet(), now.plusSeconds(3600), now).isEmpty())
        // The question was already answered: not shown.
        assertTrue(scheduler.overdue(rules, settings, setOf(day to Prayer.DHUHR), due.minusSeconds(600), now).isEmpty())
        assertEquals(1, scheduler.overdue(rules, settings, emptySet(), due.minusSeconds(600), now).size)
    }

    @Test
    fun anOverdueAlertOlderThanTwoHoursIsLeftOut() {
        // After Isha the next prayer is far away, so only the two-hour limit decides.
        val isha = at(day, Prayer.ISHA)
        val rules = listOf(AlertRule("late", AlertKind.ALARM, setOf(AlertTarget.ISHA), 10))
        val due = isha.plusSeconds(10 * 60)
        val scheduler = AlertScheduler(FakeBackend())
        val handled = isha
        assertEquals(1, scheduler.overdue(rules, settings, emptySet(), handled, due.plusSeconds(119 * 60)).size)
        assertTrue(scheduler.overdue(rules, settings, emptySet(), handled, due.plusSeconds(121 * 60)).isEmpty())
    }

    @Test
    fun severalOverdueAlertsComeEarliestFirstAndAreEachLimitedByTheirOwnExpiry() {
        val rules = listOf(rule("first", offset = -60, kind = AlertKind.REMINDER), rule("second", offset = -30, kind = AlertKind.REMINDER))
        val scheduler = AlertScheduler(FakeBackend())
        val now = asr(day).minusSeconds(10 * 60)
        val list = scheduler.overdue(rules, settings, emptySet(), asr(day).minusSeconds(3 * 3600), now)
        assertEquals(listOf("first", "second"), list.map { it.ruleId })
    }

    @Test
    fun anAlertExactlyAtTheAgeLimitStillCountsAndOneMomentOlderDoesNot() {
        val isha = at(day, Prayer.ISHA)
        val rules = listOf(AlertRule("late", AlertKind.ALARM, setOf(AlertTarget.ISHA), 10))
        val due = isha.plusSeconds(10 * 60)
        val scheduler = AlertScheduler(FakeBackend())
        assertEquals(1, scheduler.overdue(rules, settings, emptySet(), isha, due.plusSeconds(2 * 3600)).size)
        assertTrue(scheduler.overdue(rules, settings, emptySet(), isha, due.plusSeconds(2 * 3600 + 1)).isEmpty())
        assertTrue(AlertScheduler.stillOverdue(due, settings, due.plusSeconds(2 * 3600)))
        assertTrue(!AlertScheduler.stillOverdue(due, settings, due.plusSeconds(2 * 3600 + 1)))
        // Checked again later (at showing time) it can have expired in the meantime.
        assertTrue(!AlertScheduler.stillOverdue(asr(day).minusSeconds(30 * 60), settings, asr(day).plusSeconds(60)))
    }

    @Test
    fun aLateAlertGoesAwayAtItsOwnNextPrayerButStaysAtLeastTheMinimumFromShowing() {
        val prayer = asr(day)
        val due = prayer.minusSeconds(5 * 60)
        // Shown one minute before the prayer: its own next prayer is in a minute, so the minimum applies.
        val early = prayer.minusSeconds(60)
        assertEquals(early.plusSeconds(AlertScheduler.MIN_VISIBLE_MINUTES * 60), AlertScheduler.overdueExpiry(due, early, settings))
        // Shown a little after the prayer (still within the minimum after the alert's time): it does not wait for the prayer after that.
        val after = prayer.plusSeconds(60)
        assertEquals(after.plusSeconds(AlertScheduler.MIN_VISIBLE_MINUTES * 60), AlertScheduler.overdueExpiry(due, after, settings))
        assertTrue(AlertScheduler.overdueExpiry(due, after, settings) < at(day, Prayer.MAGHRIB))
        // Shown right away: it keeps the normal rule, the next prayer after its own time.
        assertEquals(AlertScheduler.expiryAfter(due, settings), AlertScheduler.overdueExpiry(due, due, settings))
    }

    @Test
    fun theNextAlarmAfterAFiredQuestionIsItsRepeat() {
        val backend = FakeBackend()
        plan(backend, listOf(rule(repeat = 10)), at = asr(day).minusSeconds(30 * 60))
        assertEquals(asr(day).minusSeconds(20 * 60), backend.scheduled.single().second)
    }

    @Test
    fun aLatePhoneShowsEachQuestionOnceNotOnePerRepeat() {
        val rules = listOf(rule(repeat = 10))
        val scheduler = AlertScheduler(FakeBackend())
        val handled = asr(day).minusSeconds(40 * 60)
        val now = asr(day).minusSeconds(5 * 60)
        val late = scheduler.overdue(rules, settings, emptySet(), handled, now)
        // Due at -30, -20 and -10 minutes: only the latest of them is shown.
        assertEquals(1, late.size)
        assertEquals(-10, late.single().offsetMinutes)
    }

    @Test
    fun theRepeatsOfOneQuestionShareAKeyAndAnotherQuestionDoesNot() {
        val first = FiredAlert.of(AlertPlanner.upcoming(listOf(rule(repeat = 10)), now, 3, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).first())
        val list = AlertPlanner.upcoming(listOf(rule(repeat = 10)), now, 4, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).map { FiredAlert.of(it) }
        assertEquals(1, list.take(3).map { AlertScheduler.groupKey(it) }.toSet().size)
        assertNotEquals(AlertScheduler.groupKey(first), AlertScheduler.groupKey(list.last()))
    }

    @Test
    fun theAnswerOfAQuestionIsTheDayAndThePrayerItIsAbout() {
        val alarm = FiredAlert.of(AlertPlanner.upcoming(listOf(rule()), now, 1, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).single())
        assertEquals(day to Prayer.DHUHR, AlertScheduler.questionKey(alarm))
        val reminder = FiredAlert.of(AlertPlanner.upcoming(listOf(rule(kind = AlertKind.REMINDER)), now, 1, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).single())
        assertEquals(null, AlertScheduler.questionKey(reminder))
    }

    @Test
    fun aQuestionWhosePeriodEndedBeforeTheLateDeliveryIsNotShownAsCompanionOrOverdue() {
        // Two alarms about the Dhuhr question (30 and 2 minutes before Asr, whose time ends the Dhuhr period), plus an Asr reminder.
        val rules = listOf(
            rule("reminder", offset = -5, kind = AlertKind.REMINDER),
            rule("question", offset = -2, kind = AlertKind.ALARM),
        )
        val scheduler = AlertScheduler(FakeBackend())
        val reminder = FiredAlert.of(AlertPlanner.upcoming(rules.take(1), asr(day).minusSeconds(10 * 60), 1, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).single())
        // Delivered one minute after Asr: the Dhuhr question's period ended, so it is not brought back (its answer, if any, is gone by now).
        val late = asr(day).plusSeconds(60)
        assertTrue(scheduler.companionsOf(reminder, rules, settings, emptySet(), late).none { it.question != null })
        // On time (two minutes before Asr), the question is still asked.
        val onTime = asr(day).minusSeconds(2 * 60)
        assertEquals(listOf("question"), scheduler.companionsOf(reminder, rules, settings, emptySet(), onTime).map { it.ruleId })
        // Catch-up after the phone was off: same rule.
        val handled = asr(day).minusSeconds(20 * 60)
        assertTrue(scheduler.overdue(rules, settings, emptySet(), handled, late).none { it.question != null })
        assertEquals(listOf("question"), scheduler.overdue(rules, settings, emptySet(), handled, onTime.plusSeconds(30)).filter { it.question != null }.map { it.ruleId })
    }

    @Test
    fun aFiredQuestionIsExpiredOnlyFromTheEndOfItsPeriod() {
        val scheduler = AlertScheduler(FakeBackend())
        val question = FiredAlert.of(
            AlertPlanner.upcoming(listOf(rule("q", offset = -2)), asr(day).minusSeconds(10 * 60), 1, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).single(),
        )
        val reminder = question.copy(kind = AlertKind.REMINDER, question = null)
        assertFalse(scheduler.isExpiredQuestion(question, asr(day).minusSeconds(1)))
        assertTrue(scheduler.isExpiredQuestion(question, asr(day)))
        assertFalse("a reminder asks nothing, so it never expires this way", scheduler.isExpiredQuestion(reminder, asr(day).plusSeconds(3600)))
    }
}
