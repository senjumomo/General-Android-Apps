package com.blackfile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.blackfile.data.Entry
import com.blackfile.data.Library
import com.blackfile.data.Source
import com.blackfile.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

/** Made-up files for the tests and screenshots. None of this text comes from the wiki. */
object Samples {
    private fun e(n: Int, name: String, cls: String, rating: Int, tags: String = "", images: Int = 0, refs: List<Int> = emptyList()) = Entry(
        "SCP-$n", "scp-$n", n, "series-${n / 1000 + 1}", name, rating, listOf("scp", cls) + tags.split(' ').filter { it.isNotEmpty() },
        List(images) { "https://sample.test/$n-$it.jpg" }, "Test Author", "2024-03-0${n % 9 + 1}", "content_series-${n / 1000 + 1}.json", "https://scp-wiki.wikidot.com/scp-$n",
        refs.map { "scp-$it" },
    )

    val entries = listOf(
        e(90001, "The Lighthouse That Waits Inland", "euclid", 812, "building illustrated location temporal", 3, listOf(90003, 90004, 90006, 91010)),
        e(90002, "Seventeen Borrowed Umbrellas", "safe", 640, "artifact weather"),
        e(90003, "A Tide With No Sea", "keter", 1204, "aquatic illustrated phenomenon", 1, listOf(90001, 90008)),
        e(90004, "Night Bus, Route Nought", "euclid", 555, "vehicle", 1, listOf(91010)),
        e(90005, "Minutes of the Empty Meeting", "thaumiel", 431, "document", refs = listOf(90001, 90009)),
        e(90006, "Orchard of Second Guesses", "neutralized", 388, "plant illustrated", 1),
        e(90007, "The Quiet Kiln", "esoteric-class", 296, "artifact"),
        e(90008, "Loud Snow", "apollyon", 977, "weather", refs = listOf(90001)),
        e(90009, "Unlisted Test File", "safe", 12, "_adult"),
        e(91010, "Clockmaker's Remainder", "archon", 120, "temporal", 1),
    )

    /** One file that twenty others mention, for the crowded map. */
    val crowded = entries + (1..20).map { e(92000 + it * 3, "Echo Number $it", listOf("safe", "euclid", "keter", "archon", "thaumiel")[it % 5], 500 - it * 9, "echo", it % 2, listOf(90001, 92000 + (it % 20 + 1) * 3)) }

    val briefs = """
        = scp-90001 place
        A lighthouse standing in a wheat field, two hundred kilometres from the sea. Its beam lands on water.
        Trigger: Dusk, on a clear night
        What it does: Shows a sea that no one can walk to
        The catch: It is always one day ahead
        = scp-90002 object
        Seventeen umbrellas that are always being returned by people who never borrowed them.
        Trigger: Rain, anywhere nearby
        What it does: Turn up at the door, still wet
        Danger: None, beyond the hallway floor
        = scp-90003 phenomenon
        Twice a day a tide comes in over dry land, and leaves with something from every house.
        Trigger: The hours when a tide should be
        What it does: Takes one small thing you won't miss yet
        Can you stop it?: Sandbags only make it curious
        = scp-90008 creature
        Snow that falls with the sound of a crowd. Stay out in it and you'll hear your own voice join in.
        Trigger: Standing still in it
        What it does: Learns how you sound
        Can you stop it?: Only by waiting for spring
    """.trimIndent().replace("\n= ", "\n\n= ")

