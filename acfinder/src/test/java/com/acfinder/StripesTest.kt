package com.acfinder

import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A camera that reads its rows one by one, watching a remote. Rows are lit unevenly and noisily. */
class FakeCamera(
    private val rows: Int = 1080,
    private val periodUs: Double = 33_333.0,
    private val readoutUs: Double = 22_000.0,
    private val exposureUs: Double = 100.0,
    private val peak: Double = 170.0,
    seed: Long = 1,
) {
    private val random = Random(seed)

    /** Frames from 0.4 s before each press to 0.6 s after it; presses fall at random moments. */
    fun film(signals: List<IntArray>): List<Strip> {
        val onAt = mutableListOf<DoubleArray>()
        var t = 500_000.0
        for (signal in signals) {
            signal.forEachIndexed { i, us -> if (i % 2 == 0) onAt += doubleArrayOf(t, t + us); t += us }
            t += 600_000 + random.nextInt(200_000)
        }
        var from = 0
        return List((t / periodUs).toInt()) { f ->
            val start = f * periodUs
            Strip(start.toLong(), IntArray(rows) { r ->
                val a = start + r * readoutUs / rows
                val b = a + exposureUs
                while (from < onAt.size && onAt[from][1] < a) from++
                var lit = 0.0
                var i = from
                while (i < onAt.size && onAt[i][0] < b) { lit += minOf(b, onAt[i][1]) - maxOf(a, onAt[i][0]); i++ }
                val spot = exp(-((r - rows * 0.45) / (rows * 0.4)).let { it * it })
                (12 + peak * spot * lit / exposureUs + random.nextGaussian() * 3).toInt().coerceIn(0, 255)
            })
        }
    }
}

@RunWith(RobolectricTestRunner::class) // for Android's JSON parser
@Config(sdk = [34])
class StripesTest {
    private val codes = parseCodes(File("src/main/assets/codes.json").readText())

    private fun cut(film: List<Strip>) = PressCutter().let { c -> film.mapNotNull(c::add) }

    private fun assertSame(expected: IntArray, got: IntArray?, within: Int = 130) {
        assertNotNull("no signal", got)
        val real = if (expected.size % 2 == 0) expected.copyOf(expected.size - 1) else expected
        assertEquals("pulses and gaps", real.size, got!!.size)
        real.indices.forEach { assertTrue("#$it is ${got[it]}, should be ${real[it]}", abs(real[it] - got[it]) <= within) }
    }

    @Test fun findsEveryPress() = assertEquals(12, cut(FakeCamera().film(List(12) { codes[0].on })).size)

    @Test fun rebuildsEveryLikelySignal() {
        for (code in codes.filter { it.likely && it.round == 1 }.distinctBy { it.on.size }) {
            val result = stitch(cut(FakeCamera(seed = code.id.hashCode().toLong()).film(List(24) { code.on })))
            println("${code.id}: ${code.on.size} long, ${code.on.sum() / 1000} ms, used ${result.used}/${result.presses}, seen ${result.seen}, match ${result.match}, row ${result.rowUs}")
            println("REBUILT ${code.id} ${code.on.joinToString(",")} ${result.pattern?.joinToString(",")}")
            assertSame(code.on, result.pattern)
            assertEquals(22_000.0 / 1080, result.rowUs, 0.1)
        }
    }

    @Test fun copesWithOtherCameras() {
        val signal = codes[0].on
        fun stitch(presses: List<List<Strip>>) = com.acfinder.stitch(presses).also { println("used ${it.used}/${it.presses}, seen ${it.seen}, match ${it.match}, row ${it.rowUs}") }
        assertSame(signal, stitch(cut(FakeCamera(rows = 720, readoutUs = 30_000.0, seed = 5).film(List(16) { signal }))).pattern)
        assertSame(signal, stitch(cut(FakeCamera(rows = 720, periodUs = 16_667.0, readoutUs = 12_000.0, seed = 6).film(List(24) { signal }))).pattern)
        assertSame(signal, stitch(cut(FakeCamera(peak = 60.0, exposureUs = 200.0, seed = 7).film(List(24) { signal }))).pattern)
    }

    @Test fun ignoresStrayPresses() {
        val film = FakeCamera(seed = 8).film(List(24) { if (it % 6 == 2) codes[20].on else codes[0].on })
        assertSame(codes[0].on, stitch(cut(film)).pattern)
    }

    @Test fun asksForMoreInsteadOfGuessing() {
        val few = stitch(cut(FakeCamera(seed = 9).film(List(3) { codes[0].on })))
        assertNull(few.pattern)
        assertTrue(few.seen < 1f)
        // All presses different: nothing should come out.
        assertNull(stitch(cut(FakeCamera(seed = 10).film(codes.take(15).map { it.on }))).pattern)
        assertNull(stitch(emptyList()).pattern)
    }

    @Test fun aSteadyLampIsNoPress() {
        val film = List(120) { f -> Strip(f * 33_333L, IntArray(720) { if (f > 20) 200 else 10 }) }
        assertEquals(0, cut(film).size)
    }
}
