package de.nachhilfemanager.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class GlassLevel { FULL, REDUCED }

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val glassLevel: GlassLevel = GlassLevel.FULL,
    val lastCourseId: Long = -1L,
    val stylusOnlyDrawing: Boolean = true,
    val defaultDurationMinutes: Int = 60,
    val hapticsEnabled: Boolean = true,
    val penColor: Int = 0xFF1F2A44.toInt(),
    val penWidth: Float = 1.6f,
    val highlighterColor: Int = 0x66FFE14D,
    val highlighterWidth: Float = 12f,
    val seededDefaults: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val glass = stringPreferencesKey("glass_level")
        val lastCourse = longPreferencesKey("last_course_id")
        val stylusOnly = booleanPreferencesKey("stylus_only")
        val duration = intPreferencesKey("default_duration")
        val haptics = booleanPreferencesKey("haptics")
        val penColor = intPreferencesKey("pen_color")
        val penWidth = floatPreferencesKey("pen_width")
        val hlColor = intPreferencesKey("hl_color")
        val hlWidth = floatPreferencesKey("hl_width")
        val seeded = booleanPreferencesKey("seeded_defaults")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            glassLevel = this[Keys.glass]?.let { runCatching { GlassLevel.valueOf(it) }.getOrNull() } ?: d.glassLevel,
            lastCourseId = this[Keys.lastCourse] ?: d.lastCourseId,
            stylusOnlyDrawing = this[Keys.stylusOnly] ?: d.stylusOnlyDrawing,
            defaultDurationMinutes = this[Keys.duration] ?: d.defaultDurationMinutes,
            hapticsEnabled = this[Keys.haptics] ?: d.hapticsEnabled,
            penColor = this[Keys.penColor] ?: d.penColor,
            penWidth = this[Keys.penWidth] ?: d.penWidth,
            highlighterColor = this[Keys.hlColor] ?: d.highlighterColor,
            highlighterWidth = this[Keys.hlWidth] ?: d.highlighterWidth,
            seededDefaults = this[Keys.seeded] ?: d.seededDefaults,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setGlassLevel(level: GlassLevel) = context.dataStore.edit { it[Keys.glass] = level.name }
    suspend fun setLastCourseId(id: Long) = context.dataStore.edit { it[Keys.lastCourse] = id }
    suspend fun setStylusOnly(value: Boolean) = context.dataStore.edit { it[Keys.stylusOnly] = value }
    suspend fun setDefaultDuration(minutes: Int) = context.dataStore.edit { it[Keys.duration] = minutes }
    suspend fun setHaptics(value: Boolean) = context.dataStore.edit { it[Keys.haptics] = value }
    suspend fun setSeeded(value: Boolean) = context.dataStore.edit { it[Keys.seeded] = value }

    suspend fun setPen(color: Int, width: Float) = context.dataStore.edit {
        it[Keys.penColor] = color
        it[Keys.penWidth] = width
    }

    suspend fun setHighlighter(color: Int, width: Float) = context.dataStore.edit {
        it[Keys.hlColor] = color
        it[Keys.hlWidth] = width
    }

    /** Vollständiges Ersetzen (z. B. bei Backup-Wiederherstellung). */
    suspend fun replaceAll(s: AppSettings) = context.dataStore.edit {
        it.clear()
        it[Keys.theme] = s.themeMode.name
        it[Keys.glass] = s.glassLevel.name
        it[Keys.lastCourse] = s.lastCourseId
        it[Keys.stylusOnly] = s.stylusOnlyDrawing
        it[Keys.duration] = s.defaultDurationMinutes
        it[Keys.haptics] = s.hapticsEnabled
        it[Keys.penColor] = s.penColor
        it[Keys.penWidth] = s.penWidth
        it[Keys.hlColor] = s.highlighterColor
        it[Keys.hlWidth] = s.highlighterWidth
        it[Keys.seeded] = true
    }
}
