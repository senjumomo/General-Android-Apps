package com.bestiary.ui

import com.bestiary.model.Bestiary
import com.bestiary.model.Entity
import com.bestiary.model.Look
import com.bestiary.model.Reference
import com.bestiary.model.References
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/*
 * The geometry of the scale dive, kept apart from drawing so it can be tested.
 *
 * Every object sits on one logarithmic spiral: its distance from the spiral's centre is
 * proportional to its own size, and its angle grows with the log of its size. Zooming out by any
 * factor looks the same as zooming out by any other: what you are looking at shrinks and swings
 * toward the centre while the next larger thing swings in from the edge.
 *
 * The dive moves between stops, one per object. Position s is a stop index (fractions lie between
 * stops). The view's width and the camera's turn are smooth curves through the stops, so a swipe
 * always lands with one object centred and framed, and the camera never jumps.
 */

internal class ScaleItem(val name: String, val diameter: Double, val entity: Entity?, val ref: Reference?) {
    val logD = log10(diameter)

    /** Some things look larger than their size: a black hole's disc reaches well past its horizon. */
    val reach: Float = when (entity?.look) {
        Look.BlackHole, Look.Quasar -> 3.2f
        Look.DisklessBlackHole, Look.Wormhole -> 2.0f
        else -> 1f
    }
    val logReach = logD + log10(reach.toDouble())

    /** Extra turn that keeps this item clear of others near its size. */
    var fan = 0.0
    val angle get() = TURN * logReach + fan
}

/** Radians the spiral turns per tenfold step in size. */
internal const val TURN = 1.45

/** Distance of an object's centre from the spiral's centre, in units of its visible radius. */
internal const val SPREAD = 2.5f

/** log10 of (an object's visible diameter / view width) when it is the stop we rest on. */
internal const val HOLD = -0.42

internal object Dive {
    val items: List<ScaleItem> by lazy {
        val list = (Bestiary.all.filter { it.inScale }.map { ScaleItem(it.name, it.diameterM, it, null) } +
            References.ladder.map { ScaleItem(it.name, it.diameterM, null, it) })
            .sortedBy { it.logReach }
        // Things of nearly the same size would sit on top of each other. Turn each one, in order,
        // to the first angle at which it clears everything already placed near its size.
        val turns = doubleArrayOf(0.0, 0.9, -0.9, 1.8, -1.8, 2.7, -2.7)
        list.forEachIndexed { i, item ->
            var best = 0.0
            var bestGap = Double.NEGATIVE_INFINITY
            for (f in turns) {
                item.fan = f
                var gap = Double.POSITIVE_INFINITY
                for (j in 0 until i) {
                    if (item.logReach - list[j].logReach < 1.2) gap = min(gap, clearance(item, list[j]))
                }
                if (gap > bestGap) {
                    best = f
                    bestGap = gap
                }
                if (gap >= 0.25) break
            }
            item.fan = best
        }
        list
    }

    val last: Int get() = items.size - 1

    /** View width (log10 metres) at each stop. */
    private val stopZ: DoubleArray by lazy { DoubleArray(items.size) { items[it].logReach - HOLD } }

    /**
     * The camera's turn at each stop, unwrapped so it always turns the short way to the next one:
     * across a wide gap in size it would otherwise spin round several times in a second.
     */
    private val stopCam: DoubleArray by lazy {
        val f = DoubleArray(items.size) { -TURN * items[it].logReach - items[it].fan - PI / 2 }
        for (i in 1 until f.size) {
            var d = f[i] - f[i - 1]
            d -= 2 * PI * (d / (2 * PI)).roundToInt()
            f[i] = f[i - 1] + d
        }
        f
    }
    private val zTangents by lazy { monotoneTangents(stopZ) }
    private val camTangents by lazy { monotoneTangents(stopCam) }

    val zMin: Double get() = stopZ.first()
    val zMax: Double get() = stopZ.last()

    fun stopZ(i: Int): Double = stopZ[i]

    /** View width, log10 metres, at position [s]. */
    fun zAt(s: Float): Double = hermite(stopZ, zTangents, s.toDouble())

    /** Camera turn at position [s]: the stop's object points straight up from the spiral's centre. */
    fun camAt(s: Float): Double = hermite(stopCam, camTangents, s.toDouble())

    /** The position whose view width is [z] (the view width only grows with s). */
    fun sAtZ(z: Double): Float {
        if (z <= zMin) return 0f
        if (z >= zMax) return last.toFloat()
        var lo = 0f
        var hi = last.toFloat()
        repeat(40) {
            val mid = (lo + hi) / 2
            if (zAt(mid) < z) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }

    /** Index of the stop for [e], or of you when there is none. */
    fun stopOf(e: Entity?): Int {
        val i = e?.let { f -> items.indexOfFirst { it.entity?.id == f.id } } ?: -1
        return if (i >= 0) i else home
    }

    val home: Int get() = items.indexOfFirst { it.ref?.name == References.human.name }.coerceAtLeast(0)

    /**
     * Where a swipe released at [s] with [velocity] (stops per second) comes to rest, having
     * started from stop [from]. A flick always moves at least one stop; a hard one coasts further.
     */
    fun flingTarget(s: Float, velocity: Float, from: Int): Int {
        var target = (s + velocity * 0.22f).roundToInt()
        if (abs(velocity) > 1.2f && target == from) target = from + sign(velocity).toInt()
        return target.coerceIn(0, last)
    }
}

/** Gap between two items' discs, in units of the smaller one's radius; negative when they overlap. Zoom doesn't change it. */
private fun clearance(a: ScaleItem, b: ScaleItem): Double {
    val ra = 1.0
    val rb = 10.0.pow(b.logReach - a.logReach)
    val ax = ra * SPREAD * cos(a.angle)
    val ay = ra * SPREAD * sin(a.angle)
    val bx = rb * SPREAD * cos(b.angle)
    val by = rb * SPREAD * sin(b.angle)
    return (hypot(ax - bx, ay - by) - ra - rb) / min(ra, rb)
}

/** Tangents for a cubic through [y] that never overshoots between points (Fritsch–Carlson). */
private fun monotoneTangents(y: DoubleArray): DoubleArray {
    val n = y.size
    val m = DoubleArray(n)
    if (n < 2) return m
    for (i in 0 until n) {
        val d0 = if (i > 0) y[i] - y[i - 1] else y[1] - y[0]
        val d1 = if (i < n - 1) y[i + 1] - y[i] else y[n - 1] - y[n - 2]
        m[i] = if (d0 * d1 <= 0) 0.0 else sign(d0) * min(min(abs(d0), abs(d1)) * 3, (abs(d0) + abs(d1)) / 2)
    }
    return m
}

private fun hermite(y: DoubleArray, m: DoubleArray, s: Double): Double {
    if (y.size == 1) return y[0]
    val x = s.coerceIn(0.0, (y.size - 1).toDouble())
    val i = floor(x).toInt().coerceAtMost(y.size - 2)
    val t = x - i
    val t2 = t * t
    val t3 = t2 * t
    return (2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * m[i + 1]
}
