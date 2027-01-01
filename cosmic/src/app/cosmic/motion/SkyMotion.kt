package app.cosmic.motion

import app.cosmic.core.DockStyle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import app.cosmic.core.CosmicStore
import java.time.LocalTime
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.Serializable

/** The moving parts of one theme's first page. */
interface Act {
    val springs: List<Spring>
}

/** How lively everything is. */
@Serializable
enum class Movement {
    FULL,

    /** Slower, and with less travelling. */
    CALM,

    /** Things are at once where they are going. */
    STILL,
    ;

    companion object {
        /** What was chosen, unless the phone is set to remove animations. */
        fun of(context: Context): Movement {
            val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            return if (scale == 0f) STILL else CosmicStore.get(context).state.value.movement
        }
    }
}

/**
 * What moves a living wallpaper. It drifts while the home screen is being used and coasts to a stop a few
 * seconds after the last touch, so a phone lying on the table draws nothing and costs no battery.
 */
@Stable
class SkyMotion(private val context: Context) {
    /** Seconds of drifting so far. */
    var time by mutableFloatStateOf(12f)
        private set

    /** The page being looked at, with fractions while swiping. */
    var page by mutableFloatStateOf(0f)

    /** Whether the screen shows two pages side by side. */
    var twoPages by mutableStateOf(false)

    /** 1 is home. More is closer in, less is further out. */
    var zoom by mutableFloatStateOf(1f)
        private set

    /** How far the whole home screen has stepped back, from 0 to 1, and where it stands then: its size and how far up. */
    var back = 0f
        set(value) {
            field = value
            rezoom()
            poke(0.4f)
        }

    /** How far the app drawer is open, from 0 to 1. The sky comes closer behind it. */
    var near = 0f
        set(value) {
            val next = value.coerceIn(0f, 1f)
            if (next == field) return
            field = next
            rezoom()
            poke(0.1f)
        }
    var backSize = 0.56f
    var backLift = 0.152f

    /** How far up everything is, as a share of the screen's height. */
    val lift get() = back * backLift

    private fun rezoom() {
        zoom = arriving.x * (1 + (backSize - 1) * back) * (1 + 0.12f * near)
    }

    /** The time of day, from 0 to 24. */
    var hour by mutableFloatStateOf(12f)

    /** How full the battery is while it charges, from 0 to 1, and 0 when it doesn't. */
    var charge by mutableFloatStateOf(0f)

    /** Turned by fingers, on top of what [time] turns. */
    var push by mutableFloatStateOf(0f)
        private set

    /** Changes with every step. Whoever draws something that rests on a [Spring] reads it. */
    var frame by mutableIntStateOf(0)
        private set

    /** Where a dock that rolls has been turned to. It moves by itself, see [app.cosmic.home.DockLayout]. */
    val dock = Ring(1)

    /** The dock it was turned in last. */
    var rolling: DockStyle? = null

    /** How far something has fallen into the middle of the sky, from 0 to 1. */
    var pull by mutableFloatStateOf(0f)

    private val arriving = Spring(1f, 60f, 0.95f)
    private val acts = mutableMapOf<Class<*>, Act>()

    /** What a theme has that moves. It stays as it was left while other themes are visited. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Act> act(type: Class<T>, make: () -> T): T = acts.getOrPut(type) {
        make().also { act -> act.springs.forEach { it.moves = movement != Movement.STILL } }
    } as T

    private val springs get() = acts.values.flatMap { it.springs }

    /** Whether something has come over the home screen, such as the notifications. Nobody sees it drift then. */
    var covered = false

    private var energy = 0f
    private var movement = Movement.FULL
    private var resting = false
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun poke(strength: Float = 1f) {
        energy = maxOf(energy, strength)
        frame++
        wake.trySend(Unit)
    }

    /** A finger has turned something by [stops], which turns the sky a little as well. */
    fun turned(stops: Float) {
        if (movement == Movement.FULL) push += stops * 0.16f
        poke()
    }

    /** Comes in from closer or further away. */
    fun arrive(from: Float) {
        if (movement == Movement.STILL) return
        arriving.set(if (movement == Movement.CALM) 1 + (from - 1) * 0.3f else from)
        arriving.go(1f)
        rezoom()
        poke(1.6f)
    }

    /** What may have changed while the home screen was away. */
    fun refresh() {
        movement = Movement.of(context)
        val state = CosmicStore.get(context).state.value
        resting = state.restInSaver && context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        (springs + dock).forEach { it.moves = movement != Movement.STILL }
        val now = LocalTime.now()
        hour = now.hour + now.minute / 60f
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val level = (battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) / 100f
        charge = if (plugged) level else 0f
    }

    /** Runs for as long as the home screen is in front. */
    suspend fun run() {
        poke()
        while (true) {
            var busy = false
            if (energy < REST && springs.none { it.held }) {
                energy = 0f
                wake.receive()
            }
            var last = withFrameNanos { it }
            while (busy || energy >= REST) {
                withFrameNanos { now ->
                    val seconds = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    // Drifting alone looks the same with half as many pictures.
                    if (!busy && seconds < 0.03f) return@withFrameNanos
                    last = now
                    val drift = if (movement == Movement.STILL || resting) 0f else if (movement == Movement.CALM) 0.4f else 1f
                    if (!covered) time += seconds * minOf(energy, 1.6f) * drift
                    energy *= 1f - seconds * (if (drift == 0f) 4f else FADE)
                    busy = arriving.step(seconds)
                    rezoom()
                    springs.forEach { busy = it.step(seconds) || busy }
                    if (busy) frame++
                }
            }
        }
    }

    private companion object {
        /** Share of its speed a sky loses each second, and the speed at which it stops. */
        const val FADE = 0.3f
        const val REST = 0.05f
    }
}
