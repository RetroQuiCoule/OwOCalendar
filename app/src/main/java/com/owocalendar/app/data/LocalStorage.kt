package com.owocalendar.app.data

import android.content.Context
import com.owocalendar.app.domain.model.AppSettings
import com.owocalendar.app.domain.model.RawCalendarEvent
import com.owocalendar.app.domain.model.ScheduledAlert
import com.owocalendar.app.domain.model.SyncMetadata
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic, fast, reflection-free local persistence backed by kotlinx.serialization + SharedPreferences.
 * Survives process death & reboots so AlarmManager can always be restored offline.
 */
class LocalStorage(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val eventsFile = File(appContext.filesDir, "cached_events.json")
    private val alertsFile = File(appContext.filesDir, "scheduled_alerts.json")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun getSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    @Synchronized
    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }

    @Synchronized
    fun getSyncMetadata(): SyncMetadata {
        val raw = prefs.getString(KEY_SYNC_META, null) ?: return SyncMetadata()
        return runCatching { json.decodeFromString<SyncMetadata>(raw) }.getOrDefault(SyncMetadata())
    }

    @Synchronized
    fun saveSyncMetadata(meta: SyncMetadata) {
        prefs.edit().putString(KEY_SYNC_META, json.encodeToString(meta)).apply()
    }

    @Synchronized
    fun getMutedWorkdayIds(): Set<String> {
        return prefs.getStringSet(KEY_MUTED_IDS, emptySet())?.toSet() ?: emptySet()
    }

    @Synchronized
    fun setWorkdayMuted(workdayId: String, muted: Boolean): Set<String> {
        val updated = getMutedWorkdayIds().toMutableSet()
        if (muted) updated.add(workdayId) else updated.remove(workdayId)
        prefs.edit().putStringSet(KEY_MUTED_IDS, updated).apply()
        return updated
    }

    @Synchronized
    fun getCachedEvents(): List<RawCalendarEvent> {
        if (!eventsFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<RawCalendarEvent>>(eventsFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveCachedEvents(events: List<RawCalendarEvent>) {
        atomicWrite(eventsFile, json.encodeToString(events))
    }

    @Synchronized
    fun getScheduledAlerts(): List<ScheduledAlert> {
        if (!alertsFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ScheduledAlert>>(alertsFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveScheduledAlerts(alerts: List<ScheduledAlert>) {
        atomicWrite(alertsFile, json.encodeToString(alerts))
    }

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val PREFS_NAME = "owocalendar_prefs"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_SYNC_META = "sync_meta_json"
        private const val KEY_MUTED_IDS = "muted_workday_ids"
    }
}
