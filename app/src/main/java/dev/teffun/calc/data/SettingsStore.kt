package dev.teffun.calc.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.RoundingOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

enum class HapticScope(val label: String) {
    ALL("All"),
    OPERATORS("Ops"),
    EQUALS_ONLY("="),
    OFF("Off")
}

enum class HapticStyle(val label: String) {
    TICK("Tick"),
    CRISP("Crisp"),
    THUMP("Thump"),
    DEEP("Deep")
}

enum class HapticChannel(val label: String, val caption: String) {
    MEDIA("Media", "Works on OriginOS when touch vibration is off"),
    AUTO("Default", "Matches Telegram direct Vibrator calls"),
    HARDWARE("Hardware", "Uses hardware feedback vibration bucket"),
    ALARM("Alarm", "Highest non-privileged vibration bucket"),
    SYSTEM("System", "Follows Android touch feedback toggle")
}

data class CalcSettings(
    val hapticScope: HapticScope = HapticScope.ALL,
    val hapticStyle: HapticStyle = HapticStyle.CRISP,
    val hapticChannel: HapticChannel = HapticChannel.MEDIA,
    val hapticStrength: Float = 0.78f,
    val bypassTouchSetting: Boolean = true,
    val decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    val roundingOption: RoundingOption = RoundingOption.SMART,
    val thousandsGrouping: Boolean = true,
    val swipeToDelete: Boolean = true,
    val saveHistory: Boolean = true,
    val expressiveMotion: Boolean = true,
    val shapeFeedback: Boolean = true
)

data class HistoryEntry(
    val id: Long,
    val expression: String,
    val result: String,
    val isRounded: Boolean,
    val timestamp: Long
)

private val Context.calcDataStore: DataStore<Preferences> by preferencesDataStore(name = "calc_prefs")

class SettingsStore(private val context: Context) {
    private object Keys {
        val HAPTIC_SCOPE = stringPreferencesKey("haptic_scope")
        val HAPTIC_STYLE = stringPreferencesKey("haptic_style")
        val HAPTIC_CHANNEL = stringPreferencesKey("haptic_channel")
        val HAPTIC_STRENGTH = floatPreferencesKey("haptic_strength")
        val BYPASS_TOUCH = booleanPreferencesKey("bypass_touch")
        val DECIMAL_SEP = stringPreferencesKey("decimal_separator")
        val ROUNDING = stringPreferencesKey("rounding")
        val GROUPING = booleanPreferencesKey("thousands_grouping")
        val SWIPE_DELETE = booleanPreferencesKey("swipe_to_delete")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val EXPRESSIVE_MOTION = booleanPreferencesKey("expressive_motion")
        val SHAPE_FEEDBACK = booleanPreferencesKey("shape_feedback")
        val HISTORY_JSON = stringPreferencesKey("history_json")
    }

