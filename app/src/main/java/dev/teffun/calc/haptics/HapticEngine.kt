package dev.teffun.calc.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.data.HapticStyle

enum class HapticRole {
    DIGIT,
    UTILITY,
    OPERATOR,
    EQUALS,
    DELETE,
    CLEAR,
    CONTROL
}

data class HapticCapabilities(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
    val supportsPrimitives: Boolean,
    val systemTouchFeedbackEnabled: Boolean
)

class HapticEngine(private val context: Context) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val supportsTick: Boolean by lazy { checkPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK) }
    private val supportsClick: Boolean by lazy { checkPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK) }
    private val supportsThud: Boolean by lazy { checkPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD) }
    private val supportsLowTick: Boolean by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            checkPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        } else {
            false
        }
    }

    fun inspectCapabilities(): HapticCapabilities {
        val vib = vibrator
        val sysEnabled = runCatching {
            @Suppress("DEPRECATION")
            Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1
        }.getOrDefault(true)
        return HapticCapabilities(
            hasVibrator = vib?.hasVibrator() == true,
            hasAmplitudeControl = vib?.hasAmplitudeControl() == true,
            supportsPrimitives = supportsTick || supportsClick || supportsThud || supportsLowTick,
            systemTouchFeedbackEnabled = sysEnabled
        )
    }

    fun trigger(view: View?, settings: CalcSettings, role: HapticRole) {
        if (!shouldTrigger(settings.hapticScope, role)) return
        val scaledStrength = strengthForRole(settings.hapticStrength, role)
        val effectiveStyle = styleForRole(settings.hapticStyle, role)
        play(view, effectiveStyle, scaledStrength, settings.bypassTouchSetting, settings.hapticChannel)
    }

    fun preview(
        view: View?,
        style: HapticStyle,
        strength: Float,
        bypassTouchSetting: Boolean,
        channel: HapticChannel
    ) {
        play(view, style, strength.coerceIn(0.25f, 1.0f), bypassTouchSetting, channel)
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

    private fun styleForRole(base: HapticStyle, role: HapticRole): HapticStyle = when (role) {
        HapticRole.EQUALS -> when (base) {
            HapticStyle.TICK -> HapticStyle.CRISP
            HapticStyle.CRISP -> HapticStyle.THUMP
            HapticStyle.THUMP -> HapticStyle.THUMP
            HapticStyle.DEEP -> HapticStyle.DEEP
        }
        HapticRole.CLEAR -> when (base) {
            HapticStyle.TICK -> HapticStyle.CRISP
            else -> base
        }
        HapticRole.CONTROL -> HapticStyle.TICK
        else -> base
    }

    private fun play(
        view: View?,
        style: HapticStyle,
        strength: Float,
        bypassTouchSetting: Boolean,
        channel: HapticChannel
    ) {
        if (!bypassTouchSetting || channel == HapticChannel.SYSTEM) {
            performSystemHaptic(view, style)
            return
        }

        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = buildCrispEffect(vib, style, strength)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    if (channel == HapticChannel.AUTO) {
                        // Matches direct Vibrator.vibrate(effect) pattern used by Telegram clients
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
        }
    }

    private fun buildCrispEffect(vib: Vibrator, style: HapticStyle, strength: Float): VibrationEffect {
        // Primary path: single hardware-tuned linear motor primitive (zero buzz, instant brake)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val primitive = when (style) {
                HapticStyle.TICK -> if (supportsTick) VibrationEffect.Composition.PRIMITIVE_TICK else null
                HapticStyle.CRISP -> if (supportsClick) VibrationEffect.Composition.PRIMITIVE_CLICK else null
                HapticStyle.THUMP -> if (supportsThud) VibrationEffect.Composition.PRIMITIVE_THUD
                    else if (supportsClick) VibrationEffect.Composition.PRIMITIVE_CLICK else null
                HapticStyle.DEEP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsLowTick) {
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                } else if (supportsThud) {
                    VibrationEffect.Composition.PRIMITIVE_THUD
                } else {
                    null
                }
            }
            if (primitive != null) {
                return VibrationEffect.startComposition()
                    .addPrimitive(primitive, strength)
                    .compose()
            }
        }

        // Secondary path: predefined crisp OS effects (API 29+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val predefined = when (style) {
                HapticStyle.TICK -> VibrationEffect.EFFECT_TICK
                HapticStyle.CRISP -> VibrationEffect.EFFECT_CLICK
                HapticStyle.THUMP, HapticStyle.DEEP -> VibrationEffect.EFFECT_HEAVY_CLICK
            }
            return VibrationEffect.createPredefined(predefined)
        }

        // Fallback: ultra-short rigid waveform impulse (3–8 ms, never a buzzy 40–50 ms pulse)
        val durationMs = when (style) {
            HapticStyle.TICK -> 2L
            HapticStyle.CRISP -> 4L
            HapticStyle.THUMP -> 6L
            HapticStyle.DEEP -> 8L
        }
        return if (vib.hasAmplitudeControl()) {
            val amplitude = (strength * 255f).toInt().coerceIn(45, 255)
            VibrationEffect.createWaveform(longArrayOf(durationMs), intArrayOf(amplitude), -1)
        } else {
            VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
        }
    }

    private fun performSystemHaptic(view: View?, style: HapticStyle) {
        if (view == null) return
        val constant = when (style) {
            HapticStyle.TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticStyle.CRISP -> HapticFeedbackConstants.KEYBOARD_TAP
            HapticStyle.THUMP -> HapticFeedbackConstants.CONFIRM
            HapticStyle.DEEP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_END
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
        }
        view.performHapticFeedback(constant)
    }

    private fun checkPrimitive(primitiveId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching { vibrator?.areAllPrimitivesSupported(primitiveId) == true }.getOrDefault(false)
    }
}
