package com.bestiary.ui

import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** Human-friendly lengths, from femtometres to light-years. */
fun formatLength(m: Double): String {
    val ly = 9.4607e15
    val au = 1.496e11
    fun num(v: Double): String = when {
        v >= 100 -> String.format(Locale.US, "%,d", v.roundToLong())
        v >= 10 -> String.format(Locale.US, "%.0f", v)
        else -> String.format(Locale.US, "%.1f", v).removeSuffix(".0")
    }
    fun big(v: Double, unit: String): String = when {
        v >= 1e12 -> "${num(v / 1e12)} trillion $unit"
        v >= 1e9 -> "${num(v / 1e9)} billion $unit"
        v >= 1e6 -> "${num(v / 1e6)} million $unit"
        else -> "${num(v)} $unit"
    }
    return when {
        m >= ly * 0.5 -> big(m / ly, "light-years")
        m >= au * 0.5 -> big(m / au, "AU")
        m >= 1e3 -> big(m / 1e3, "km")
        m >= 1 -> "${num(m)} m"
        m >= 1e-2 -> "${num(m * 100)} cm"
        m >= 1e-3 -> "${num(m * 1e3)} mm"
        m >= 1e-6 -> "${num(m * 1e6)} µm"
        m >= 1e-9 -> "${num(m * 1e9)} nm"
        m >= 1e-12 -> "${num(m * 1e12)} pm"
        else -> "${num(m * 1e15)} fm"
    }
}

/** "about 3×", "about 1,200×", "about 10 billion×". */
fun formatRatio(r: Double): String {
    if (r < 10) return String.format(Locale.US, "%.1f", r).removeSuffix(".0")
    val e = log10(r)
    return when {
        e >= 12 -> "${sig(r / 1e12)} trillion"
        e >= 9 -> "${sig(r / 1e9)} billion"
        e >= 6 -> "${sig(r / 1e6)} million"
        else -> String.format(Locale.US, "%,d", sig2(r))
    }
}

private fun sig(v: Double) = if (v >= 100) String.format(Locale.US, "%,d", v.roundToLong()) else String.format(Locale.US, "%.0f", v)

private fun sig2(v: Double): Long {
    val mag = 10.0.pow(kotlin.math.floor(log10(v)) - 1)
    return ((v / mag).roundToLong() * mag).roundToLong()
}
