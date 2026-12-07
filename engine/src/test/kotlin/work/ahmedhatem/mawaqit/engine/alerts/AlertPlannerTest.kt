package work.ahmedhatem.mawaqit.engine.alerts

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.CityFinder
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

class AlertPlannerTest {
    private val cairo = CityFinder.DEFAULT
    private fun times(date: LocalDate) = PrayerCalculator.timesFor(date, cairo)
    private fun instant(date: LocalDate, minute: Int) = EgyptClock.toInstant(date.atStartOfDay().plusMinutes(minute.toLong()))

    private fun upcoming(
        rules: List<AlertRule>,
        from: Instant,
        count: Int = 50,
        makruh: Int = 25,
        prayed: Set<Pair<LocalDate, Prayer>> = emptySet(),
        maxDays: Int = 14,
    ) = AlertPlanner.upcoming(rules, from, count, cairo.latitude, cairo.longitude, makruh, prayed, maxDays)

    private fun rule(
        id: String = "r",
        kind: AlertKind = AlertKind.ALARM,
        targets: Set<AlertTarget> = setOf(AlertTarget.ASR),
        offset: Int = -30,
        recurrence: Recurrence = Recurrence.Daily,
        enabled: Boolean = true,
        // 60 is the longest repeat: the question is not asked again within the 30 minutes these tests look at.
        repeat: Int = 60,
    ) = AlertRule(id, kind, targets, offset, recurrence, enabled, repeatEveryMinutes = repeat)

    private val day = LocalDate.of(2026, 11, 25)
    private val morning = instant(day, 60) // 01:00 local

    @Test
    fun thirtyMinutesBeforeAsrIsExactlyThirtyMinutesBeforeAsr() {
        val o = upcoming(listOf(rule()), morning, count = 1).single()
        assertEquals(instant(day, times(day)[Prayer.ASR]), o.targetAt)
        assertEquals(instant(day, times(day)[Prayer.ASR] - 30), o.at)
        assertEquals(AlertRole.BEFORE, o.role)
    }

