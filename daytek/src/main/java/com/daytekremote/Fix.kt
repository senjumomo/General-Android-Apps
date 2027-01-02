package com.daytekremote

/**
 * One bit to flip in every signal. Turning the AC on with the app switched its display
 * to °F, and with its own remote back to °C, so the signal must carry the unit, but no
 * published description of the format says where. The app tries the likely bits in turn.
 * [at] is the byte's place in the signal; its complement comes just before it.
 */
data class Fix(val at: Int, val mask: Int) {
    val id get() = "$at-%02X".format(mask)

    companion object {
        /** Unused option bits first, then the key byte's spare ones, the closing byte, and bits with a known use. */
        val ALL = listOf(
            3 to 0x40, 3 to 0x80, 3 to 0x02, 3 to 0x04,
            5 to 0x80, 5 to 0x40, 5 to 0x20,
            11 to 0x80, 11 to 0x40, 11 to 0x20, 11 to 0x10, 11 to 0x08, 11 to 0x04, 11 to 0x02, 11 to 0x01,
            3 to 0x01, 7 to 0x10, 9 to 0x10,
        ).map { (at, mask) -> Fix(at, mask) }

        fun of(id: String?) = ALL.firstOrNull { it.id == id }
    }
}
