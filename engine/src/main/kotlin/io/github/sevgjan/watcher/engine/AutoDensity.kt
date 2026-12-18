package io.github.sevgjan.watcher.engine

import android.content.Context
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What to do with the screen size when the app in front changes. Kept free of Android so it can be tested. */
sealed interface DensityStep {
    /** Switch to this dpi for the app in front. */
    data class Use(val dpi: Int) : DensityStep

    /** Put back the size the phone had before Watcher changed it. */
    data object Restore : DensityStep
}

/**
 * [front] is the app now in front (null: the home screen); [sizes] the dpi each chosen app gets; [applied]
 * the dpi Watcher set and hasn't undone, or null when the phone is at its own size.
 */
fun densityStep(front: String?, sizes: Map<String, Int>, applied: Int?): DensityStep? {
    val want = front?.let { sizes[it] }
    return when {
        want != null -> if (applied == want) null else DensityStep.Use(want)
        applied != null -> DensityStep.Restore
        else -> null
    }
}

/** "pkg=dpi" lines, as saved. Lines that don't parse are dropped. */
fun parseSizes(lines: Set<String>): Map<String, Int> =
    lines.mapNotNull { l -> l.substringAfterLast('=', "").toIntOrNull()?.let { l.substringBeforeLast('=') to it } }.toMap()

/**
 * A screen size per app: the screen changes to an app's size when it comes to the front and goes back when you
 * leave it. The button service tells it which app is in front; the change goes over the debug bridge, the same
 * `wm density` as the Small screen switch.
 */
object AutoDensity {
    /** The screen size apps built for taller phones need on the LP3. */
    const val SMALL_DPI = 300

    /** The sizes an app can have, largest first. */
    val SIZES = listOf(360, 330, 300, 270, 240)

    private val prefs get() = Watcher.context.getSharedPreferences("density", Context.MODE_PRIVATE)
    private val lock = Mutex()

    @Volatile private var front: String? = null

    /** The dpi each chosen app gets while it's in front. */
    var sizes: Map<String, Int>
        get() = parseSizes(prefs.getStringSet("sizes", emptySet()).orEmpty())
        private set(v) { prefs.edit().putStringSet("sizes", v.map { (p, d) -> "$p=$d" }.toSet()).apply() }

    /** Null puts the app back to the phone's normal size. */
    fun set(pkg: String, dpi: Int?) {
        sizes = if (dpi == null) sizes - pkg else sizes + (pkg to dpi)
        frontChanged(front)
    }

    /** The size after [dpi] in [SIZES], then back to none. */
    fun next(dpi: Int?): Int? = when (dpi) {
        null -> SIZES.first()
        SIZES.last() -> null
        else -> SIZES.getOrNull(SIZES.indexOf(dpi) + 1)
    }

    /** The dpi Watcher set and hasn't undone (0: none). Saved, so a restart of Watcher still restores it. */
    private var applied: Int?
        get() = prefs.getInt("applied", 0).takeIf { it > 0 }
        set(v) { prefs.edit().putInt("applied", v ?: 0).apply() }

    /** The override the phone had before Watcher changed it (0: none, the phone's own size). */
    private var restoreTo: Int?
        get() = prefs.getInt("restore_to", 0).takeIf { it > 0 }
        set(v) { prefs.edit().putInt("restore_to", v ?: 0).apply() }

    /** The app in front changed (null: the home screen). */
    fun frontChanged(pkg: String?) {
        front = pkg
        Watcher.scope.launch {
            // One change at a time, each for whatever is in front by the time it runs.
            lock.withLock {
                val step = densityStep(front, sizes, applied) ?: return@withLock
                if (Bridge.state.value != BridgeState.Ready) Bridge.connect()
                if (Bridge.state.value != BridgeState.Ready) return@withLock
                when (step) {
                    is DensityStep.Use -> {
                        // Remember a size set by hand, so leaving the app puts that back rather than the normal one.
                        if (applied == null) restoreTo = Bridge.density()?.override
                        if (Bridge.setDensity(step.dpi)) applied = step.dpi
                    }
                    DensityStep.Restore -> if (Bridge.setDensity(restoreTo)) {
                        applied = null
                        restoreTo = null
                    }
                }
            }
        }
    }
}
