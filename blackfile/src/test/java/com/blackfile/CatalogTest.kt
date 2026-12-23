package com.blackfile

import com.blackfile.data.ApiFormat
import com.blackfile.data.Catalog
import com.blackfile.data.ObjectClass
import com.blackfile.data.Query
import com.blackfile.data.Sort
import com.blackfile.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CatalogTest {
    private val c = Catalog(Samples.entries)
    private fun find(q: Query) = c.search(q).map { it.number }

    @Test fun numbersMatchHoweverTheyAreTyped() {
        for (t in listOf("90003", "scp-90003", "SCP 90003", "scp90003")) assertEquals(t, 90003, find(Query(t)).first())
    }

    @Test fun wordsMatchNamesThenTags() {
        assertEquals(listOf(90001), find(Query("lighthouse")))
        assertEquals(listOf(90002, 90008), find(Query("weather")))
        assertEquals(emptyList<Int>(), find(Query("zeppelin")))
    }

    @Test fun filtersCombine() {
        assertEquals(listOf(90001, 90004), find(Query(classes = setOf(ObjectClass.Euclid), withImages = true)))
        assertEquals(90003, find(Query(sort = Sort.Rating)).first())
    }

    @Test fun adultFilesStayOutUnlessAskedFor() {
        assertTrue(c.search(Query(), mature = false).none { it.number == 90009 })
        assertTrue(c.search(Query(), mature = true).any { it.number == 90009 })
    }

    @Test fun homeDeckIsStableForADay() {
        val written = setOf("scp-90001", "scp-90005", "scp-90008", "scp-90009")
        val deck = c.deck(20000, written, mature = false)
        assertEquals(deck, c.deck(20000, written, mature = false))
        assertEquals(setOf("scp-90001", "scp-90005", "scp-90008"), deck.map { it.link }.toSet())
        assertEquals("scp-90001", deck.first().link) // the only one with a picture
        assertEquals(c.entries.size - 1, c.shuffled(5, mature = false).toSet().size)
    }

    @Test fun catalogueSurvivesDisk() {
        val store = Store(Files.createTempDirectory("store").toFile())
        store.saveCatalog(Samples.entries)
        assertEquals(Samples.entries, store.loadCatalog())
        store.saveArticle("scp-1", "<p>é█</p>")
        assertEquals("<p>é█</p>", store.article("scp-1"))
    }

    @Test fun catalogueFromTheFirstVersionStillOpens() {
        val dir = Files.createTempDirectory("old").toFile()
        java.util.zip.GZIPOutputStream(java.io.File(dir, "catalog.tsv.gz").outputStream()).bufferedWriter().use {
            it.write("blackfile-catalog-1\nSCP-90001\tscp-90001\t90001\tseries-91\tName\t5\tsafe\t\tA\t2024-01-01\tp.json\thttps://u\n")
        }
        val e = Store(dir).loadCatalog()!!.single()
        assertEquals("Name", e.name)
        assertTrue(e.refs.isEmpty())
    }

    @Test fun readsTheApiShape() {
        val json = """{"SCP-90003":{"content_file":"content_series-91.json","created_at":"2024-01-02T03:04:05","creator":"A","history":[{"x":[1,2]}],
            "images":["http://scp-wiki.wikidot.com/local--files/scp-90003/a.jpg","https://scp-wiki.wdfiles.com/local--files/component:x/b.png"],
            "link":"scp-90003","rating":7,"references":["scp-90002","scp-90004","scp-90001","component:x"],"scp_number":90003,"series":"series-91","tags":["keter"],"url":"https://u"}}"""
        val names = HashMap<String, String>().also { ApiFormat.namesFrom("""<ul><li><a href="/scp-90003">SCP-90003</a> - A Tide <em>With</em> No Sea</li></ul>""", it) }
        val e = ApiFormat.readIndex(json.byteInputStream(), names).single()
        assertEquals("A Tide With No Sea", e.name)
        assertEquals(ObjectClass.Keter, e.objectClass)
        assertEquals("2024-01-02", e.created)
        assertEquals(listOf("scp-90001"), e.refs)
        assertEquals(listOf("https://scp-wiki.wdfiles.com/local--files/scp-90003/a.jpg"), e.images)
    }

    @Test fun packNames() {
        assertEquals("Series 6, 5500–5999", Catalog.packLabel("content_series-6.5.json"))
        assertEquals("Series 2", Catalog.packLabel("content_series-2.json"))
    }
}
