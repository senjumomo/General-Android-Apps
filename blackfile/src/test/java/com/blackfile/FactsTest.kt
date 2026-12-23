package com.blackfile

import com.blackfile.data.ArticleParser
import com.blackfile.data.Catalog
import com.blackfile.data.Connections
import com.blackfile.data.Direction
import com.blackfile.data.Facts
import com.blackfile.data.plain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsTest {
    private fun facts(html: String) = Facts.of(ArticleParser.parse(html))

    @Test fun findsBothSectionsAndStopsAtTheNext() {
        val f = facts(Samples.html)
        assertTrue(f.containment.plain().startsWith("The lamp is lit at dusk"))
        assertFalse("forty metres" in f.containment.plain())
        assertTrue(f.description.plain().startsWith("A lighthouse, forty metres tall"))
        assertTrue("numbered parts belong to the description", "The water. It has never been reached" in f.description.plain())
        assertFalse("Reported by a farmer" in f.description.plain())
        assertEquals(listOf("Object Class" to "Euclid", "Assigned Site" to "Relay Station 9"), f.fields)
    }

    @Test fun labelsSharingAParagraphOrMissingTheirColonStillWork() {
        val f = facts("""<p><strong>Item #:</strong> X<br/><strong>Special Containment Procedures</strong>: Keep the lid closed at all times.<br/>
            <strong>Description: </strong>A jar of afternoon light, slightly warm.</p>""")
        assertEquals("Keep the lid closed at all times.", f.containment.plain().trim())
        assertEquals("A jar of afternoon light, slightly warm.", f.description.plain().trim())
    }

    @Test fun headingsWorkAsLabels() {
        val f = facts("<h2>Description</h2><p>A <strong>very</strong> long corridor with one end.</p><h2>Addendum</h2><p>More corridor.</p>")
        assertEquals("A very long corridor with one end.", f.description.plain().trim())
    }

    @Test fun oddlyShapedFilesGiveNoCard() = assertTrue(facts("<p>Dear diary, <strong>nothing</strong> happened.</p>").isEmpty)

    @Test fun neighboursInTheSeriesAreNotConnections() =
        assertEquals(listOf("scp-90003", "scp-90001-j"), Connections.meaningful("scp-90001", 90001, listOf("scp-90000", "scp-90002", "scp-90003", "scp-90001", "component:x", "scp-90001-j")))

    @Test fun connectionsKnowTheirDirection() {
        val c = Catalog(Samples.entries)
        val e = c.byLink("scp-90001")!!
        val all = c.connections.of(e, mature = false).associate { it.entry.number to it.direction }
        assertEquals(Direction.Both, all[90003]); assertEquals(Direction.Out, all[90006]); assertEquals(Direction.In, all[90008])
        // A link in the article's own text counts, even to a next-door file.
        assertEquals(Direction.Out, c.connections.of(e, listOf("scp-90002")).single { it.entry.number == 90002 }.direction)
        assertTrue(c.connections.of(c.byLink("scp-90005")!!, mature = false).none { it.entry.mature })
    }

    @Test fun linksAreReadFromTheText() = assertEquals(listOf("scp-90003"), Connections.linksIn(ArticleParser.parse(Samples.html)))

    @Test fun similarFilesShareTags() {
        val c = Catalog(Samples.entries)
        assertEquals(90008, c.connections.similar(c.byLink("scp-90002")!!).first().number)
    }
}
