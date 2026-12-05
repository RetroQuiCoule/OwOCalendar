package com.owocalendar.app.domain.scheduler

import com.owocalendar.app.domain.model.BreakPeriod
import com.owocalendar.app.domain.model.RawCalendarEvent
import com.owocalendar.app.domain.model.WorkSegment
import com.owocalendar.app.domain.model.Workday
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Converts raw Skello ICS VEVENTs into clean [Workday] entities:
 * 1. Deduplicates events by UID (keeping the newest SEQUENCE).
 * 2. Detects and marks non-working days (e.g., "Repos hebdomadaire", "Congés", 24h midnight-to-midnight events)
 *    so alarms NEVER ring on days off.
 * 3. Merges split-shift blocks separated by a meal/rest break (e.g., 06:00-10:30 + 11:00-14:00)
 *    into a single Workday so wake-up/bedtime/leave alerts trigger once for the start of the workday.
 */
object WorkdayGrouper {

    private val DAY_OFF_KEYWORDS = listOf(
        "repos",
        "conge",
        "absence",
        "maladie",
        "ferie",
        "rtt",
        "indisponible",
        "vacances",
        "arret",
        "sans solde",
        "recuperation",
        "jour off",
        "day off"
    )

    private val TIME_ID_FMT = DateTimeFormatter.ofPattern("HHmm")
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun buildWorkdays(
        rawEvents: List<RawCalendarEvent>,
        mergeGapMinutes: Int = 180,
        mutedWorkdayIds: Set<String> = emptySet()
    ): List<Workday> {
        // 1. Deduplicate by UID (keep highest sequence)
        val deduplicated = rawEvents
            .groupBy { it.uid }
            .values
            .map { group -> group.maxBy { it.sequence } }
            .sortedBy { it.startEpochMillis }

        val dayOffWorkdays = mutableListOf<Workday>()
        val workingEvents = mutableListOf<RawCalendarEvent>()

        for (event in deduplicated) {
            if (isDayOffEvent(event)) {
                val startZoned = event.startZoned()
                val dateIso = startZoned.toLocalDate().toString()
                val id = "off_${dateIso}"
                dayOffWorkdays += Workday(
                    id = id,
                    dateIso = dateIso,
                    title = cleanTitle(event.summary).ifBlank { "Repos" },
                    location = event.location,
                    startEpochMillis = event.startEpochMillis,
                    endEpochMillis = event.endEpochMillis,
                    zoneId = event.zoneId,
                    segments = emptyList(),
                    breaks = emptyList(),
                    isDayOff = true,
                    isAlarmMuted = true
                )
            } else {
                workingEvents += event
            }
        }

        // 2. Group consecutive working segments separated by <= mergeGapMinutes
        val groupedWorkdays = mutableListOf<Workday>()
        val currentGroup = mutableListOf<RawCalendarEvent>()
        val maxGapMillis = mergeGapMinutes.coerceAtLeast(0) * 60_000L

        fun flushGroup() {
            if (currentGroup.isEmpty()) return
            val first = currentGroup.first()
            val last = currentGroup.maxBy { it.endEpochMillis }
            val firstStart = first.startZoned()
            val dateIso = firstStart.toLocalDate().toString()
            val id = "work_${dateIso}_${firstStart.format(TIME_ID_FMT)}"

            val segments = currentGroup.map { ev ->
                WorkSegment(
                    uid = ev.uid,
                    title = cleanTitle(ev.summary),
                    location = ev.location,
                    startEpochMillis = ev.startEpochMillis,
                    endEpochMillis = ev.endEpochMillis,
                    zoneId = ev.zoneId
                )
            }

            val breaks = mutableListOf<BreakPeriod>()
            for (i in 0 until segments.size - 1) {
                val gapStart = segments[i].endEpochMillis
                val gapEnd = segments[i + 1].startEpochMillis
                if (gapEnd > gapStart) {
                    breaks += BreakPeriod(gapStart, gapEnd)
                }
            }

            val distinctTitles = segments.map { it.title }.filter { it.isNotBlank() }.distinct()
            val title = distinctTitles.joinToString(" / ").ifBlank { "Shift" }
            val location = segments.firstNotNullOfOrNull { it.location.takeIf(String::isNotBlank) }.orEmpty()

            groupedWorkdays += Workday(
                id = id,
                dateIso = dateIso,
                title = title,
                location = location,
                startEpochMillis = first.startEpochMillis,
                endEpochMillis = last.endEpochMillis,
                zoneId = first.zoneId,
                segments = segments,
                breaks = breaks,
                isDayOff = false,
                isAlarmMuted = id in mutedWorkdayIds
            )
            currentGroup.clear()
        }

        for (event in workingEvents) {
            if (currentGroup.isEmpty()) {
                currentGroup += event
            } else {
                val prevEnd = currentGroup.maxOf { it.endEpochMillis }
                val gapMillis = event.startEpochMillis - prevEnd
                if (gapMillis <= maxGapMillis) {
                    currentGroup += event
                } else {
                    flushGroup()
                    currentGroup += event
                }
            }
        }
        flushGroup()

        // Combine working days and day-off entries chronologically
        // If a working day exists on the same date as a generic day-off entry, keep both sorted by start
        return (groupedWorkdays + dayOffWorkdays.distinctBy { it.id })
            .sortedBy { it.startEpochMillis }
    }

    internal fun isDayOffEvent(event: RawCalendarEvent): Boolean {
        if (event.isAllDay) return true

        val normalizedSummary = normalizeForSearch(event.summary)
        val normalizedDesc = normalizeForSearch(event.description)
        if (DAY_OFF_KEYWORDS.any { kw ->
                containsWordOrPhrase(normalizedSummary, kw) || containsWordOrPhrase(normalizedDesc, kw)
            }
        ) {
            return true
        }

        // Detect full-day 00:00 -> 00:00 (23h+ duration starting at midnight, e.g. Skello's Repos hebdomadaire)
        val zone = runCatching { ZoneId.of(event.zoneId) }.getOrDefault(ZoneId.of("Europe/Paris"))
        val start = Instant.ofEpochMilli(event.startEpochMillis).atZone(zone)
        val durationHours = Duration.between(
            Instant.ofEpochMilli(event.startEpochMillis),
            Instant.ofEpochMilli(event.endEpochMillis)
        ).toHours()

        return start.toLocalTime() == LocalTime.MIDNIGHT && durationHours >= 23L
    }

    internal fun cleanTitle(rawSummary: String): String {
        val trimmed = rawSummary.trim()
        return if (trimmed.startsWith("Shift:", ignoreCase = true)) {
            trimmed.substringAfter(':').trim()
        } else {
            trimmed
        }
    }

    private fun normalizeForSearch(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").lowercase()
    }

    private fun containsWordOrPhrase(haystack: String, needle: String): Boolean {
        if (needle.contains(' ')) return haystack.contains(needle)
        val regex = Regex("(^|[^a-z0-9])${Regex.escape(needle)}(s?)([^a-z0-9]|$)")
        return regex.containsMatchIn(haystack)
    }
}
