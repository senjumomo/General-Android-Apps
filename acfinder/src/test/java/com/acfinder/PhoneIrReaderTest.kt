package com.acfinder

import android.os.Binder
import android.os.IBinder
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
    fun hasIrSelfLearning() = hardware
    fun deviceInit() = !open.also { open = true; log += "init" }
    fun deviceExit() { open = false; log += "exit" }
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
        var open = false
        var hardware = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhoneIrReaderTest {
    private var service: IBinder? = null
    private val reader get() = PhoneIrReader(
        RuntimeEnvironment.getApplication(), listOf("no.such.Reader", StandInReader::class.java.name), { service },
    )

    @Before fun reset() = with(StandInReader) { log.clear(); polls = 0; readyAfter = 3; starts = true; open = false; hardware = true }

    @Test fun capturesASignalAndStopsListening() = runBlocking {
        assertTrue(reader.report, reader.available)
        val got = reader.read(5_000) as ReadResult.Got
        assertEquals(38_000, got.recording.hz)
        assertArrayEquals(StandInReader.signal, got.recording.pattern)
        assertArrayEquals(StandInReader.signal, Recording.decode(got.recording.encode())!!.pattern)
        assertEquals(listOf("init", "start", "stop", "exit"), StandInReader.log)
    }

    @Test fun givesUpWhenNoKeyIsPressed() = runBlocking {
        StandInReader.readyAfter = Int.MAX_VALUE
        assertEquals(ReadResult.Nothing, reader.read(600))
        assertEquals(listOf("init", "start", "stop", "exit"), StandInReader.log)
    }

    @Test fun recoversFromASessionLeftOpen() = runBlocking {
        StandInReader.open = true
        assertTrue(reader.read(5_000) is ReadResult.Got)
        assertEquals(listOf("init", "stop", "exit", "init", "start", "stop", "exit"), StandInReader.log)
    }

    @Test fun canReadTwiceInARow() = runBlocking {
        val same = reader
        repeat(2) {
            StandInReader.polls = 0
            assertTrue(same.read(5_000) is ReadResult.Got)
        }
        assertEquals("the second read must not need a retry", 2, StandInReader.log.count { it == "init" })
    }

    @Test fun reportsEveryStepWhenTheReaderWillNotStart() = runBlocking {
        StandInReader.starts = false
        StandInReader.hardware = false
        val same = reader
        assertTrue(same.doubt != null)
        assertEquals("This app can't reach the phone's IR reader.", (same.read(600) as ReadResult.Failed).why)
        for (line in listOf("hasIrSelfLearning: false", "readIRCode(): int[]", "SelfbuildIRService: not reachable", "deviceInit: true", "startLearning: false")) {
            assertTrue(same.report, same.report.contains(line))
        }
    }

    @Test fun believesNoReceiverOnlyWhenTheServiceItselfAnswers() {
        StandInReader.hardware = false
        service = Binder()
        assertTrue(reader.report, reader.report.contains("SelfbuildIRService: reachable"))
        assertEquals("The phone's software says it has no IR receiver. Reading may not work.", reader.doubt)
    }
}
