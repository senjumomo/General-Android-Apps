package com.blackfile

import com.blackfile.data.ArticleParser
import com.blackfile.data.Block
import com.blackfile.data.ImageUrls
import com.blackfile.data.flatten
import com.blackfile.data.plain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleParserTest {
    private val a = ArticleParser.parse(Samples.html)
    private inline fun <reified T : Block> only() = a.blocks.filterIsInstance<T>().single()

    @Test fun readsTheClassBarAndSkipsEmptyFields() =
        assertEquals(listOf("Containment" to "Euclid", "Disruption" to "Vlam", "Risk" to "Caution", "Clearance" to "Level 3"), only<Block.ClassBar>().fields)

    @Test fun picturesGetHttpsAndTheirCaption() =
        assertEquals(Block.Image("https://scp-wiki.wdfiles.com/local--files/scp-90001/tower.jpg", "The tower at low fog, facing the wheat."), a.images.single())

    @Test fun keepsInlineStylesLinksAndFootnotes() {
        val p = a.blocks.filterIsInstance<Block.Para>().first { it.runs.plain().startsWith("Special Containment") }.runs
        assertTrue(p.any { it.text == "two" && it.style.italic })
        assertTrue(p.any { it.text == "refused" && it.style.strike })
        assertEquals("https://scp-wiki.wikidot.com/scp-90003", p.single { it.style.href != null }.style.href)
        assertEquals("1", p.single { it.style.note != null }.text)
        assertEquals("Each believes the other works alone.", a.footnotes["1"]!!.plain())
    }

    @Test fun hiddenPartsAndWidgetsAreLeftOut() {
        val text = a.toString()
        assertFalse("hidden junk" in text)
        assertFalse("rating: +812" in text)
    }

    @Test fun creditsAreKeptApartFromTheText() {
        assertTrue("Sample text by Test Author." in a.credits.toString())
        assertFalse("Sample text by Test Author." in a.blocks.toString())
    }

    @Test fun tabsAndTablesSurvive() {
        assertEquals(listOf("North", "South"), only<Block.Tabs>().titles)
        assertEquals(2, only<Block.Tabs>().bodies.size)
        assertEquals(3, only<Block.Table>().rows.size)
    }

    @Test fun flattenHidesClosedPartsAndShowsOpenOnes() {
        val closed = flatten(a.blocks, emptySet(), emptyMap())
        val c = closed.single { it.block is Block.Collapsible }
        val t = closed.single { it.block is Block.Tabs }
        fun shown(rows: List<com.blackfile.data.Row>, s: String) = rows.any { (it.block as? Block.Para)?.runs?.plain()?.startsWith(s) == true }
        assertEquals("Survey log", (c.block as Block.Collapsible).title)
        assertFalse(shown(closed, "Four surveyors"))
        assertTrue(shown(closed, "Fields."))
        val open = flatten(a.blocks, setOf(c.key), mapOf(t.key to 1))
        assertTrue(shown(open, "Four surveyors"))
        assertTrue(shown(open, "Also fields."))
        assertFalse(shown(open, "Fields."))
        assertEquals("row keys must be unique", open.size, open.map { it.key }.toSet().size)
    }

    @Test fun decorationIsNotAPicture() {
        assertFalse(ImageUrls.isPicture("https://scp-wiki.wdfiles.com/local--files/component%3Aclassified-decoration-base/classified-lv2.png"))
        assertTrue(ImageUrls.isPicture("https://scp-wiki.wdfiles.com/local--files/scp-90001/tower.jpg"))
    }
}
