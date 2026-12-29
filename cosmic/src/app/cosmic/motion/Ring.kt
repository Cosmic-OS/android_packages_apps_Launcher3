package app.cosmic.motion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Something that moves like a spring and can be held by a finger. Whoever draws it calls [step] for each frame. */
open class Spring(start: Float, private val stiffness: Float, private val damping: Float) {
    var x = start
    var to = start
        protected set
    protected var speed = 0f
    var held = false

    /** Off for people who have turned movement off: everything is at its place at once. */
    var moves = true

    fun go(to: Float, speed: Float = this.speed) {
        this.to = to
        this.speed = speed
        if (!moves) set(to)
    }

    fun set(x: Float) {
        this.x = x
        to = x
        speed = 0f
    }

    /** Moves by [dt] seconds. False once it stands still. */
    open fun step(dt: Float): Boolean {
        if (held) return true
        if (abs(x - to) < 0.0004f && abs(speed) < 0.004f) {
            x = to
            speed = 0f
            return false
        }
        val h = dt / STEPS
        repeat(STEPS) {
            speed += ((to - x) * stiffness - speed * 2 * damping * sqrt(stiffness)) * h
            x += speed * h
        }
        return true
    }

    private companion object {
        const val STEPS = 4
    }
}

/**
 * A ring with [count] stops. [x] counts the stops turned and it settles on one, with a [click] at each.
 * One that [ends] doesn't go round.
 */
class Ring(var count: Int, start: Float = 0f, private val ends: Boolean = false) : Spring(start, 200f, 0.8f) {
    private var was = start.roundToInt()
    var click: ((Int) -> Unit)? = null

    val front: Int get() = Math.floorMod(x.roundToInt(), count)

    /** How many stops [index] is from the front, the short way round. */
    fun away(index: Int): Float {
        if (ends) return index - x
        val distance = floorMod(index - x, count.toFloat())
        return if (distance > count / 2f) distance - count else distance
    }

    /** Follows a finger, with a pull at the ends. */
    fun drag(by: Float) {
        val next = x + by
        x += if (ends && (next < 0 || next > count - 1)) by * 0.3f else by
        to = x
    }

    /** Lets go at [speed] stops a second. [settle] may choose another stop to rest on. */
    fun release(speed: Float, settle: (Int) -> Int = { it }) {
        held = false
        val most = max(3f, count / 2f)
        val target = settle((x + (speed * 0.22f).coerceIn(-most, most)).roundToInt())
        go((if (ends) target.coerceIn(0, count - 1) else target).toFloat(), speed)
    }

    fun bring(index: Int) = go((x + away(index)).roundToInt().toFloat())

    override fun step(dt: Float): Boolean {
        val busy = super.step(dt)
        val now = x.roundToInt()
        if (now != was) {
            was = now
            click?.invoke(front)
        }
        return busy
    }
}

fun floorMod(a: Float, n: Float): Float = ((a % n) + n) % n

/** How fast a finger turns a ring, from its last few moves. */
class TurnSpeed {
    private var last = 0L
    var value = 0f
        private set

    fun start(time: Long) {
        last = time
        value = 0f
    }

    fun add(by: Float, time: Long) {
        value += (by / max(0.004f, (time - last) / 1000f) - value) * 0.4f
        last = time
    }

    /** Nothing if the finger rested before it was lifted. */
    fun end(time: Long): Float = if (time - last > 80) 0f else value
}
