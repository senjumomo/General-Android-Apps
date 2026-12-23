package com.blackfile.data

/** A reader's standing, earned by opening files. */
data class Clearance(val level: Int, val read: Int, val from: Int, val next: Int?) {
    /** How far along from this level to the next, from 0 to 1. */
    val progress get() = if (next == null) 1f else (read - from) / (next - from).toFloat()

    companion object {
        private val steps = listOf(0, 5, 15, 40, 100, 250, 500)

        fun of(read: Int): Clearance {
            val i = steps.indexOfLast { read >= it }.coerceAtLeast(0)
            return Clearance(i + 1, read, steps[i], steps.getOrNull(i + 1))
        }
    }
}