    val html = """
        <html><body><div id="page-content">
        <div style="display:none"><p>hidden junk</p></div>
        <div class="page-rate-widget-box">rating: +812</div>
        <div class="anom-bar-container"><div class="anom-bar">
          <div class="top-right-box"><div class="level">Level3</div></div>
          <div class="contain-class"><div class="class-text">euclid</div></div>
          <div class="second-class"><div class="class-text">none</div></div>
          <div class="disrupt-class"><div class="class-text">vlam</div></div>
          <div class="risk-class"><div class="class-text">caution</div></div>
        </div></div>
        <div class="scp-image-block block-right" style="width:300px;"><img src="http://scp-wiki.wikidot.com/local--files/scp-90001/tower.jpg" class="image"/>
          <div class="scp-image-caption"><p>The tower at low fog, facing the wheat.</p></div></div>
        <p><strong>Item #:</strong> SCP-90001</p>
        <p><strong>Object Class:</strong> Euclid</p>
        <p><strong>Assigned Site:</strong> Relay Station 9</p>
        <p><strong>Special Containment Procedures:</strong> The lamp is lit at dusk by <em>two</em> keepers who have never met.<sup class="footnoteref"><a class="footnoteref" href="javascript:;" id="footnoteref-1">1</a></sup> Boats are to be <span style="text-decoration: line-through;">refused</span> logged. See <a href="/scp-90003">SCP-90003</a>.</p>
        <p><strong>Description:</strong> A lighthouse, forty metres tall, standing in farmland some two hundred kilometres from the coast. On clear nights its beam falls on water.</p>
        <p><strong>SCP-90001-1:</strong> The water. It has never been reached on foot, though it can be heard from the gallery most nights between two and four.</p>
        <p>The structure casts no shadow at noon and two shadows at dusk, neither of which points away from the sun. Surveyors agree on its height but not on its position.</p>
        <p><strong>Discovery:</strong> Reported by a farmer as an obstruction.</p>
        <ul><li>The nearest road ends one field short.</li><li>The logbook is always one day ahead.</li></ul>
        <blockquote><p><strong>Keeper A:</strong> Did you hear a horn?</p><p><strong>Keeper B:</strong> I was going to ask you.</p></blockquote>
        <div class="collapsible-block"><div class="collapsible-block-folded"><a class="collapsible-block-link" href="javascript:;">+ Survey log</a></div>
          <div class="collapsible-block-unfolded" style="display:none"><div class="collapsible-block-content"><p>Four surveyors set out from the gallery at dusk with a rope and a lamp. All four reported wet boots, and none of them reported water.</p></div></div></div>
        <p><strong>Addendum, spring:</strong> The wheat was cut early this year. For nine nights the beam fell on stubble, and then on the water again.</p>
        <table class="wiki-content-table"><tr><th>Night</th><th>Seen from the lamp room</th></tr><tr><td>1</td><td>Wheat</td></tr><tr><td>2</td><td>Wheat, moving against the wind</td></tr></table>
        <div class="yui-navset"><ul class="yui-nav"><li class="selected"><a href="javascript:;"><em>North</em></a></li><li><a href="javascript:;"><em>South</em></a></li></ul>
          <div class="yui-content"><div id="wiki-tab-0-0"><p>Fields.</p></div><div id="wiki-tab-0-1" style="display:none"><p>Also fields.</p></div></div></div>
        <div class="footnotes-footer"><div class="title">Footnotes</div><div class="footnote-footer" id="footnote-1"><a href="javascript:;">1</a>. Each believes the other works alone.</div></div>
        <div class="licensebox"><div class="collapsible-block"><div class="collapsible-block-folded"><a class="collapsible-block-link">Licensing</a></div>
          <div class="collapsible-block-unfolded" style="display:none"><div class="collapsible-block-content"><p>Sample text by Test Author.</p></div></div></div></div>
        </div></body></html>
    """.trimIndent()

    class FakeSource(val offline: Boolean = false) : Source {
        override fun <T> data(path: String, read: (InputStream) -> T): T = throw IOException("no network in tests")
        override fun page(link: String): String = if (offline) throw java.net.UnknownHostException() else html
    }

    fun library(filled: Boolean = true, offline: Boolean = false, files: List<Entry> = entries): Library {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = Store(Files.createTempDirectory("blackfile").toFile())
        if (filled) store.saveCatalog(files)
        val prefs = context.getSharedPreferences("t${System.nanoTime()}", 0)
        prefs.edit().putLong("updated", System.currentTimeMillis()).commit()
        return Library(store, FakeSource(offline), prefs, CoroutineScope(Dispatchers.Main.immediate), { briefs }, { 20003 }).also { it.start() }
    }
}
