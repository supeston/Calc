package dev.teffun.calc.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope

enum class HapticRole {
    DIGIT,
    UTILITY,
    OPERATOR,
    EQUALS,
    DELETE,
    CLEAR,
    CONTROL
}

class HapticEngine(private val context: Context) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val supportsTick: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && checkPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK)
    }

    fun trigger(view: View?, settings: CalcSettings, role: HapticRole) {
        if (!shouldTrigger(settings.hapticScope, role)) return
        val scaledStrength = strengthForRole(settings.hapticStrength, role)
        playTick(view, scaledStrength, settings.bypassTouchSetting, settings.hapticChannel)
    }

    fun preview(
        view: View?,
        strength: Float,
        bypassTouchSetting: Boolean,
        channel: HapticChannel
    ) {
        playTick(view, strength.coerceIn(0.25f, 1.0f), bypassTouchSetting, channel)
    }

    private fun shouldTrigger(scope: HapticScope, role: HapticRole): Boolean = when (scope) {
        HapticScope.OFF -> false
        HapticScope.EQUALS_ONLY -> role == HapticRole.EQUALS
        HapticScope.OPERATORS -> role == HapticRole.OPERATOR || role == HapticRole.EQUALS || role == HapticRole.CLEAR
        HapticScope.ALL -> true
    }

    private fun strengthForRole(base: Float, role: HapticRole): Float {
        val clamped = base.coerceIn(0.25f, 1.0f)
        val multiplier = when (role) {
            HapticRole.DIGIT -> 0.84f
            HapticRole.CONTROL -> 0.80f
            HapticRole.UTILITY -> 0.90f
            HapticRole.DELETE -> 0.86f
            HapticRole.OPERATOR -> 0.98f
            HapticRole.CLEAR -> 1.0f
            HapticRole.EQUALS -> 1.08f
        }
        return (clamped * multiplier).coerceIn(0.22f, 1.0f)
    }

    private fun playTick(
        view: View?,
        strength: Float,
        bypassTouchSetting: Boolean,
        channel: HapticChannel
    ) {
        if (!bypassTouchSetting || channel == HapticChannel.SYSTEM) {
            performSystemTick(view)
            return
        }

        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = buildTickEffect(vib, strength)
        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    if (channel == HapticChannel.AUTO) {
                        vib.vibrate(effect)
                    } else {
                        val usage = when (channel) {
                            HapticChannel.MEDIA -> VibrationAttributes.USAGE_MEDIA
                            HapticChannel.HARDWARE -> VibrationAttributes.USAGE_HARDWARE_FEEDBACK
                            HapticChannel.ALARM -> VibrationAttributes.USAGE_ALARM
                            HapticChannel.AUTO, HapticChannel.SYSTEM -> VibrationAttributes.USAGE_UNKNOWN
                        }
                        val attrs = VibrationAttributes.Builder().setUsage(usage).build()
                        vib.vibrate(effect, attrs)
                    }
                }
                channel == HapticChannel.AUTO -> {
                    vib.vibrate(effect)
                }
                else -> {
                    val audioUsage = when (channel) {
                        HapticChannel.MEDIA -> AudioAttributes.USAGE_MEDIA
                        HapticChannel.ALARM -> AudioAttributes.USAGE_ALARM
                        HapticChannel.HARDWARE -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                        HapticChannel.AUTO, HapticChannel.SYSTEM -> AudioAttributes.USAGE_UNKNOWN
                    }
                    val attrs = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(audioUsage)
                        .build()
                    @Suppress("DEPRECATION")
                    vib.vibrate(effect, attrs)
                }
            }
        } catch (_: RuntimeException) {
        }
    }

    private fun buildTickEffect(vib: Vibrator, strength: Float): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsTick) {
            return VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, strength)
                .compose()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
        val durationMs = 2L
        return if (vib.hasAmplitudeControl()) {
            val amplitude = (strength * 255f).toInt().coerceIn(45, 255)
            VibrationEffect.createWaveform(longArrayOf(durationMs), intArrayOf(amplitude), -1)
        } else {
            VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
        }
    }

    private fun performSystemTick(view: View?) {
        if (view == null) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    private fun checkPrimitive(primitiveId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching { vibrator?.areAllPrimitivesSupported(primitiveId) == true }.getOrDefault(false)
    }
}
