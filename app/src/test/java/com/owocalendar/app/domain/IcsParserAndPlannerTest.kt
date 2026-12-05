package com.owocalendar.app.domain

import com.owocalendar.app.domain.ics.IcsParser
import com.owocalendar.app.domain.model.AlertType
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.scheduler.AlertPlanner
import com.owocalendar.app.domain.scheduler.WorkdayGrouper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class IcsParserAndPlannerTest {

    private val parisZone = ZoneId.of("Europe/Paris")

    private val sampleSkelloIcs = """
        BEGIN:VCALENDAR
        VERSION:2.0
        PRODID:icalendar-ruby
        BEGIN:VTIMEZONE
        TZID:Europe/Paris
        END:VTIMEZONE
        BEGIN:VEVENT
        UID:sample-shift-001@example.com
        DTSTART;TZID=Europe/Paris:20261128T000000
        DTEND;TZID=Europe/Paris:20261129T000000
        DESCRIPTION:Repos hebdomadaire @ Boulangerie Centre.
        LOCATION:Boulangerie Centre
        SEQUENCE:1794339355
        SUMMARY:Shift: Repos hebdomadaire
        URL;VALUE=URI:https://app.skello.io/v3/shops/100001/plannings?date=2026-11-
         28
        END:VEVENT
        BEGIN:VEVENT
        UID:sample-shift-002@example.com
        DTSTART;TZID=Europe/Paris:20261130T060000
        DTEND;TZID=Europe/Paris:20261130T103000
        DESCRIPTION:OUVERTURE @ Boulangerie Centre.
        LOCATION:Boulangerie Centre
        SEQUENCE:1794574134
        SUMMARY:Shift: OUVERTURE
        END:VEVENT
        BEGIN:VEVENT
        UID:sample-shift-003@example.com
        DTSTART;TZID=Europe/Paris:20261130T110000
        DTEND;TZID=Europe/Paris:20261130T140000
        DESCRIPTION:OUVERTURE @ Boulangerie Centre.
        LOCATION:Boulangerie Centre
        SEQUENCE:1794574134
        SUMMARY:Shift: OUVERTURE
        END:VEVENT
        BEGIN:VEVENT
        UID:sample-shift-004@example.com
        DTSTART;TZID=Europe/Paris:20261201T140000
        DTEND;TZID=Europe/Paris:20261201T150000
        DESCRIPTION:FERMETURE @ Boulangerie Centre.
        LOCATION:Boulangerie Centre
        SEQUENCE:1794574134
        SUMMARY:Shift: FERMETURE
        END:VEVENT
        BEGIN:VEVENT
        UID:sample-shift-005@example.com
        DTSTART;TZID=Europe/Paris:20261201T153000
        DTEND;TZID=Europe/Paris:20261201T210000
        DESCRIPTION:FERMETURE @ Boulangerie Centre.
        LOCATION:Boulangerie Centre
        SEQUENCE:1794574134
        SUMMARY:Shift: FERMETURE
        END:VEVENT
        END:VCALENDAR
    """.trimIndent()

    @Test
    fun parsesSkelloFeedMergesSplitShiftsAndExcludesDayOff() {
        val raw = IcsParser.parse(sampleSkelloIcs)
        assertEquals(5, raw.size)

        val workdays = WorkdayGrouper.buildWorkdays(raw, mergeGapMinutes = 180)
        assertEquals(3, workdays.size)

        // Day 1: Repos hebdomadaire -> marked as day off
        val repos = workdays[0]
        assertTrue(repos.isDayOff)
        assertEquals("Repos hebdomadaire", repos.title)

        // Day 2: OUVERTURE 06:00-10:30 + 11:00-14:00 merged into 06:00-14:00 with 30m break
        val ouverture = workdays[1]
        assertFalse(ouverture.isDayOff)
        assertEquals("OUVERTURE", ouverture.title)
        assertEquals(2, ouverture.segments.size)
        assertEquals(1, ouverture.breaks.size)
        assertEquals(ZonedDateTime.of(2026, 11, 30, 6, 0, 0, 0, parisZone), ouverture.startZoned())
        assertEquals(ZonedDateTime.of(2026, 11, 30, 14, 0, 0, 0, parisZone), ouverture.endZoned())
        assertEquals(450L, ouverture.totalWorkMinutes) // 4h30 + 3h00 = 7h30

        // Day 3: FERMETURE 14:00-21:00 merged
        val fermeture = workdays[2]
        assertFalse(fermeture.isDayOff)
        assertEquals("FERMETURE", fermeture.title)
        assertEquals(ZonedDateTime.of(2026, 12, 1, 14, 0, 0, 0, parisZone), fermeture.startZoned())
    }

    @Test
    fun plansExactAlertsForBakerySchedule() {
        val raw = IcsParser.parse(sampleSkelloIcs)
        val workdays = WorkdayGrouper.buildWorkdays(raw, mergeGapMinutes = 180)
        val now = ZonedDateTime.of(2026, 11, 28, 17, 30, 0, 0, parisZone).toInstant()

        val alerts = AlertPlanner.planAlerts(workdays, AppSettings(), now)
        // 2 working days * 3 alerts = 6 alerts (ZERO alerts for Repos hebdomadaire!)
        assertEquals(6, alerts.size)

        val ouvertureAlerts = alerts.filter { it.shiftTitle == "OUVERTURE" }
        assertEquals(3, ouvertureAlerts.size)

        val bedtime = ouvertureAlerts.first { it.type == AlertType.BEDTIME }
        val wakeUp = ouvertureAlerts.first { it.type == AlertType.WAKEUP_ALARM }
        val departure = ouvertureAlerts.first { it.type == AlertType.DEPARTURE }

        // 06:00 - 10h15 = 19:45 the evening before (2026-11-29)
        assertEquals(ZonedDateTime.of(2026, 11, 29, 19, 45, 0, 0, parisZone), bedtime.triggerZoned())
        // 06:00 - 45 min = 05:15
        assertEquals(ZonedDateTime.of(2026, 11, 30, 5, 15, 0, 0, parisZone), wakeUp.triggerZoned())
        // 06:00 - 22 min = 05:38
        assertEquals(ZonedDateTime.of(2026, 11, 30, 5, 38, 0, 0, parisZone), departure.triggerZoned())
    }

    @Test
    fun respectsMutedWorkdayAndDstSpringForward() {
        val dstIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:dst-shift-1
            DTSTART;TZID=Europe/Paris:20270328T060000
            DTEND;TZID=Europe/Paris:20270328T130000
            SUMMARY:Shift: OUVERTURE
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val raw = IcsParser.parse(dstIcs)
        val workdays = WorkdayGrouper.buildWorkdays(raw)
        val now = ZonedDateTime.of(2027, 3, 27, 12, 0, 0, 0, parisZone).toInstant()
        val alerts = AlertPlanner.planAlerts(workdays, AppSettings(), now)

        // On 2027-03-28, clocks spring forward at 02:00 -> 03:00 (night is 1 hour shorter).
        // 10h15 of real elapsed time before 06:00 CEST is 18:45 CET on 2027-03-27!
        val bedtime = alerts.first { it.type == AlertType.BEDTIME }
        val wakeUp = alerts.first { it.type == AlertType.WAKEUP_ALARM }
        assertEquals(ZonedDateTime.of(2027, 3, 27, 18, 45, 0, 0, parisZone), bedtime.triggerZoned())
        assertEquals(ZonedDateTime.of(2027, 3, 28, 5, 15, 0, 0, parisZone), wakeUp.triggerZoned())

        // Muting the workday removes all its alerts
        val mutedWorkdays = WorkdayGrouper.buildWorkdays(raw, mutedWorkdayIds = setOf(workdays.first().id))
        assertTrue(AlertPlanner.planAlerts(mutedWorkdays, AppSettings(), now).isEmpty())
    }
}