    @Test
    fun anAlertThatAlreadyFiredIsNotListedAgain() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val first = upcoming(listOf(rule()), asr.minusSeconds(30 * 60 + 1), count = 1).single()
        assertEquals(day, EgyptClock.localDateTime(first.at).toLocalDate())
        val next = upcoming(listOf(rule()), asr.minusSeconds(30 * 60), count = 1).single()
        assertEquals(day.plusDays(1), EgyptClock.localDateTime(next.at).toLocalDate())
    }

    @Test
    fun atTheTimeItselfIsAnAfterAlertWithOffsetZero() {
        val o = upcoming(listOf(rule(offset = 0)), morning, count = 1).single()
        assertEquals(AlertRole.AFTER, o.role)
        assertEquals(o.targetAt, o.at)
        assertEquals(Prayer.ASR, o.prayerToPray)
        assertNull(o.question)
    }

    @Test
    fun everyOccurrenceLandsOnTheRightLocalMinuteAcrossTheSummerTimeChanges() {
        val dayTargets = setOf(AlertTarget.FAJR, AlertTarget.DHUHR, AlertTarget.MAGHRIB)
        val rules = listOf(rule(targets = dayTargets, offset = -45))
        val start = instant(LocalDate.of(2026, 4, 1), 0)
        val list = upcoming(rules, start, count = 3000, maxDays = 400)
        assertTrue(list.size > 1000)
        for (o in list) {
            // before the time by 45 real minutes
            assertEquals(Duration.ofMinutes(45), Duration.between(o.at, o.targetAt))
            // and the target is the calculator's minute on its own local day
            val local = EgyptClock.localDateTime(o.targetAt)
            val prayer = AlertPlanner.prayerOf(o.target)!!
            assertEquals("${o.target} ${local.toLocalDate()}", times(local.toLocalDate())[prayer], local.hour * 60 + local.minute)
        }
    }

    @Test
    fun theHourOfTheClockChangeIsKept() {
        // Summer time ends on Thursday 29 October 2026: Fajr of the 30th is on winter time, one real hour later on the
        // clock than if the offset had not changed. The alert 30 minutes before it is still 30 minutes before.
        val d = LocalDate.of(2026, 10, 30)
        val o = upcoming(listOf(rule(targets = setOf(AlertTarget.FAJR))), instant(LocalDate.of(2026, 10, 29), 600), count = 1).single()
        assertEquals(instant(d, times(d)[Prayer.FAJR]), o.targetAt)
        assertEquals(Duration.ofMinutes(30), Duration.between(o.at, o.targetAt))
    }

    @Test
    fun theMakruhEndFollowsTheChosenMinutes() {
        val r = rule(targets = setOf(AlertTarget.MAKRUH_END), offset = -5, kind = AlertKind.REMINDER)
        for (m in listOf(10, 15, 20, 25)) {
            val o = upcoming(listOf(r), morning, count = 1, makruh = m).single()
            assertEquals(instant(day, times(day)[Prayer.SUNRISE] + m), o.targetAt)
        }
    }

    @Test
    fun recurrenceDailyRangeAndOnce() {
        val range = rule(id = "range", recurrence = Recurrence.Range(day.plusDays(2), day.plusDays(4)))
        val once = rule(id = "once", targets = setOf(AlertTarget.ISHA), recurrence = Recurrence.Once(day.plusDays(1)))
        val days = upcoming(listOf(range, once), morning, count = 20, maxDays = 10)
            .map { it.ruleId to EgyptClock.localDateTime(it.targetAt).toLocalDate() }
        assertEquals(
            listOf("once" to day.plusDays(1), "range" to day.plusDays(2), "range" to day.plusDays(3), "range" to day.plusDays(4)),
            days.sortedBy { it.second },
        )
    }

    @Test
    fun aDisabledOrBrokenRuleNeverFires() {
        assertTrue(upcoming(listOf(rule(enabled = false)), morning).isEmpty())
        assertTrue(upcoming(listOf(rule(offset = -181)), morning).isEmpty())
        assertTrue(upcoming(listOf(rule(targets = emptySet())), morning).isEmpty())
        assertTrue(upcoming(listOf(rule(recurrence = Recurrence.Range(day.plusDays(3), day))), morning).isEmpty())
    }

    @Test
    fun aBrokenRuleDoesNotSwitchOffAValidRuleThatComesBeforeItWithTheSameId() {
        val valid = rule(id = "r", offset = -30)
        val brokenSameId = rule(id = "r", offset = -181)
        val list = upcoming(listOf(valid, brokenSameId), morning, count = 1)
        assertEquals(1, list.size)
        assertEquals(instant(day, times(day)[Prayer.ASR] - 30), list.single().at)
    }

    @Test
    fun anAfterAlertPastTheNextPrayerIsDroppedForThatDay() {
        val asr = times(day)[Prayer.ASR]
        val maghrib = times(day)[Prayer.MAGHRIB]
        val gap = maghrib - asr
        val keep = rule(id = "keep", offset = gap - 1)
        val drop = rule(id = "drop", offset = gap)
        val list = upcoming(listOf(keep, drop), morning, count = 5, maxDays = 1).filter {
            EgyptClock.localDateTime(it.targetAt).toLocalDate() == day
        }
        assertEquals(listOf("keep"), list.map { it.ruleId })
    }

    @Test
    fun anAfterAlertAfterIshaIsKeptEvenPastMidnight() {
        // Isha to the next Fajr is always more than 180 minutes, so the longest alert (180) after Isha is never dropped.
        var date = LocalDate.of(2026, 1, 1)
        repeat(365) {
            val gap = (1440 - times(date)[Prayer.ISHA]) + times(date.plusDays(1))[Prayer.FAJR]
            assertTrue("$date gap $gap", gap > AlertRule.MAX_MINUTES)
            date = date.plusDays(1)
        }
        val r = rule(targets = setOf(AlertTarget.ISHA), offset = 180)
        val o = upcoming(listOf(r), morning, count = 1).single()
        assertEquals(instant(day, times(day)[Prayer.ISHA] + 180), o.at)
        assertEquals(Prayer.ISHA, o.prayerToPray)
    }

    @Test
    fun theQuestionBeforeEachTimeIsAboutThePreviousPrayer() {
        val all = AlertTarget.entries.toSet()
        val list = upcoming(listOf(rule(targets = all, offset = -10)), morning, count = 100, maxDays = 1)
            .filter { EgyptClock.localDateTime(it.targetAt).toLocalDate() == day }
            .associate { it.target to it.question }
        assertEquals(
            mapOf(
                AlertTarget.FAJR to Question.ISHA,
                AlertTarget.SUNRISE to Question.FAJR,
                AlertTarget.MAKRUH_END to null,
                AlertTarget.DHUHR to Question.SUBH_DUHA,
                AlertTarget.ASR to Question.DHUHR,
                AlertTarget.MAGHRIB to Question.ASR,
                AlertTarget.ISHA to Question.MAGHRIB,
            ),
            list,
        )
    }

    @Test
    fun theQuestionBeforeFajrIsAboutYesterdaysIsha() {
        val r = rule(targets = setOf(AlertTarget.FAJR))
        val o = upcoming(listOf(r), morning, count = 1).single()
        assertEquals(day.minusDays(1), o.questionDate)
        assertEquals(Question.ISHA, o.question)
    }

    @Test
    fun answeringIPrayedSkipsTheNextQuestionAboutThatPrayer() {
        val r = rule(id = "maghribQ", targets = setOf(AlertTarget.MAGHRIB), offset = -20)
        assertEquals(day, EgyptClock.localDateTime(upcoming(listOf(r), morning, count = 1).single().targetAt).toLocalDate())
        // "I prayed Asr" today: the question before Maghrib today is skipped, tomorrow's is kept
        val skipped = upcoming(listOf(r), morning, count = 1, prayed = setOf(day to Prayer.ASR)).single()
        assertEquals(day.plusDays(1), EgyptClock.localDateTime(skipped.targetAt).toLocalDate())
    }

    @Test
    fun remindersAskNothingAndAreBeforeOnly() {
        val r = rule(kind = AlertKind.REMINDER, offset = -15)
        val o = upcoming(listOf(r), morning, count = 1).single()
        assertNull(o.question)
        assertNull(o.prayerToPray)
        assertTrue(AlertRules.problems(listOf(rule(kind = AlertKind.REMINDER, offset = 0))).any { it.problem == RuleProblem.REMINDER_MUST_BE_BEFORE })
    }

    @Test
    fun resultIsSortedAndLimited() {
        val rules = listOf(
            rule(id = "a", targets = setOf(AlertTarget.ASR, AlertTarget.FAJR)),
            rule(id = "b", targets = setOf(AlertTarget.ISHA), offset = 0),
        )
        val list = upcoming(rules, morning, count = 7)
        assertEquals(7, list.size)
        assertEquals(list.map { it.at }.sorted(), list.map { it.at })
        assertTrue(list.all { it.at > morning })
    }

    @Test
    fun anAlarmAsksAgainEveryRepeatUntilTheTimeItIsAbout() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val list = upcoming(listOf(rule(offset = -30, repeat = 10)), asr.minusSeconds(31 * 60), count = 10)
            .filter { EgyptClock.localDateTime(it.at).toLocalDate() == day }
        // 30, 20 and 10 minutes before Asr: not at Asr itself (then the question is moot).
        assertEquals(listOf(-30L, -20L, -10L), list.map { Duration.between(asr, it.at).toMinutes() })
        assertTrue(list.all { it.question == Question.DHUHR && it.questionDate == day && it.role == AlertRole.BEFORE })
    }

    @Test
    fun theRepeatsOfAnAnsweredQuestionAreAllGone() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val list = upcoming(listOf(rule(offset = -30, repeat = 10)), asr.minusSeconds(31 * 60), prayed = setOf(day to Prayer.DHUHR))
        assertTrue(list.none { EgyptClock.localDateTime(it.at).toLocalDate() == day })
    }

    @Test
    fun afterTheFirstOneFiredTheNextIsItsFirstRepeat() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val next = upcoming(listOf(rule(offset = -30, repeat = 10)), asr.minusSeconds(30 * 60), count = 1).single()
        assertEquals(-20L, Duration.between(asr, next.at).toMinutes())
    }

    @Test
    fun remindersAndAfterAlertsNeverRepeat() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val reminder = upcoming(listOf(rule(kind = AlertKind.REMINDER, offset = -30, repeat = 10)), asr.minusSeconds(31 * 60), count = 3)
        assertEquals(1, reminder.count { EgyptClock.localDateTime(it.at).toLocalDate() == day })
        val after = upcoming(listOf(rule(offset = 5, repeat = 1)), asr.minusSeconds(60), count = 3)
        assertEquals(1, after.count { EgyptClock.localDateTime(it.at).toLocalDate() == day })
    }

    @Test
    fun aQuestionAskedEveryMinuteHasOneHundredEightyRepeatsAndTheWindowStillHoldsThem() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val list = upcoming(listOf(rule(offset = -180, repeat = 1)), asr.minusSeconds(181 * 60), count = 5_000)
            .filter { EgyptClock.localDateTime(it.at).toLocalDate() == day }
        assertEquals(180, list.size)
        assertEquals(-180L, Duration.between(asr, list.first().at).toMinutes())
        assertEquals(-1L, Duration.between(asr, list.last().at).toMinutes())
    }

    @Test
    fun theFirstAlertIsFoundWithoutBuildingEveryRepeatOfEveryDay() {
        // The next alert is the first repeat of today's question; the planner may stop before the later days.
        val asr = instant(day, times(day)[Prayer.ASR])
        val rules = listOf(rule("a", offset = -180, repeat = 1), rule("b", offset = -180, repeat = 1, targets = setOf(AlertTarget.MAGHRIB, AlertTarget.ISHA)))
        val next = upcoming(rules, asr.minusSeconds(100 * 60), count = 1, maxDays = 400).single()
        assertEquals(-99L, Duration.between(asr, next.at).toMinutes())
    }

    @Test
    fun aFarAwayOneDayRuleIsStillFoundWithTheRepeatsOn() {
        val far = day.plusDays(100)
        val once = rule("far", offset = -30, repeat = 10, recurrence = Recurrence.Once(far))
        val next = upcoming(listOf(once), morning, count = 1, maxDays = 400).single()
        assertEquals(far, EgyptClock.localDateTime(next.at).toLocalDate())
    }

    // ---- When an answer is no longer needed (DEC-066, DEC-067) ----

    private fun end(date: LocalDate, prayer: Prayer) = AlertPlanner.answerEnd(date, prayer, cairo.latitude, cairo.longitude)

    @Test
    fun eachAnswerEndsWhenTheNextPeriodOfTheDayBegins() {
        val t = times(day)
        assertEquals(instant(day, t[Prayer.SUNRISE]), end(day, Prayer.FAJR))
        // "الصبح والضحى" is keyed by SUNRISE and ends at Dhuhr.
        assertEquals(instant(day, t[Prayer.DHUHR]), end(day, Prayer.SUNRISE))
        assertEquals(instant(day, t[Prayer.ASR]), end(day, Prayer.DHUHR))
        assertEquals(instant(day, t[Prayer.MAGHRIB]), end(day, Prayer.ASR))
        assertEquals(instant(day, t[Prayer.ISHA]), end(day, Prayer.MAGHRIB))
    }

    @Test
    fun theIshaAnswerEndsAtTheNextDaysFajr() {
        val next = day.plusDays(1)
        assertEquals(instant(next, times(next)[Prayer.FAJR]), end(day, Prayer.ISHA))
    }

    @Test
    fun anAnswerIsEndedFromTheStartOfTheMinuteItsPeriodEndsIn() {
        val asrEnd = end(day, Prayer.DHUHR)
        val answers = setOf(day to Prayer.DHUHR)
        assertEquals(emptySet<Pair<LocalDate, Prayer>>(), AlertPlanner.endedAnswers(answers, asrEnd.minusSeconds(1), cairo.latitude, cairo.longitude))
        assertEquals(answers, AlertPlanner.endedAnswers(answers, asrEnd, cairo.latitude, cairo.longitude))
        assertEquals(answers, AlertPlanner.endedAnswers(answers, asrEnd.plusSeconds(3600), cairo.latitude, cairo.longitude))
    }

    @Test
    fun onlyTheAnswersWhosePeriodEndedAreEnded() {
        val t = times(day)
        val now = instant(day, t[Prayer.ASR] + 1) // just after Asr began
        val answers = setOf(day to Prayer.FAJR, day to Prayer.SUNRISE, day to Prayer.DHUHR, day to Prayer.ASR, day.minusDays(1) to Prayer.ISHA)
        assertEquals(
            setOf(day to Prayer.FAJR, day to Prayer.SUNRISE, day to Prayer.DHUHR, day.minusDays(1) to Prayer.ISHA),
            AlertPlanner.endedAnswers(answers, now, cairo.latitude, cairo.longitude),
        )
    }

    @Test
    fun noAnswersMeansNothingEnded() {
        assertEquals(emptySet<Pair<LocalDate, Prayer>>(), AlertPlanner.endedAnswers(emptySet(), instant(day, 600), cairo.latitude, cairo.longitude))
    }

    @Test
    fun anAnswerForAFutureDayIsKept() {
        // A phone clock set back must not delete answers that belong to a later day.
        val answers = setOf(day.plusDays(3) to Prayer.ASR)
        assertEquals(emptySet<Pair<LocalDate, Prayer>>(), AlertPlanner.endedAnswers(answers, instant(day, 600), cairo.latitude, cairo.longitude))
    }

    @Test
    fun theQuestionBeforeDhuhrIsSubhDuhaAndHasItsOwnKey() {
        assertEquals(Prayer.SUNRISE, AlertPlanner.questionPrayer(Question.SUBH_DUHA))
        assertEquals(Prayer.FAJR, AlertPlanner.questionPrayer(Question.FAJR))
    }

    @Test
    fun aFajrAnswerNoLongerSilencesTheQuestionBeforeDhuhr() {
        val dhuhrRule = rule(targets = setOf(AlertTarget.DHUHR), offset = -10)
        val from = instant(day, times(day)[Prayer.SUNRISE])
        val withFajrAnswer = upcoming(listOf(dhuhrRule), from, count = 1, prayed = setOf(day to Prayer.FAJR)).first()
        assertEquals(Question.SUBH_DUHA, withFajrAnswer.question)
        val answered = upcoming(listOf(dhuhrRule), from, count = 1, prayed = setOf(day to Prayer.SUNRISE)).first()
        assertTrue("the answer of Subh/Duha skips that day's question", answered.questionDate != day || answered.question != Question.SUBH_DUHA)
    }

    @Test
    fun aQuestionWhosePeriodEndedByExpiredBeforeIsLeftOutAndOthersStay() {
        val asr = instant(day, times(day)[Prayer.ASR])
        val question = rule("q", offset = -2)
        val reminder = rule("r", kind = AlertKind.REMINDER, offset = -2)
        val from = asr.minusSeconds(10 * 60)
        fun ids(expired: Instant?) = AlertPlanner.upcoming(listOf(question, reminder), from, 50, cairo.latitude, cairo.longitude, 25, emptySet(), 1, expired)
            .filter { it.targetAt == asr }.map { it.ruleId }
        // Not expired yet (the end of the period is Asr itself, so one moment before it the question is still asked).
        assertEquals(listOf("q", "r"), ids(asr.minusSeconds(1)).sorted())
        assertEquals(listOf("q", "r"), ids(null).sorted())
        // Expired: only the question goes, the reminder has none.
        assertEquals(listOf("r"), ids(asr))
        assertEquals(listOf("r"), ids(asr.plusSeconds(3600)))
    }
}
