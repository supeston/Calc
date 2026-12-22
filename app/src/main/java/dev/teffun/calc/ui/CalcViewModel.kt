package dev.teffun.calc.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.R
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.data.SettingsStore
import dev.teffun.calc.engine.AnswerForm
import dev.teffun.calc.engine.AnswerFormats
import dev.teffun.calc.engine.CalculationStep
import dev.teffun.calc.engine.ClipboardText
import dev.teffun.calc.engine.LiveAnswer
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.DisplayGlyph
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RawGlyph
import dev.teffun.calc.engine.RepeatOperation
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.update.ApkInstaller
import dev.teffun.calc.update.DownloadOutcome
import dev.teffun.calc.update.InstallCallbackEvent
import dev.teffun.calc.update.InstallEvents
import dev.teffun.calc.update.InstallOutcome
import dev.teffun.calc.update.ReleaseFeedState
import dev.teffun.calc.update.ReleaseInfo
import dev.teffun.calc.update.ReleasesFetchResult
import dev.teffun.calc.update.UpdateChecker
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal

data class ResultPrefix(
    val value: BigDecimal,
    val length: Int,
    val lastId: Long,
    val forceRounded: Boolean = false,
    val lastStep: CalculationStep? = null
)

data class CalcUiState(
    val tokens: List<RawGlyph> = emptyList(),
    val cursor: Int = tokens.size,
    val previousRaw: String? = null,
    val answerIndex: Int = 0,
    val liveAnswer: LiveAnswer? = null,
    val glyphs: List<DisplayGlyph> = emptyList(),
    val resultPrefix: ResultPrefix? = null,
    val resultLabel: String = "",
    val previousExpression: String? = null,
    val previewOutcome: EvalOutcome = EvalOutcome.Empty,
    val justEvaluated: Boolean = false,
    val activeOperator: Char? = null,
    val lastRoundedFlag: Boolean = false,
    val commitTick: Int = 0,
    val clearTick: Int = 0,
    val restoreTick: Int = 0,
    val editTick: Int = 0,
    val operatorSwapTick: Int = 0,
    val settings: CalcSettings = CalcSettings(),
    val history: List<HistoryEntry> = emptyList(),
    val updateState: UpdateState = UpdateState.Idle,
    val releasesState: ReleaseFeedState = ReleaseFeedState.Idle,
    val copyNoticeTick: Int = 0
) {
    val prefixSlots get() = resultLabel.count { !it.isWhitespace() }
    val hiddenDigits get() = (resultPrefix?.length ?: 0) - prefixSlots
    val visibleLength get() = tokens.size - hiddenDigits
    val rawCursor get() = cursor + hiddenDigits
    val answer get() = liveAnswer?.forms?.getOrNull(answerIndex)

    val rawExpression: String
        get() = tokens.joinToString("") { it.ch.toString() }

    val formattedExpression: String
        get() = resultLabel + glyphs.joinToString("") { it.char.toString() }

    val isEmpty: Boolean
        get() = tokens.isEmpty()
}

