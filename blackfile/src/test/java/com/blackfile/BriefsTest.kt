package com.blackfile

import com.blackfile.data.Briefs
import com.blackfile.data.Facts
import com.blackfile.data.Kind
import com.blackfile.data.Run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BriefsTest {
    private val written = Briefs.parse(File("src/main/assets/briefs.txt").readText())

    @Test fun eightHundredWrittenBriefsAreWellFormed() {
        assertEquals(800, written.size)
        for ((link, b) in written) {
            assertTrue("$link: summary is ${b.hook.length} long", b.hook.length in 25..150)
            assertTrue("$link: ends mid-sentence", b.hook.last() in ".?!\"")
            assertTrue("$link: ${b.lines.size} lines", b.lines.size in 2..3)
            assertEquals("$link repeats a label", b.lines.size, b.lines.map { it.first }.toSet().size)
            for ((k, v) in b.lines) {
                assertTrue("$link: label '$k'", k.length in 3..20)
                assertTrue("$link: '$k' value '$v'", v.length in 2..64)
            }
            assertTrue(b.written && b.kind != Kind.Unknown)
        }
    }

    @Test fun parsesTheFormat() {
        val b = Briefs.parse("# note\n\n= scp-1 machine\nIt hums.\nTrigger: Noon: exactly\n\n# aside\n= scp-2 idea\nIt waits.\n")
        assertEquals(listOf("scp-1", "scp-2"), b.keys.toList())
        assertEquals(listOf("Trigger" to "Noon: exactly"), b.getValue("scp-1").lines)
        assertEquals("It waits.", b.getValue("scp-2").hook)
    }

    @Test fun otherFilesGetABriefFromTheirTags() {
        val e = Samples.entries.first { it.link == "scp-90003" }.copy(tags = listOf("scp", "keter", "animal", "hostile", "indestructible", "aquatic", "alive"))
        val b = Briefs.auto(e, Facts(emptyList(), listOf(Run("A tide. It arrives at night.")), emptyList(), emptyList(), 1))
        assertEquals(Kind.Creature, b.kind)
        assertEquals("A tide. It arrives at night.", b.hook)
        assertEquals(listOf("Nature" to "Hostile", "Where" to "In water", "Can you stop it?" to "Nothing is known to damage it"), b.lines)
        assertFalse(b.written)
        // Nothing but a class still says something.
        assertEquals(listOf("Containment" to "Very hard to keep hold of"), Briefs.auto(e.copy(tags = listOf("scp", "keter")), null).lines)
    }

    @Test fun openingStopsAtASentence() {
        assertEquals("SCP-1 is a door.", Briefs.opening("SCP-1 is a door.  " + "It is long ".repeat(40)))
        assertEquals("Found by Dr. Vale at 3.5 m deep, near St. Orrin's.", Briefs.opening("Found by Dr. Vale at 3.5 m\ndeep, near St. Orrin's."))
        assertEquals("It said \"no.\" Then it left.", Briefs.opening("It said \"no.\" Then it left."))
        val cut = Briefs.opening("word ".repeat(100))
        assertTrue(cut.length <= 231 && cut.endsWith("word…"))
    }
}
