package com.acfinder

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createComposeRule

class FakeSender(override val available: Boolean = true, val failure: String? = null) : IrSender {
    val sent = mutableListOf<Int>()
    var last: Pair<Int, IntArray>? = null
    override suspend fun send(hz: Int, pattern: IntArray): String? {
        sent += pattern[0]
        last = hz to pattern
        return failure
    }
}

/** Code n's "on" starts with pulse n, and its "off" with 100 + n. */
fun fakeCodes(n: Int) = List(n) {
    IrCode("c$it", "Code $it", listOf("Brand"), 38000, intArrayOf(it), intArrayOf(100 + it), likely = it < 2, round = 1)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinderTest {
    @get:Rule val compose = createComposeRule()

    /** Starts a run on a virtual clock and lets it go for [ms]. */
    private fun run(finder: Finder, ms: Long): Job {
        lateinit var scope: CoroutineScope
        compose.mainClock.autoAdvance = false
        compose.setContent { scope = rememberCoroutineScope() }
        lateinit var job: Job
        compose.runOnUiThread { job = scope.launch { finder.run() } }
        compose.mainClock.advanceTimeBy(ms)
        return job
    }

    @Test fun beepOffersTheLastThreeCodesNewestFirst() {
        val sender = FakeSender()
        val finder = Finder(fakeCodes(10), sender)
        val job = run(finder, Finder.LISTEN_MS * 4 + 500)
        assertEquals(listOf(0, 1, 2, 3, 4), sender.sent)
        compose.runOnUiThread { job.cancel(); finder.heardBeep() }
        assertEquals(listOf("c4", "c3", "c2"), finder.suspects.map { it.id })
        compose.mainClock.advanceTimeBy(Finder.LISTEN_MS * 3)
        assertEquals("nothing is sent after the beep", 5, sender.sent.size)
        assertFalse(finder.running)
    }

    @Test fun runStopsAtTheEndAndStartsOverNextTime() {
        val sender = FakeSender()
        val finder = Finder(fakeCodes(3), sender)
        run(finder, Finder.LISTEN_MS * 5)
        assertEquals(listOf(0, 1, 2), sender.sent)
        assertTrue(finder.reachedEnd)
        assertFalse(finder.running)
    }

    @Test fun runStopsWhenThePhoneRefusesToSend() {
        val sender = FakeSender(failure = "refused")
        val finder = Finder(fakeCodes(3), sender)
        run(finder, Finder.LISTEN_MS * 3)
        assertEquals(1, sender.sent.size)
        assertNotNull(finder.error)
    }

    @Test fun confirmedCodeAndPositionAreSaved() {
        var saved: Pair<String, String?>? = null
        val finder = Finder(fakeCodes(5), FakeSender(), save = { c, f -> saved = c to f })
        finder.confirm(finder.codes[3])
        assertEquals("c3" to "c3", saved)
        val reopened = Finder(fakeCodes(5), FakeSender(), startAt = "c3", foundId = "c3")
        assertEquals("c3", reopened.found?.id)
        assertEquals(3, reopened.index)
        reopened.forget()
        assertEquals(3, reopened.index)
    }
}
