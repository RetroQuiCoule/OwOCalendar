package com.owocalendar.app.domain.ics

import com.owocalendar.app.domain.model.RawCalendarEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Lightweight, zero-dependency RFC 5545 ICS parser tailored for Skello (and standard iCalendar) feeds.
 * Supports line unfolding, TZID parameters, UTC timestamps, floating local times, and VALUE=DATE all-day events.
 */
object IcsParser {

    private val DATE_TIME_BASIC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val DATE_BASIC = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun parse(icsContent: String, fallbackZone: ZoneId = ZoneId.of("Europe/Paris")): List<RawCalendarEvent> {
        if (icsContent.isBlank()) return emptyList()

        val unfoldedLines = unfoldLines(icsContent)
        var calendarZone = fallbackZone
        var inEvent = false
        var inTimezone = false

        var uid = ""
        var summary = ""
        var description = ""
        var location = ""
        var status = ""
        var sequence = 0L
        var startProp: ParsedDate? = null
        var endProp: ParsedDate? = null

        val events = mutableListOf<RawCalendarEvent>()

        for (line in unfoldedLines) {
            when {
                line == "BEGIN:VTIMEZONE" -> inTimezone = true
                line == "END:VTIMEZONE" -> inTimezone = false
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    uid = ""
                    summary = ""
                    description = ""
                    location = ""
                    status = ""
                    sequence = 0L
                    startProp = null
                    endProp = null
                }
                line == "END:VEVENT" -> {
                    if (inEvent && status.uppercase() != "CANCELLED" && startProp != null) {
                        val start = startProp
                        val end = endProp ?: ParsedDate(
                            epochMillis = if (start.isAllDay) {
                                Instant.ofEpochMilli(start.epochMillis)
                                    .atZone(start.zoneId)
                                    .plusDays(1)
                                    .toInstant()
                                    .toEpochMilli()
                            } else {
                                start.epochMillis + 3_600_000L
                            },
                            zoneId = start.zoneId,
                            isAllDay = start.isAllDay
                        )
                        events += RawCalendarEvent(
                            uid = uid.ifBlank { "${start.epochMillis}_${summary.hashCode()}" },
                            summary = unescapeText(summary).trim(),
                            description = unescapeText(description).trim(),
                            location = unescapeText(location).trim(),
                            startEpochMillis = start.epochMillis,
                            endEpochMillis = maxOf(end.epochMillis, start.epochMillis),
                            zoneId = start.zoneId.id,
                            isAllDay = start.isAllDay,
                            sequence = sequence
                        )
                    }
                    inEvent = false
                }
                else -> {
                    val prop = parsePropertyLine(line) ?: continue
                    if (inTimezone && prop.name == "TZID") {
                        calendarZone = safeZoneId(prop.value, calendarZone)
                    } else if (!inEvent && prop.name == "X-WR-TIMEZONE") {
                        calendarZone = safeZoneId(prop.value, calendarZone)
                    } else if (inEvent) {
                        when (prop.name) {
                            "UID" -> uid = prop.value.trim()
                            "SUMMARY" -> summary = prop.value
                            "DESCRIPTION" -> description = prop.value
                            "LOCATION" -> location = prop.value
                            "STATUS" -> status = prop.value.trim()
                            "SEQUENCE" -> sequence = prop.value.trim().toLongOrNull() ?: 0L
                            "DTSTART" -> startProp = parseDateValue(prop.params, prop.value.trim(), calendarZone)
                            "DTEND" -> endProp = parseDateValue(prop.params, prop.value.trim(), calendarZone)
                        }
                    }
                }
            }
        }

        return events
    }

    /**
     * RFC 5545 Section 3.1: Any CRLF or LF immediately followed by a single linear white-space
     * character (SPACE or HTAB) is unfolded by removing the line break and that single space/tab.
     */
    internal fun unfoldLines(raw: String): List<String> {
        val result = ArrayList<String>()
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        for (line in normalized.split('\n')) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && result.isNotEmpty()) {
                result[result.lastIndex] = result.last() + line.substring(1)
            } else if (line.isNotEmpty()) {
                result.add(line)
            }
        }
        return result
    }

    private data class IcsProperty(
        val name: String,
        val params: Map<String, String>,
        val value: String
    )

    private fun parsePropertyLine(line: String): IcsProperty? {
        var inQuotes = false
        var colonIndex = -1
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (ch == ':' && !inQuotes) {
                colonIndex = i
                break
            }
        }
        if (colonIndex <= 0) return null

        val header = line.substring(0, colonIndex)
        val value = line.substring(colonIndex + 1)
        val parts = header.split(';')
        val name = parts.first().trim().uppercase()
        val params = mutableMapOf<String, String>()
        for (i in 1 until parts.size) {
            val eqIdx = parts[i].indexOf('=')
            if (eqIdx > 0) {
                val pKey = parts[i].substring(0, eqIdx).trim().uppercase()
                val pVal = parts[i].substring(eqIdx + 1).trim().trim('"')
                params[pKey] = pVal
            }
        }
        return IcsProperty(name, params, value)
    }

    private data class ParsedDate(
        val epochMillis: Long,
        val zoneId: ZoneId,
        val isAllDay: Boolean
    )

    private fun parseDateValue(
        params: Map<String, String>,
        value: String,
        defaultZone: ZoneId
    ): ParsedDate? {
        val isDateOnly = params["VALUE"]?.equals("DATE", ignoreCase = true) == true ||
            (value.length == 8 && value.all { it.isDigit() })

        val tzParam = params["TZID"]
        val zone = if (tzParam != null) safeZoneId(tzParam, defaultZone) else defaultZone

        return runCatching {
            when {
                isDateOnly -> {
                    val date = LocalDate.parse(value.take(8), DATE_BASIC)
                    val zdt = date.atStartOfDay(zone)
                    ParsedDate(zdt.toInstant().toEpochMilli(), zone, isAllDay = true)
                }
                value.endsWith("Z", ignoreCase = true) -> {
                    val ldt = LocalDateTime.parse(value.dropLast(1), DATE_TIME_BASIC)
                    val instant = ldt.toInstant(ZoneOffset.UTC)
                    ParsedDate(instant.toEpochMilli(), defaultZone, isAllDay = false)
                }
                else -> {
                    val ldt = LocalDateTime.parse(value, DATE_TIME_BASIC)
                    val zdt = ldt.atZone(zone)
                    ParsedDate(zdt.toInstant().toEpochMilli(), zone, isAllDay = false)
                }
            }
        }.getOrNull()
    }

    private fun safeZoneId(id: String, fallback: ZoneId): ZoneId =
        runCatching { ZoneId.of(id.trim()) }.getOrDefault(fallback)

    private fun unescapeText(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    else -> sb.append(text[i + 1])
                }
                i += 2
            } else {
                sb.append(text[i])
                i++
            }
        }
        return sb.toString()
    }
}
