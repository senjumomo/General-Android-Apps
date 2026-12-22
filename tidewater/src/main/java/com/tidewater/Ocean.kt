package com.tidewater

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A repeating patch of sea: whole numbers of waves across [tile] metres, so it tiles without a seam.
 * Each wave's speed follows deep-water dispersion, w = sqrt(g k).
 */
class Swell(val tile: Float, val count: Int, lo: Double, hi: Double, wind: Double, spread: Double, steep: Double, rnd: Random32) {
    private val waves = ArrayList<DoubleArray>() // kx, kz, amplitude, speed, phase

    /** Mean squared slope and largest possible height, which the water shader needs for distant glitter and foam. */
    val slope: Float
    val height: Float

    init {
        val seen = HashSet<Pair<Int, Int>>()
        var tries = 0
        while (waves.size < count && tries++ < 4000) {
            val m = lo * (hi / lo).pow((waves.size + rnd.next()) / count)
            val a = wind + (rnd.next() + rnd.next() + rnd.next() - 1.5) * spread
            val x = (cos(a) * m).roundToInt()
            val z = (sin(a) * m).roundToInt()
            if ((x == 0 && z == 0) || !seen.add(x to z)) continue
            val kx = x * TAU / tile
            val kz = z * TAU / tile
            val k = hypot(kx, kz)
            val amp = steep * (.7 + .6 * rnd.next()) / k * (lo / hypot(x.toDouble(), z.toDouble())).pow(.22)
            waves += doubleArrayOf(kx, kz, amp, sqrt(9.81 * k + .000074 * k * k * k), rnd.next() * TAU)
        }
        slope = waves.sumOf { (it[2] * hypot(it[0], it[1])).pow(2) / 4 }.toFloat()
        height = waves.sumOf { it[2] }.toFloat()
    }

    /** Fills [out] with one vec4 per wave: kx, kz, amplitude, phase at [time]. */
    fun pack(out: FloatArray, time: Double, amount: Float) = waves.forEachIndexed { i, w ->
        out[i * 4] = w[0].toFloat()
        out[i * 4 + 1] = w[1].toFloat()
        out[i * 4 + 2] = (w[2] * amount).toFloat()
        out[i * 4 + 3] = ((w[3] * time + w[4]) % TAU).toFloat()
    }
}

/** The web page's random numbers, so both versions get the same sea. */
class Random32(private var seed: Int) {
    fun next(): Double {
        seed += 0x6D2B79F5
        var t = (seed xor (seed ushr 15)) * (1 or seed)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296.0
    }
}

const val TAU = 2 * PI
