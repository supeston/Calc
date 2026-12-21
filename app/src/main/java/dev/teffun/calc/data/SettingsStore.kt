package dev.teffun.calc.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.RoundingOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

enum class HapticScope {
    ALL,
    OPERATORS,
    EQUALS_ONLY,
    OFF
}

enum class HapticChannel {
    MEDIA,
    AUTO,
    HARDWARE,
    ALARM,
    SYSTEM
}

data class CalcSettings(
    val hapticScope: HapticScope = HapticScope.ALL,
    val hapticChannel: HapticChannel = HapticChannel.MEDIA,
    val hapticStrength: Float = 0.78f,
    val bypassTouchSetting: Boolean = true,
    val decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    val roundingOption: RoundingOption = RoundingOption.SMART,
    val thousandsGrouping: Boolean = true,
    val swipeToDelete: Boolean = true,
    val saveHistory: Boolean = true,
    val liveAnswers: Boolean = true,
    val showSteps: Boolean = true,
    val numberScrubbing: Boolean = true
)

data class HistoryEntry(
    val id: Long,
    val expression: String,
    val result: String,
    val isRounded: Boolean,
    val timestamp: Long,
    val exactValue: String? = null,
    val rawExpression: String? = null
)

private val Context.calcDataStore: DataStore<Preferences> by preferencesDataStore(name = "calc_prefs")

class SettingsStore internal constructor(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.calcDataStore)

    private object Keys {
        val HAPTIC_SCOPE = stringPreferencesKey("haptic_scope")
        val HAPTIC_CHANNEL = stringPreferencesKey("haptic_channel")
        val HAPTIC_STRENGTH = floatPreferencesKey("haptic_strength")
        val BYPASS_TOUCH = booleanPreferencesKey("bypass_touch")
        val DECIMAL_SEP = stringPreferencesKey("decimal_separator")
        val ROUNDING = stringPreferencesKey("rounding")
        val GROUPING = booleanPreferencesKey("thousands_grouping")
        val SWIPE_DELETE = booleanPreferencesKey("swipe_to_delete")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val LIVE_ANSWERS = booleanPreferencesKey("live_answers")
        val SHOW_STEPS = booleanPreferencesKey("show_steps")
        val NUMBER_SCRUBBING = booleanPreferencesKey("number_scrubbing")
        val HISTORY_JSON = stringPreferencesKey("history_json")
    }

    val settingsFlow: Flow<CalcSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences())
            else throw e
        }
        .map { prefs -> readSettings(prefs) }

    val historyFlow: Flow<List<HistoryEntry>> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences())
            else throw e
        }
        .map { prefs -> prefs[Keys.HISTORY_JSON].orEmpty() }
        .distinctUntilChanged()
        .map(::decodeHistory)
        .flowOn(Dispatchers.IO)

    private val writes = Mutex()

    // DataStore runs the transform in the caller's context. Keep JSON work off the main looper.
    private suspend fun edit(transform: (MutablePreferences) -> Unit) {
        writes.withLock {
            withContext(Dispatchers.IO) { dataStore.edit { transform(it) } }
        }
    }

    suspend fun updateSettings(transform: (CalcSettings) -> CalcSettings) {
        edit { prefs ->
            val next = transform(readSettings(prefs))
            prefs[Keys.HAPTIC_SCOPE] = next.hapticScope.name
            prefs[Keys.HAPTIC_CHANNEL] = next.hapticChannel.name
            prefs[Keys.HAPTIC_STRENGTH] = next.hapticStrength.coerceIn(0.25f, 1.0f)
            prefs[Keys.BYPASS_TOUCH] = next.bypassTouchSetting
            prefs[Keys.DECIMAL_SEP] = next.decimalSeparator.name
            prefs[Keys.ROUNDING] = next.roundingOption.name
            prefs[Keys.GROUPING] = next.thousandsGrouping
            prefs[Keys.SWIPE_DELETE] = next.swipeToDelete
            prefs[Keys.SAVE_HISTORY] = next.saveHistory
            prefs[Keys.LIVE_ANSWERS] = next.liveAnswers
            prefs[Keys.SHOW_STEPS] = next.showSteps
            prefs[Keys.NUMBER_SCRUBBING] = next.numberScrubbing
        }
    }

    suspend fun saveHistory(entries: List<HistoryEntry>) {
        edit { prefs ->
            prefs[Keys.HISTORY_JSON] = encodeHistory(entries.take(MAX_HISTORY_ITEMS))
        }
    }

    suspend fun updateHistory(transform: (List<HistoryEntry>) -> List<HistoryEntry>): List<HistoryEntry> {
        var updated = emptyList<HistoryEntry>()
        edit { prefs ->
            updated = transform(decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty())).take(MAX_HISTORY_ITEMS)
            prefs[Keys.HISTORY_JSON] = encodeHistory(updated)
        }
        return updated
    }

    private fun readSettings(prefs: Preferences): CalcSettings = CalcSettings(
        hapticScope = prefs[Keys.HAPTIC_SCOPE]?.let { enumOrDefault(it, HapticScope.ALL) }
            ?: HapticScope.ALL,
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
        liveAnswers = prefs[Keys.LIVE_ANSWERS] ?: true,
        showSteps = prefs[Keys.SHOW_STEPS] ?: true,
        numberScrubbing = prefs[Keys.NUMBER_SCRUBBING] ?: true
    )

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
                    put("exactValue", entry.exactValue)
                    put("rawExpression", entry.rawExpression)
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
                    timestamp = obj.optLong("timestamp", 0L),
                    exactValue = obj.optString("exactValue").takeIf { it.isNotBlank() },
                    rawExpression = obj.optString("rawExpression").takeIf { it.isNotBlank() }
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
