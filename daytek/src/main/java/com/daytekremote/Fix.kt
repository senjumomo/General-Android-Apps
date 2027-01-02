package com.daytekremote

/**
 * Bits to flip in one byte of every signal. Turning the AC on with the app switches its
 * display to °F, and with its own remote back to °C, so the signal must carry the unit,
 * but no published description of the format says where. The app searches for it.
 * [at] is the byte's place in the signal; its complement comes just before it.
 */
data class Fix(val at: Int, val mask: Int) {
    val id get() = "$at-%02X".format(mask)

    companion object {
        /** Tried one by one on the real AC on 2 January 2027: all of them showed °F. */
        val FAILED = listOf(0x40, 0x80, 0x02, 0x04, 0x01).map { Fix(3, it) } + listOf(0x80, 0x40, 0x20).map { Fix(5, it) } +
            (0..7).map { Fix(11, 1 shl it) } + Fix(7, 0x10) + Fix(9, 0x10)

        /**
         * What the search sends, likeliest first: the closing byte, which names the remote's
         * model; the option bits with no known use; fan, swing and sleep bits, never power;
         * the timer byte's flags; and every key code.
         */
        val SEARCH = (
            (1..255).map { Fix(11, it) } +
                masksWithin(0xC7).map { Fix(3, it) } +
                masksWithin(0xFC).map { Fix(7, it) } +
                masksWithin(0xE0).map { Fix(1, it) } +
                (1..255).map { Fix(5, it) }
            ) - FAILED.toSet()

        private fun masksWithin(bits: Int) = (1..255).filter { it and bits.inv() == 0 }

        fun of(id: String?): Fix? {
            val (at, mask) = Regex("(1|3|5|7|9|11)-([0-9A-F]{2})").matchEntire(id ?: return null)?.destructured ?: return null
            return Fix(at.toInt(), mask.toInt(16))
        }
    }
}
