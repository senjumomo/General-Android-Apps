package com.acfinder

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Behaves as Huawei's hidden IR reader is described to: a signal is ready after a few polls. */
class StandInReader {
    fun deviceInit() = true
    fun startLearning() = starts.also { log += "start" }
    fun stopLearning() = true.also { log += "stop" }
    fun getLearningStatus() = ++polls >= readyAfter
    fun readIRFrequency() = 38_000
    fun readIRCode() = signal

    companion object {
        @JvmStatic fun getDefault() = StandInReader()
        val signal = IntArray(227) { 500 + it }
        val log = mutableListOf<String>()
        var polls = 0
        var readyAfter = 3
        var starts = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhoneIrReaderTest {
    private val reader = PhoneIrReader(RuntimeEnvironment.getApplication(), listOf("no.such.Reader", StandInReader::class.java.name))

    @Before fun reset() = with(StandInReader) { log.clear(); polls = 0; readyAfter = 3; starts = true }

    @Test fun capturesASignalAndStopsListening() = runBlocking {
        assertTrue(reader.report, reader.available)
        val got = reader.read(5_000) as ReadResult.Got
        assertEquals(38_000, got.recording.hz)
        assertArrayEquals(StandInReader.signal, got.recording.pattern)
        assertArrayEquals(StandInReader.signal, Recording.decode(got.recording.encode())!!.pattern)
        assertEquals(listOf("start", "stop"), StandInReader.log)
    }

    @Test fun givesUpWhenNoKeyIsPressed() = runBlocking {
        StandInReader.readyAfter = Int.MAX_VALUE
        assertEquals(ReadResult.Nothing, reader.read(600))
        assertEquals(listOf("start", "stop"), StandInReader.log)
    }

    @Test fun saysWhyWhenTheReaderWillNotStart() = runBlocking {
        StandInReader.starts = false
        assertTrue(reader.read(600) is ReadResult.Failed)
        assertTrue(reader.report, reader.report.contains("startLearning"))
    }
}
