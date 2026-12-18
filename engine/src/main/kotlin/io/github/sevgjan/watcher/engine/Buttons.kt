package io.github.sevgjan.watcher.engine

import android.content.Context
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.KeyEvent

/**
 * What the button service does. It's one accessibility service either way; Android runs it while either
 * of these is on.
 */
object Buttons {
    private val prefs get() = Watcher.context.getSharedPreferences("buttons", Context.MODE_PRIVATE)

    /** Double-press the side button for the last app. On by default, as it was the service's only job. */
    var doublePress: Boolean
        get() = prefs.getBoolean("double_press", true)
        set(on) { prefs.edit().putBoolean("double_press", on).apply() }

    /** A short tick for each step of the scroll wheel. */
    var wheelTicks: Boolean
        get() = prefs.getBoolean("wheel_ticks", false)
        set(on) { prefs.edit().putBoolean("wheel_ticks", on).apply() }

    /** How long each tick is. The LP3's motor has no strength control, so length is the only dial. */
    var tickMs: Int
        get() = prefs.getInt("tick_ms", TICK_LENGTHS.first()).takeIf { it in TICK_LENGTHS } ?: TICK_LENGTHS.first()
        set(ms) { prefs.edit().putInt("tick_ms", ms).apply() }

    /** Light, medium, strong. Under about 15 ms the LP3's motor barely spins up, so ticks go unfelt. */
    val TICK_LENGTHS = listOf(15, 25, 40)

    fun tickName(ms: Int) = when (ms) { 15 -> "Light"; 25 -> "Medium"; 40 -> "Strong"; else -> "$ms ms" }

    /** Whether the service should be running at all. */
    val serviceWanted get() = doublePress || wheelTicks || AutoDensity.sizes.isNotEmpty()
}

/**
 * The scroll wheel's key labels exist only on LightOS; resolved at runtime so other builds simply never match.
 * One wheel step is one key press, at most every 40 ms or so even when spun fast.
 */
object WheelKeys {
    private val cw by lazy { keyCode("WHEEL_CW") }
    private val ccw by lazy { keyCode("WHEEL_CCW") }

    fun isWheel(keyCode: Int) = keyCode == cw || keyCode == ccw

    private fun keyCode(label: String): Int =
        runCatching { KeyEvent.keyCodeFromString(label) }.getOrDefault(KeyEvent.KEYCODE_UNKNOWN)
            .takeIf { it != KeyEvent.KEYCODE_UNKNOWN } ?: Int.MIN_VALUE
}

/** Plays wheel ticks, no closer together than [minGapMs] so a burst of steps stays a row of clicks. */
class Ticker(private val minGapMs: Long = 20, private val now: () -> Long = SystemClock::uptimeMillis) {
    private var last = Long.MIN_VALUE / 2

    /** True when a tick should play now. */
    fun due(): Boolean {
        val t = now()
        if (t - last < minGapMs) return false
        last = t
        return true
    }
}

internal object WheelHaptics {
    private val ticker = Ticker()
    private val touch = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    fun tick(c: Context) {
        // Follows the phone's own "vibrate on touch" setting.
        if (Settings.System.getInt(c.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
        if (!ticker.due()) return
        val vibrator = c.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(Buttons.tickMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE), touch)
    }
}