class CalcViewModel internal constructor(
    application: Application,
    private val store: SettingsStore
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, SettingsStore(application))

    val haptics = HapticEngine(application)

    private val _state = MutableStateFlow(CalcUiState())
    val state: StateFlow<CalcUiState> = _state.asStateFlow()

    private val _pendingInstallIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 2)
    val pendingInstallIntent: SharedFlow<Intent> = _pendingInstallIntent.asSharedFlow()

    private var downloadJob: Job? = null
    private var feedJob: Job? = null
    private var activeUpdateRelease: ReleaseInfo? = null

    private var nextTokenId = 1L
    private var lastRepeatOp: RepeatOperation? = null
    private var lastResultValue: BigDecimal? = null

    private var settingsEdited = false
    private var historyEdits = 0

    init {
        viewModelScope.launch {
            val loaded = store.settingsFlow.first()
            if (!settingsEdited) {
                _state.update { current ->
                    recompute(current.copy(settings = loaded), skipPreview = current.justEvaluated)
                }
            }
        }
        viewModelScope.launch {
            store.historyFlow.collect { entries ->
                if (historyEdits == 0) _state.update { it.copy(history = entries) }
            }
        }
        viewModelScope.launch {
            InstallEvents.events.collect { event ->
                handleInstallEvent(event)
            }
        }
    }

    private data class Edit(
        val state: CalcUiState,
        val repeat: RepeatOperation?,
        val result: BigDecimal?
    )

    private val undo = ArrayDeque<Edit>()

    private fun checkpoint() {
        if (undo.size == 64) undo.removeFirst()
        val current = _state.value
        undo.addLast(Edit(current.copy(history = emptyList(), releasesState = ReleaseFeedState.Idle),
            lastRepeatOp, lastResultValue))
    }

    fun onUndo(): Boolean {
        val edit = undo.removeLastOrNull() ?: return false
        lastRepeatOp = edit.repeat
        lastResultValue = edit.result
        _state.update { now ->
            val old = edit.state
            val restored = recompute(old.copy(
                settings = now.settings, history = now.history, updateState = now.updateState,
                releasesState = now.releasesState, copyNoticeTick = now.copyNoticeTick,
                clearTick = now.clearTick, restoreTick = now.restoreTick, commitTick = now.commitTick,
                editTick = now.editTick + 1
            ), skipPreview = old.justEvaluated)
            if (old.justEvaluated && old.previewOutcome is EvalOutcome.Error) {
                restored.copy(previewOutcome = old.previewOutcome)
            } else restored
        }
        return true
    }

    fun onMoveCursor(slot: Int): Boolean {
        val current = _state.value
        if (current.justEvaluated || current.isEmpty) return false
        val target = slot.coerceIn(0, current.visibleLength)
        if (target == current.cursor) return false
        _state.update { it.copy(cursor = target, editTick = it.editTick + 1) }
        return true
    }

    fun onCycleAnswer() {
        _state.update { current ->
            val answer = current.liveAnswer ?: return@update current
            current.copy(answerIndex = (current.answerIndex + 1) % answer.forms.size)
        }
    }

    fun onPaste(source: CharSequence): Boolean {
        if (!_state.value.isEmpty) return false
        val raw = ClipboardText.normalize(source, MAX_EXPRESSION_LENGTH) ?: return false
        replaceInput(_state.value, raw.map { RawGlyph(nextId(), it) }, raw.length)
        return true
    }

    private fun CalcUiState.editable(fresh: Boolean = false, touchPrefix: Boolean = false): CalcUiState {
        if (fresh && justEvaluated) return copy(tokens = emptyList(), cursor = 0,
            resultPrefix = null, resultLabel = "", previousExpression = null, previousRaw = null)
        if (resultPrefix == null || !touchPrefix) return this
        val raw = ExpressionEngine.rawFromDisplay(resultLabel) ?: return this
        val visible = raw.mapIndexed { index, ch ->
            val old = tokens.getOrNull(index)
            if (old?.ch == ch) old else RawGlyph(nextId(), ch)
        }
        val position = if (cursor >= prefixSlots) raw.length + cursor - prefixSlots
            else cursor.coerceAtMost(raw.length)
        return copy(tokens = visible + tokens.drop(resultPrefix.length), resultPrefix = null,
            resultLabel = "", cursor = position, previousExpression = null, previousRaw = null)
    }

    private fun replaceInput(
        base: CalcUiState, tokens: List<RawGlyph>, position: Int, swapped: Boolean = false,
        clear: Boolean = false, saveUndo: Boolean = true
    ) {
        if (saveUndo) checkpoint()
        lastRepeatOp = null
        lastResultValue = null
        _state.update { now ->
            recompute(now.copy(
                tokens = tokens, resultPrefix = base.resultPrefix,
                previousExpression = base.previousExpression, previousRaw = base.previousRaw,
                cursor = position, justEvaluated = false, lastRoundedFlag = false, answerIndex = 0,
                editTick = now.editTick + 1, clearTick = now.clearTick + if (clear) 1 else 0,
                operatorSwapTick = now.operatorSwapTick + if (swapped) 1 else 0
            ))
        }
    }

    private fun insert(ch: Char) {
        val current = _state.value
        val number = ch.isDigit() || ch == '.'
        if (current.justEvaluated && ch == ')') {
            if (current.answer is AnswerForm.Mixed || current.answer is AnswerForm.Remainder) {
                _state.update { it.copy(answerIndex = 0, editTick = it.editTick + 1) }
            }
            return
        }
        val base = current.editable(fresh = number || ch == '(',
            touchPrefix = current.cursor < current.prefixSlots ||
                number && current.cursor == current.prefixSlots)
        val position = base.rawCursor
        val left = base.tokens.take(position)
        val right = base.tokens.drop(position)
        val last = left.lastOrNull()?.ch
        val next = right.firstOrNull()?.ch
        var swapped = false
        var removed = 0
        var added = listOf(RawGlyph(nextId(), ch))
        when {
            ch.isDigit() -> {
                if (shouldReplaceLeadingZero(left) && next?.isDigit() != true) removed = 1
            }
            ch == '.' -> {
                if (currentNumberHasDecimal(left) || currentNumberHasDecimal(right.asReversed())) return
                if (last == null || ExpressionEngine.isOperator(last) || last == '(') {
                    added = listOf(RawGlyph(nextId(), '0')) + added
                }
            }
            ch == ')' -> {
                val raw = left.joinToString("") { it.ch.toString() }
                if (last == null || ExpressionEngine.chooseSmartParen(raw) != ')' || last == '.') return
            }
            ch == '%' -> {
                if (last == null || ExpressionEngine.isOperator(last) || last == '(' || last == '.') return
            }
            ExpressionEngine.isOperator(ch) -> when {
                last == null || last == '(' -> if (ch != '−') return
                left.size == 1 && last == '−' -> {
                    if (ch == '−') return
                    removed = 1
                    added = emptyList()
                }
                ExpressionEngine.isOperator(last) -> {
                    val unary = last == '−' && left.getOrNull(left.size - 2)?.ch in listOf('×', '÷')
                    val addSign = ch == '−' && last in "×÷"
                    if (!addSign) {
                        if (last == ch && !unary) return
                        removed = if (unary) 2 else 1
                        swapped = true
                        added = listOf(RawGlyph(left[position - removed].id, ch))
                    }
                }
                last == '.' -> removed = 1
                next != null && ExpressionEngine.isOperator(next) -> {
                    val replaced = left + RawGlyph(right.first().id, ch) + right.drop(1)
                    replaceInput(base, replaced, base.cursor + 1, swapped = true)
                    return
                }
            }
            ch != '(' -> return
        }
        val tokens = left.dropLast(removed) + added + right
        if (tokens.size > base.inputLimit) return
        replaceInput(base, tokens, base.cursor - removed + added.size, swapped)
    }

    fun onDigit(digit: Char) { if (digit.isDigit()) insert(digit) }
    fun onDecimal() = insert('.')
    fun onOperator(op: Char) { if (ExpressionEngine.isOperator(op)) insert(op) }
    fun onParen(paren: Char) { if (paren == '(' || paren == ')') insert(paren) }
    fun onPercent() = insert('%')

    fun onBackspace() {
        val current = _state.value
        if (current.cursor == 0) return
        if (current.justEvaluated && (current.previewOutcome is EvalOutcome.Error ||
                '×' in current.resultLabel || current.cursor == 1)) {
            onClear()
            return
        }
        val base = current.editable(touchPrefix = current.cursor <= current.prefixSlots)
        val index = base.rawCursor - 1
        if (index !in base.tokens.indices) return
        replaceInput(base, base.tokens.take(index) + base.tokens.drop(index + 1), base.cursor - 1)
    }

    fun onClear() {
        if (_state.value.isEmpty) return
        replaceInput(CalcUiState(), emptyList(), 0, clear = true)
    }

    // Absolute displacement keeps the original number stable across carries, signs and reversals.
    fun onScrub(start: CalcUiState, slot: Int, ticks: Int, first: Boolean): Boolean {
        if (start.justEvaluated || !start.settings.numberScrubbing) return false
        val base = start.editable(touchPrefix = slot < start.prefixSlots)
        val raw = base.rawExpression
        val index = slot + base.hiddenDigits
        fun numeric(i: Int) = raw.getOrNull(i)?.let { it.isDigit() || it == '.' } == true
        if (!numeric(index)) return false
        var a = index
        var b = index + 1
        while (numeric(a - 1)) a--
        while (numeric(b)) b++
        if (a > 0 && raw[a - 1] == '−' && (a == 1 || raw[a - 2] in "(+−×÷")) a--
        val original = raw.substring(a, b).replace('−', '-').toBigDecimalOrNull() ?: return false
        val candidate = original + original.ulp() * ticks.toBigDecimal()
        val text = when {
            raw.getOrNull(b) == '%' && candidate.signum() < 0 -> BigDecimal.ZERO.setScale(original.scale()).toPlainString()
            ticks == 0 -> raw.substring(a, b)
            else -> candidate.toPlainString().replace('-', '−')
        }
        val tokens = base.tokens.take(a) + text.mapIndexed { i, ch ->
            if (a + i < b) base.tokens[a + i].copy(ch = ch) else RawGlyph(nextId(), ch)
        } + base.tokens.drop(b)
        if (tokens.size > base.inputLimit || tokens == _state.value.tokens) return false
        replaceInput(base, tokens, a + text.length - base.hiddenDigits, saveUndo = first)
        return true
    }

    fun onEquals() {
        val current = _state.value
        val s = current.settings

        val repeat = lastRepeatOp
        val prevVal = lastResultValue
        if (current.justEvaluated && repeat != null && prevVal != null) {
            val nextOutcome = ExpressionEngine.applyRepeat(
                current = prevVal,
                repeat = repeat,
                separator = s.decimalSeparator,
                grouping = s.thousandsGrouping,
                rounding = s.roundingOption
            )
            if (nextOutcome is EvalOutcome.Value) {
                val prevDisplay = ExpressionEngine.formatNumber(
                    prevVal, s.decimalSeparator, s.thousandsGrouping, s.roundingOption
                ).first
                val exprLabel = "$prevDisplay ${repeat.operator} ${
                    ExpressionEngine.formatNumber(
                        repeat.operand, s.decimalSeparator, s.thousandsGrouping, s.roundingOption
                    ).first
                }"
                val repeatRaw = ExpressionEngine.formatRawValueForInput(prevVal) + repeat.operator +
                    ExpressionEngine.formatRawValueForInput(repeat.operand)
                commitValue(exprLabel, repeatRaw, nextOutcome, repeat, s.saveHistory)
            } else if (nextOutcome is EvalOutcome.Error) {
                _state.update { it.copy(previewOutcome = nextOutcome) }
            }
            return
        }

        val raw = ExpressionEngine.prepareExpression(current.rawExpression, autoCloseParens = true) ?: return
        val complete = current.formattedExpression.trimEnd {
            it == ' ' || it == '(' || it == s.decimalSeparator.char || ExpressionEngine.isOperator(it)
        }
        val chained = if (current.resultPrefix != null && current.previousRaw != null &&
            current.tokens.size > current.resultPrefix.length &&
            ExpressionEngine.formatNumber(current.resultPrefix.value, s.decimalSeparator,
                s.thousandsGrouping, s.roundingOption).second
        ) {
            val prior = current.previousExpression?.removeSuffix(" =").orEmpty()
            if (prior.length in 1..40 && '≈' !in prior && '×' !in current.resultLabel) {
                "($prior)" + complete.removePrefix(current.resultLabel)
            } else "≈ $complete"
        } else complete
        val formattedExpr = chained + ")".repeat(ExpressionEngine.countUnclosedParens(chained))
        val (outcome, extractedRepeat) = ExpressionEngine.evaluateForCommit(
            expression = raw,
            separator = s.decimalSeparator,
            grouping = s.thousandsGrouping,
            rounding = s.roundingOption
        )
        when (outcome) {
            is EvalOutcome.Value -> commitValue(formattedExpr, raw, outcome, extractedRepeat, s.saveHistory)
            is EvalOutcome.Error -> _state.update { it.copy(previewOutcome = outcome) }
            EvalOutcome.Empty -> Unit
        }
    }

    private fun commitValue(
        expressionLabel: String,
        raw: String,
        outcome: EvalOutcome.Value,
        repeatOp: RepeatOperation?,
        saveHistory: Boolean
    ) {
        val rawResult = ExpressionEngine.formatRawValueForInput(outcome.value)
        val resultTokens = rawResult.map { RawGlyph(nextId(), it) }
        checkpoint()
        lastRepeatOp = repeatOp
        lastResultValue = outcome.value

        _state.update { current ->
            val s = current.settings
            val label = ExpressionEngine.compactHistory(expressionLabel, s.decimalSeparator, s.roundingOption)
            val updated = current.copy(
                tokens = resultTokens,
                resultPrefix = ResultPrefix(outcome.value, resultTokens.size, resultTokens.last().id,
                    lastStep = outcome.lastStep),
                cursor = outcome.formatted.count { !it.isWhitespace() },
                answerIndex = 0,
                previousRaw = raw,
                previousExpression = "$label =",
                previewOutcome = EvalOutcome.Empty,
                justEvaluated = true,
                lastRoundedFlag = outcome.isRounded,
                commitTick = current.commitTick + 1,
                editTick = current.editTick + 1
            )
            recompute(updated, skipPreview = true)
        }

        if (saveHistory) {
            val entry = HistoryEntry(
                id = System.nanoTime(),
                expression = expressionLabel,
                result = outcome.formatted,
                isRounded = outcome.isRounded,
                timestamp = System.currentTimeMillis(),
                exactValue = outcome.value.toString(),
                rawExpression = raw
            )
            val newHistory = (listOf(entry) + _state.value.history).take(SettingsStore.MAX_HISTORY_ITEMS)
            _state.update { it.copy(history = newHistory) }
            persistHistory { (listOf(entry) + it).take(SettingsStore.MAX_HISTORY_ITEMS) }
        }
    }

    fun onEditExpression(raw: String) {
        val tokens = raw.map { RawGlyph(nextId(), it) }
        replaceInput(CalcUiState(), tokens, tokens.size)
    }

    fun onRestoreHistory(entry: HistoryEntry, useResultOnly: Boolean) {
        val expression = entry.rawExpression ?: ExpressionEngine.rawFromDisplay(entry.expression)
        val computed = expression?.let {
            ExpressionEngine.evaluateForCommit(it, DecimalSeparator.DOT, false, RoundingOption.SMART).first
        } as? EvalOutcome.Value
        val exact = entry.exactValue?.toBigDecimalOrNull()
        val value = if (useResultOnly) {
            exact ?: computed?.value?.takeIf { entry.isRounded } ?:
                ExpressionEngine.rawFromDisplay(entry.result)?.replace('−', '-')?.toBigDecimalOrNull() ?: return
        } else null
        if (value != null && (value.scale() !in -100..10000 || value.abs() > BigDecimal("1E100"))) return
        val cleaned = value?.let(ExpressionEngine::formatRawValueForInput) ?: expression ?: return
        val tokens = cleaned.map { RawGlyph(nextId(), it) }
        if (tokens.isEmpty()) return
        val restored = value?.let {
            ResultPrefix(it, tokens.size, tokens.last().id, entry.isRounded && exact == null && computed == null,
                computed?.lastStep)
        }
        checkpoint()
        lastRepeatOp = null
        lastResultValue = null
        _state.update { current ->
            recompute(
                current.copy(
                    tokens = tokens,
                    resultPrefix = restored,
                    cursor = tokens.size,
                    previousRaw = expression.takeIf { useResultOnly },
                    answerIndex = 0,
                    previousExpression = if (useResultOnly) {
                        val s = current.settings
                        val label = ExpressionEngine.compactHistory(entry.expression, s.decimalSeparator, s.roundingOption)
                        "$label ="
                    } else null,
                    justEvaluated = useResultOnly,
                    restoreTick = current.restoreTick + 1,
                    lastRoundedFlag = useResultOnly && entry.isRounded,
                    commitTick = current.commitTick + 1,
                    editTick = current.editTick + 1
                ),
                skipPreview = useResultOnly
            )
        }
    }

    fun onDeleteHistoryEntry(id: Long) {
        val next = _state.value.history.filterNot { it.id == id }
        _state.update { it.copy(history = next) }
        persistHistory { entries -> entries.filterNot { it.id == id } }
    }

    fun onClearHistory() {
        _state.update { it.copy(history = emptyList()) }
        persistHistory { emptyList() }
    }

    private fun persistHistory(transform: (List<HistoryEntry>) -> List<HistoryEntry>) {
        historyEdits++
        viewModelScope.launch {
            try {
                val saved = store.updateHistory(transform)
                if (historyEdits == 1) _state.update { it.copy(history = saved) }
            } finally {
                historyEdits--
            }
        }
    }

    fun notifyCopied() {
        _state.update { it.copy(copyNoticeTick = it.copyNoticeTick + 1) }
    }

    fun setHapticScope(scope: HapticScope) = updateSetting { it.copy(hapticScope = scope) }
    fun setHapticChannel(channel: HapticChannel) = updateSetting { it.copy(hapticChannel = channel) }
    fun setHapticStrength(strength: Float) = updateSetting { it.copy(hapticStrength = strength.coerceIn(0.25f, 1.0f)) }
    fun setBypassTouch(enabled: Boolean) = updateSetting { it.copy(bypassTouchSetting = enabled) }
    fun setDecimalSeparator(sep: DecimalSeparator) = updateSetting { it.copy(decimalSeparator = sep) }
    fun setRounding(option: RoundingOption) = updateSetting { it.copy(roundingOption = option) }
    fun setGrouping(enabled: Boolean) = updateSetting { it.copy(thousandsGrouping = enabled) }
    fun setSwipeToDelete(enabled: Boolean) = updateSetting { it.copy(swipeToDelete = enabled) }
    fun setLiveAnswers(enabled: Boolean) = updateSetting { it.copy(liveAnswers = enabled) }
    fun setShowSteps(enabled: Boolean) = updateSetting { it.copy(showSteps = enabled) }
    fun setNumberScrubbing(enabled: Boolean) = updateSetting { it.copy(numberScrubbing = enabled) }
    fun setSaveHistory(enabled: Boolean) = updateSetting { it.copy(saveHistory = enabled) }

    fun loadReleasesIfNeeded() {
        val currentFeed = _state.value.releasesState
        if (currentFeed is ReleaseFeedState.Loading || currentFeed is ReleaseFeedState.Loaded) return
        fetchReleases(updateCheckStatus = false)
    }

    fun retryReleases() {
        fetchReleases(updateCheckStatus = false)
    }

    fun checkForUpdates() {
        val current = _state.value.updateState
        if (current is UpdateState.Checking ||
            current is UpdateState.Downloading ||
            current is UpdateState.Installing
        ) return
        fetchReleases(updateCheckStatus = true)
    }

    fun loadMoreReleases() {
        val feed = _state.value.releasesState as? ReleaseFeedState.Loaded ?: return
        val page = feed.nextPage ?: return
        if (feed.loadingMore || feedJob?.isActive == true) return
        _state.update { it.copy(releasesState = feed.copy(loadingMore = true, appendError = null)) }
        feedJob = viewModelScope.launch {
            val result = UpdateChecker.fetchReleases(BuildConfig.VERSION_NAME, page)
            _state.update { it.copy(releasesState = feed.append(result)) }
        }
    }

    private fun fetchReleases(updateCheckStatus: Boolean) {
        feedJob?.cancel()
        if (updateCheckStatus) {
            _state.update {
                it.copy(
                    updateState = UpdateState.Checking,
                    releasesState = if (it.releasesState is ReleaseFeedState.Loaded) it.releasesState else ReleaseFeedState.Loading
                )
            }
        } else {
            _state.update { it.copy(releasesState = ReleaseFeedState.Loading) }
        }
        feedJob = viewModelScope.launch {
            when (val result = UpdateChecker.fetchReleases(BuildConfig.VERSION_NAME)) {
                is ReleasesFetchResult.Success -> {
                    val evaluated = UpdateChecker.evaluateLatestUpdate(result.releases, BuildConfig.VERSION_NAME)
                    _state.update { current ->
                        val nextUpdateState = when {
                            updateCheckStatus -> evaluated
                            current.updateState is UpdateState.Idle -> evaluated
                            else -> current.updateState
                        }
                        current.copy(
                            releasesState = ReleaseFeedState.Loaded(result.releases, nextPage = result.nextPage),
                            updateState = nextUpdateState
                        )
                    }
                }
                is ReleasesFetchResult.Failure -> {
                    _state.update { current ->
                        current.copy(
                            releasesState = ReleaseFeedState.Error(result.reason, result.httpCode),
                            updateState = if (updateCheckStatus) {
                                UpdateState.Error(result.reason, result.httpCode)
                            } else {
                                current.updateState
                            }
                        )
                    }
                }
            }
        }
    }

    fun startUpdateDownload(release: ReleaseInfo) {
        val asset = release.apkAsset ?: run {
            _state.update { it.copy(updateState = UpdateState.Error(UpdateErrorReason.NO_APK_ASSET, retryTarget = release)) }
            return
        }
        if (downloadJob?.isActive == true) return
        activeUpdateRelease = release

        val app = getApplication<Application>()
        val cached = ApkInstaller.findValidCachedApk(app, asset)
        if (cached != null) {
            proceedToInstall(release, asset, cached)
            return
        }

        _state.update {
            it.copy(
                updateState = UpdateState.Downloading(
                    release = release,
                    apkAsset = asset,
                    bytesDownloaded = 0L,
                    totalBytes = asset.sizeBytes,
                    progress = UpdateChecker.downloadProgress(0L, asset.sizeBytes)
                )
            )
        }

        downloadJob = viewModelScope.launch {
            val outcome = ApkInstaller.downloadApk(
                context = app,
                asset = asset,
                userAgent = "Calc/${BuildConfig.VERSION_NAME}",
                onProgress = { downloaded, total, progress ->
                    _state.update { current ->
                        if (current.updateState is UpdateState.Downloading) {
                            current.copy(
                                updateState = UpdateState.Downloading(
                                    release = release,
                                    apkAsset = asset,
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    progress = progress
                                )
                            )
                        } else {
                            current
                        }
                    }
                }
            )
            when (outcome) {
                is DownloadOutcome.Success -> proceedToInstall(release, asset, outcome.file)
                DownloadOutcome.Cancelled -> {
                    _state.update { it.copy(updateState = UpdateState.Available(release, asset)) }
                }
                is DownloadOutcome.Error -> {
                    _state.update {
                        it.copy(
                            updateState = UpdateState.Error(
                                reason = outcome.reason,
                                httpCode = outcome.httpCode,
                                detail = outcome.detail,
                                retryTarget = release
                            )
                        )
                    }
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = activeUpdateRelease
        val asset = release?.apkAsset
        if (release != null && asset != null) {
            _state.update { it.copy(updateState = UpdateState.Available(release, asset)) }
        }
    }

    fun installReadyUpdate() {
        val current = _state.value.updateState
        if (current is UpdateState.ReadyToInstall) {
            proceedToInstall(current.release, current.apkAsset, File(current.apkFilePath))
        }
    }

    fun retryUpdate() {
        val current = _state.value.updateState
        val target = (current as? UpdateState.Error)?.retryTarget ?: activeUpdateRelease
        if (target != null && target.apkAsset != null) {
            startUpdateDownload(target)
        } else {
            checkForUpdates()
        }
    }

    fun onAppResumed() {
        val current = _state.value.updateState
        if (current is UpdateState.PermissionRequired) {
            val app = getApplication<Application>()
            if (ApkInstaller.canRequestPackageInstalls(app)) {
                val apkFile = File(current.apkFilePath)
                if (apkFile.isFile) {
                    proceedToInstall(current.release, current.apkAsset, apkFile)
                } else {
                    startUpdateDownload(current.release)
                }
            }
        }
    }

    private fun proceedToInstall(
        release: ReleaseInfo,
        asset: dev.teffun.calc.update.ReleaseAsset,
        apkFile: File
    ) {
        val app = getApplication<Application>()
        if (!ApkInstaller.canRequestPackageInstalls(app)) {
            _state.update {
                it.copy(updateState = UpdateState.PermissionRequired(release, asset, apkFile.absolutePath))
            }
            return
        }
        _state.update { it.copy(updateState = UpdateState.Installing(release, asset)) }
        viewModelScope.launch {
            when (val outcome = ApkInstaller.installApk(app, apkFile)) {
                InstallOutcome.Started -> Unit
                InstallOutcome.PermissionRequired -> {
                    _state.update {
                        it.copy(updateState = UpdateState.PermissionRequired(release, asset, apkFile.absolutePath))
                    }
                }
                is InstallOutcome.Error -> {
                    _state.update {
                        it.copy(
                            updateState = UpdateState.Error(
                                reason = outcome.reason,
                                detail = outcome.detail,
                                retryTarget = release
                            )
                        )
                    }
                }
            }
        }
    }

    private fun handleInstallEvent(event: InstallCallbackEvent) {
        val release = activeUpdateRelease
        val asset = release?.apkAsset
        when (event) {
            is InstallCallbackEvent.PendingUserAction -> {
                _pendingInstallIntent.tryEmit(event.intent)
            }
            InstallCallbackEvent.Success -> {
                val app = getApplication<Application>()
                ApkInstaller.cleanupStaleApks(ApkInstaller.updatesCacheDir(app))
                _state.update { it.copy(updateState = UpdateState.UpToDate(BuildConfig.VERSION_NAME)) }
            }
            is InstallCallbackEvent.Aborted -> {
                if (release != null && asset != null) {
                    val app = getApplication<Application>()
                    val cached = ApkInstaller.findValidCachedApk(app, asset)
                    val next = if (cached != null) {
                        UpdateState.ReadyToInstall(release, asset, cached.absolutePath)
                    } else {
                        UpdateState.Error(UpdateErrorReason.INSTALL_ABORTED, detail = event.message, retryTarget = release)
                    }
                    _state.update { it.copy(updateState = next) }
                } else {
                    _state.update { it.copy(updateState = UpdateState.Error(UpdateErrorReason.INSTALL_ABORTED)) }
                }
            }
            is InstallCallbackEvent.Failure -> {
                _state.update {
                    it.copy(
                        updateState = UpdateState.Error(
                            reason = event.reason,
                            detail = event.message,
                            retryTarget = release
                        )
                    )
                }
            }
        }
    }

    private fun updateSetting(transform: (CalcSettings) -> CalcSettings) {
        settingsEdited = true
        _state.update { current ->
            val updated = current.copy(settings = transform(current.settings))
            recompute(updated, skipPreview = current.justEvaluated)
        }
        viewModelScope.launch { store.updateSettings(transform) }
    }

    private fun recompute(state: CalcUiState, skipPreview: Boolean = false): CalcUiState {
        val s = state.settings
        val prefix = state.resultPrefix?.takeIf { result ->
            state.tokens.getOrNull(result.length - 1)?.id == result.lastId &&
                state.tokens.getOrNull(result.length)?.ch?.let { ExpressionEngine.isOperator(it) || it == '%' } != false
        }
        val formatted = prefix?.let {
            ExpressionEngine.formatNumber(it.value, s.decimalSeparator, s.thousandsGrouping, s.roundingOption)
        }
        // Keep the exact operand in tokens, including digits suppressed by rounding or scientific notation.
        val glyphs = if (prefix != null && formatted != null) {
            // Include one preceding digit so a following operator is binary.
            val suffix = state.tokens.drop(prefix.length - 1)
            ExpressionEngine.buildDisplayGlyphs(suffix, s.decimalSeparator, s.thousandsGrouping).drop(1)
        } else {
            ExpressionEngine.buildDisplayGlyphs(state.tokens, s.decimalSeparator, s.thousandsGrouping)
        }
        val activeOp = state.tokens.lastOrNull()?.ch?.takeIf {
            ExpressionEngine.isOperator(it) && state.tokens.size > 1
        }
        val outcome = if (skipPreview) {
            EvalOutcome.Empty
        } else {
            ExpressionEngine.evaluate(
                expression = state.rawExpression,
                separator = s.decimalSeparator,
                grouping = s.thousandsGrouping,
                rounding = s.roundingOption
            )
        }
        val answer = if (state.justEvaluated && prefix != null && formatted != null) {
            EvalOutcome.Value(prefix.value, formatted.first, formatted.second, prefix.lastStep)
        } else outcome as? EvalOutcome.Value
        val live = if (s.liveAnswers && answer != null) {
            AnswerFormats.forValue(answer, s.decimalSeparator, s.thousandsGrouping) {
                getApplication<Application>().getString(R.string.answer_remainder, it)
            }
        } else null
        val slots = formatted?.first?.count { !it.isWhitespace() } ?: 0
        val length = state.tokens.size - (prefix?.length ?: 0) + slots
        val cursor = when {
            state.justEvaluated -> length
            prefix != null && state.cursor >= state.prefixSlots -> state.cursor + slots - state.prefixSlots
            else -> state.cursor
        }
        return state.copy(
            cursor = cursor.coerceIn(0, length),
            liveAnswer = live,
            answerIndex = state.answerIndex.takeIf { live != null && it in live.forms.indices } ?: 0,
            previousRaw = state.previousRaw.takeUnless { state.isEmpty },
            glyphs = glyphs,
            resultPrefix = prefix,
            resultLabel = formatted?.first.orEmpty(),
            previousExpression = state.previousExpression.takeUnless { state.isEmpty },
            lastRoundedFlag = state.justEvaluated && (formatted?.second == true || prefix?.forceRounded == true),
            previewOutcome = outcome,
            activeOperator = activeOp
        )
    }

    private val CalcUiState.inputLimit: Int
        get() = MAX_EXPRESSION_LENGTH + (resultPrefix?.length ?: 0)

    private fun shouldReplaceLeadingZero(tokens: List<RawGlyph>): Boolean {
        if (tokens.isEmpty()) return false
        if (tokens.last().ch != '0') return false
        if (tokens.size == 1) return true
        val prev = tokens[tokens.size - 2].ch
        return ExpressionEngine.isOperator(prev) || prev == '('
    }

    private fun currentNumberHasDecimal(tokens: List<RawGlyph>): Boolean {
        for (i in tokens.lastIndex downTo 0) {
            val ch = tokens[i].ch
            if (ch == '.') return true
            if (!ch.isDigit()) return false
        }
        return false
    }

    private fun nextId(): Long = nextTokenId++

    companion object {
        private const val MAX_EXPRESSION_LENGTH = 64
    }
}
