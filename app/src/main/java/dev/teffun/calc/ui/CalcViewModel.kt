package dev.teffun.calc.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.data.SettingsStore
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
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal

data class ResultPrefix(
    val value: BigDecimal,
    val length: Int,
    val lastId: Long,
    val forceRounded: Boolean = false
)

data class CalcUiState(
    val tokens: List<RawGlyph> = emptyList(),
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
    val rawExpression: String
        get() = tokens.joinToString("") { it.ch.toString() }

    val formattedExpression: String
        get() = resultLabel + glyphs.joinToString("") { it.char.toString() }

    val isEmpty: Boolean
        get() = tokens.isEmpty()
}

class CalcViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    val haptics = HapticEngine(application)

    private val _state = MutableStateFlow(CalcUiState())
    val state: StateFlow<CalcUiState> = _state.asStateFlow()

    private val _pendingInstallIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 2)
    val pendingInstallIntent: SharedFlow<Intent> = _pendingInstallIntent.asSharedFlow()

    private var downloadJob: Job? = null
    private var activeUpdateRelease: ReleaseInfo? = null

    private var nextTokenId = 1L
    private var lastRepeatOp: RepeatOperation? = null
    private var lastResultValue: BigDecimal? = null

    init {
        viewModelScope.launch {
            store.settingsFlow.collect { loaded ->
                _state.update { current ->
                    recompute(current.copy(settings = loaded), skipPreview = current.justEvaluated)
                }
            }
        }
        viewModelScope.launch {
            store.historyFlow.collect { entries ->
                _state.update { it.copy(history = entries) }
            }
        }
        viewModelScope.launch {
            InstallEvents.events.collect { event ->
                handleInstallEvent(event)
            }
        }
    }

    fun onDigit(digit: Char) {
        if (!digit.isDigit()) return
        _state.update { current ->
            val base = if (current.justEvaluated) {
                lastRepeatOp = null
                lastResultValue = null
                emptyList()
            } else {
                current.tokens
            }

            val nextTokens = if (shouldReplaceLeadingZero(base)) {
                base.dropLast(1) + RawGlyph(nextId(), digit)
            } else if (base.size < current.inputLimit) {
                base + RawGlyph(nextId(), digit)
            } else {
                base
            }

            recompute(
                current.copy(
                    tokens = nextTokens,
                    previousExpression = if (current.justEvaluated) null else current.previousExpression,
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onDecimal() {
        _state.update { current ->
            val base = if (current.justEvaluated) {
                lastRepeatOp = null
                lastResultValue = null
                emptyList()
            } else {
                current.tokens
            }
            if (currentNumberHasDecimal(base) || base.size >= current.inputLimit) {
                return@update current
            }
            val last = base.lastOrNull()?.ch
            val prefixZero = last == null || ExpressionEngine.isOperator(last) || last == '('
            if (prefixZero && base.size + 2 > current.inputLimit) return@update current
            val added = buildList {
                if (prefixZero) add(RawGlyph(nextId(), '0'))
                add(RawGlyph(nextId(), '.'))
            }
            recompute(
                current.copy(
                    tokens = base + added,
                    previousExpression = if (current.justEvaluated) null else current.previousExpression,
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onOperator(op: Char) {
        if (!ExpressionEngine.isOperator(op)) return
        _state.update { current ->
            val base = current.tokens
            var swapped = false
            val nextTokens = when {
                base.isEmpty() -> {
                    if (op == ExpressionEngine.OP_SUB) listOf(RawGlyph(nextId(), op)) else base
                }
                base.size == 1 && base[0].ch == ExpressionEngine.OP_SUB -> {
                    if (op != ExpressionEngine.OP_SUB) emptyList() else base
                }
                else -> {
                    val last = base.last()
                    when {
                        last.ch == '(' -> {
                            if (op == ExpressionEngine.OP_SUB) base + RawGlyph(nextId(), op) else base
                        }
                        ExpressionEngine.isOperator(last.ch) -> {
                            if (op == ExpressionEngine.OP_SUB &&
                                (last.ch == ExpressionEngine.OP_MUL || last.ch == ExpressionEngine.OP_DIV)
                            ) {
                                base + RawGlyph(nextId(), op)
                            } else if (last.ch == ExpressionEngine.OP_SUB &&
                                base.size >= 2 &&
                                (base[base.size - 2].ch == ExpressionEngine.OP_MUL ||
                                    base[base.size - 2].ch == ExpressionEngine.OP_DIV)
                            ) {
                                swapped = true
                                base.dropLast(2) + RawGlyph(base[base.size - 2].id, op)
                            } else if (last.ch == op) {
                                base
                            } else {
                                swapped = true
                                base.dropLast(1) + RawGlyph(last.id, op)
                            }
                        }
                        last.ch == '.' -> {
                            base.dropLast(1) + RawGlyph(nextId(), op)
                        }
                        base.size < current.inputLimit -> {
                            base + RawGlyph(nextId(), op)
                        }
                        else -> base
                    }
                }
            }

            if (nextTokens == base || nextTokens.size > current.inputLimit) return@update current
            lastRepeatOp = null
            lastResultValue = null
            recompute(
                current.copy(
                    tokens = nextTokens,
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    operatorSwapTick = if (swapped) current.operatorSwapTick + 1 else current.operatorSwapTick,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onParen(paren: Char) {
        if (paren != '(' && paren != ')') return
        _state.update { current ->
            val base = if (current.justEvaluated) {
                if (paren == ')') return@update current
                lastRepeatOp = null
                lastResultValue = null
                emptyList()
            } else {
                current.tokens
            }
            if (base.size >= current.inputLimit) return@update current
            if (paren == ')') {
                val raw = base.joinToString("") { it.ch.toString() }
                val last = base.lastOrNull()?.ch ?: return@update current
                if (ExpressionEngine.countUnclosedParens(raw) <= 0 ||
                    ExpressionEngine.isOperator(last) ||
                    last == '(' ||
                    last == '.'
                ) {
                    return@update current
                }
            }
            recompute(
                current.copy(
                    tokens = base + RawGlyph(nextId(), paren),
                    previousExpression = if (current.justEvaluated) null else current.previousExpression,
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onPercent() {
        _state.update { current ->
            val base = current.tokens
            if (base.isEmpty() || base.size >= current.inputLimit) return@update current
            val last = base.last().ch
            if (ExpressionEngine.isOperator(last) || last == '(' || last == '.') return@update current
            lastRepeatOp = null
            lastResultValue = null
            recompute(
                current.copy(
                    tokens = base + RawGlyph(nextId(), '%'),
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onBackspace() {
        _state.update { current ->
            if (current.tokens.isEmpty()) return@update current
            lastRepeatOp = null
            lastResultValue = null
            if (current.justEvaluated) {
                val displayed = current.formattedExpression
                val isError = current.previewOutcome is EvalOutcome.Error
                val isScientific = '×' in displayed || 'E' in displayed || 'e' in displayed
                val editableRaw = if (isError || isScientific) null else ExpressionEngine.rawFromDisplay(displayed)
                if (editableRaw.isNullOrEmpty() || editableRaw.length == 1) {
                    return@update recompute(
                        current.copy(
                            tokens = emptyList(),
                            resultPrefix = null,
                            previousExpression = null,
                            previewOutcome = EvalOutcome.Empty,
                            justEvaluated = false,
                            lastRoundedFlag = false,
                            clearTick = current.clearTick + 1,
                            editTick = current.editTick + 1
                        )
                    )
                }
                val promotedRaw = editableRaw.dropLast(1)
                val nextTokens = promotedRaw.mapIndexed { index, ch ->
                    val token = current.tokens.getOrNull(index)
                    when {
                        token == null -> RawGlyph(nextId(), ch)
                        token.ch == ch -> token
                        else -> token.copy(ch = ch) // Rounding can carry into a surviving digit.
                    }
                }
                return@update recompute(
                    current.copy(
                        tokens = nextTokens,
                        resultPrefix = null,
                        previousExpression = null,
                        previewOutcome = EvalOutcome.Empty,
                        justEvaluated = false,
                        lastRoundedFlag = false,
                        editTick = current.editTick + 1
                    )
                )
            }
            recompute(
                current.copy(
                    tokens = current.tokens.dropLast(1),
                    lastRoundedFlag = false,
                    editTick = current.editTick + 1
                )
            )
        }
    }

    fun onClear() {
        lastRepeatOp = null
        lastResultValue = null
        _state.update { current ->
            if (current.tokens.isEmpty() && current.previousExpression == null && current.previewOutcome is EvalOutcome.Empty) {
                return@update current
            }
            recompute(
                current.copy(
                    tokens = emptyList(),
                    previousExpression = null,
                    previewOutcome = EvalOutcome.Empty,
                    justEvaluated = false,
                    lastRoundedFlag = false,
                    clearTick = current.clearTick + 1,
                    editTick = current.editTick + 1
                )
            )
        }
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
                commitValue(exprLabel, nextOutcome, repeat, s.saveHistory)
            } else if (nextOutcome is EvalOutcome.Error) {
                _state.update { it.copy(previewOutcome = nextOutcome) }
            }
            return
        }

        val raw = current.rawExpression
        if (raw.isEmpty()) return
        val complete = current.formattedExpression.trimEnd {
            it == ' ' || it == '(' || it == s.decimalSeparator.char || ExpressionEngine.isOperator(it)
        }
        val formattedExpr = complete + ")".repeat(ExpressionEngine.countUnclosedParens(complete))
        val (outcome, extractedRepeat) = ExpressionEngine.evaluateForCommit(
            expression = raw,
            separator = s.decimalSeparator,
            grouping = s.thousandsGrouping,
            rounding = s.roundingOption
        )
        when (outcome) {
            is EvalOutcome.Value -> commitValue(formattedExpr, outcome, extractedRepeat, s.saveHistory)
            is EvalOutcome.Error -> _state.update { it.copy(previewOutcome = outcome) }
            EvalOutcome.Empty -> Unit
        }
    }

    private fun commitValue(
        expressionLabel: String,
        outcome: EvalOutcome.Value,
        repeatOp: RepeatOperation?,
        saveHistory: Boolean
    ) {
        val rawResult = ExpressionEngine.formatRawValueForInput(outcome.value)
        val resultTokens = rawResult.map { RawGlyph(nextId(), it) }
        lastRepeatOp = repeatOp
        lastResultValue = outcome.value

        _state.update { current ->
            val s = current.settings
            val label = ExpressionEngine.compactHistory(expressionLabel, s.decimalSeparator, s.roundingOption)
            val updated = current.copy(
                tokens = resultTokens,
                resultPrefix = ResultPrefix(outcome.value, resultTokens.size, resultTokens.last().id),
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
                timestamp = System.currentTimeMillis()
            )
            val newHistory = (listOf(entry) + _state.value.history).take(SettingsStore.MAX_HISTORY_ITEMS)
            _state.update { it.copy(history = newHistory) }
            viewModelScope.launch { store.saveHistory(newHistory) }
        }
    }

    fun onRestoreHistory(entry: HistoryEntry, useResultOnly: Boolean) {
        val source = if (useResultOnly) entry.result else entry.expression
        val cleaned = ExpressionEngine.rawFromDisplay(source) ?: return
        val tokens = cleaned.map { RawGlyph(nextId(), it) }
        val restored = if (useResultOnly) {
            val value = cleaned.replace(ExpressionEngine.OP_SUB, '-').toBigDecimalOrNull() ?: return
            if (value.abs() > BigDecimal("1E100")) return
            ResultPrefix(value, tokens.size, tokens.last().id, entry.isRounded)
        } else null
        lastRepeatOp = null
        lastResultValue = null
        _state.update { current ->
            recompute(
                current.copy(
                    tokens = tokens,
                    resultPrefix = restored,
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
        viewModelScope.launch { store.saveHistory(next) }
    }

    fun onClearHistory() {
        _state.update { it.copy(history = emptyList()) }
        viewModelScope.launch { store.saveHistory(emptyList()) }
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

    private fun fetchReleases(updateCheckStatus: Boolean) {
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
        viewModelScope.launch {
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
                            releasesState = ReleaseFeedState.Loaded(result.releases),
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
        return state.copy(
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