    val settingsFlow: Flow<CalcSettings> = context.calcDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            CalcSettings(
                hapticScope = prefs[Keys.HAPTIC_SCOPE]?.let { enumOrDefault(it, HapticScope.ALL) }
                    ?: HapticScope.ALL,
                hapticStyle = prefs[Keys.HAPTIC_STYLE]?.let { enumOrDefault(it, HapticStyle.CRISP) }
                    ?: HapticStyle.CRISP,
                hapticChannel = prefs[Keys.HAPTIC_CHANNEL]?.let { enumOrDefault(it, HapticChannel.MEDIA) }
                    ?: HapticChannel.MEDIA,
                hapticStrength = (prefs[Keys.HAPTIC_STRENGTH] ?: 0.78f).coerceIn(0.25f, 1.0f),
                bypassTouchSetting = prefs[Keys.BYPASS_TOUCH] ?: true,
                decimalSeparator = prefs[Keys.DECIMAL_SEP]?.let { enumOrDefault(it, DecimalSeparator.DOT) }
                    ?: DecimalSeparator.DOT,
                roundingOption = prefs[Keys.ROUNDING]?.let { enumOrDefault(it, RoundingOption.SMART) }
                    ?: RoundingOption.SMART,
                thousandsGrouping = prefs[Keys.GROUPING] ?: true,
                swipeToDelete = prefs[Keys.SWIPE_DELETE] ?: true,
                saveHistory = prefs[Keys.SAVE_HISTORY] ?: true,
                expressiveMotion = prefs[Keys.EXPRESSIVE_MOTION] ?: true,
                shapeFeedback = prefs[Keys.SHAPE_FEEDBACK] ?: true
            )
        }

    val historyFlow: Flow<List<HistoryEntry>> = context.calcDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty())
        }

    suspend fun updateSettings(transform: (CalcSettings) -> CalcSettings) {
        context.calcDataStore.edit { prefs ->
            val current = CalcSettings(
                hapticScope = prefs[Keys.HAPTIC_SCOPE]?.let { enumOrDefault(it, HapticScope.ALL) } ?: HapticScope.ALL,
                hapticStyle = prefs[Keys.HAPTIC_STYLE]?.let { enumOrDefault(it, HapticStyle.CRISP) } ?: HapticStyle.CRISP,
                hapticChannel = prefs[Keys.HAPTIC_CHANNEL]?.let { enumOrDefault(it, HapticChannel.MEDIA) } ?: HapticChannel.MEDIA,
                hapticStrength = (prefs[Keys.HAPTIC_STRENGTH] ?: 0.78f).coerceIn(0.25f, 1.0f),
                bypassTouchSetting = prefs[Keys.BYPASS_TOUCH] ?: true,
                decimalSeparator = prefs[Keys.DECIMAL_SEP]?.let { enumOrDefault(it, DecimalSeparator.DOT) } ?: DecimalSeparator.DOT,
                roundingOption = prefs[Keys.ROUNDING]?.let { enumOrDefault(it, RoundingOption.SMART) } ?: RoundingOption.SMART,
                thousandsGrouping = prefs[Keys.GROUPING] ?: true,
                swipeToDelete = prefs[Keys.SWIPE_DELETE] ?: true,
                saveHistory = prefs[Keys.SAVE_HISTORY] ?: true,
                expressiveMotion = prefs[Keys.EXPRESSIVE_MOTION] ?: true,
                shapeFeedback = prefs[Keys.SHAPE_FEEDBACK] ?: true
            )
            val next = transform(current)
            prefs[Keys.HAPTIC_SCOPE] = next.hapticScope.name
            prefs[Keys.HAPTIC_STYLE] = next.hapticStyle.name
            prefs[Keys.HAPTIC_CHANNEL] = next.hapticChannel.name
            prefs[Keys.HAPTIC_STRENGTH] = next.hapticStrength.coerceIn(0.25f, 1.0f)
            prefs[Keys.BYPASS_TOUCH] = next.bypassTouchSetting
            prefs[Keys.DECIMAL_SEP] = next.decimalSeparator.name
            prefs[Keys.ROUNDING] = next.roundingOption.name
            prefs[Keys.GROUPING] = next.thousandsGrouping
            prefs[Keys.SWIPE_DELETE] = next.swipeToDelete
            prefs[Keys.SAVE_HISTORY] = next.saveHistory
            prefs[Keys.EXPRESSIVE_MOTION] = next.expressiveMotion
            prefs[Keys.SHAPE_FEEDBACK] = next.shapeFeedback
        }
    }

    suspend fun saveHistory(entries: List<HistoryEntry>) {
        context.calcDataStore.edit { prefs ->
            prefs[Keys.HISTORY_JSON] = encodeHistory(entries.take(MAX_HISTORY_ITEMS))
        }
    }

    private fun encodeHistory(entries: List<HistoryEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("expression", entry.expression)
                    put("result", entry.result)
                    put("isRounded", entry.isRounded)
                    put("timestamp", entry.timestamp)
                }
            )
        }
        return array.toString()
    }

    private fun decodeHistory(json: String): List<HistoryEntry> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { idx ->
                val obj = array.getJSONObject(idx)
                HistoryEntry(
                    id = obj.getLong("id"),
                    expression = obj.getString("expression"),
                    result = obj.getString("result"),
                    isRounded = obj.optBoolean("isRounded", false),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)

    companion object {
        const val MAX_HISTORY_ITEMS = 100
    }
}
