package com.bestiary

import android.graphics.RuntimeShader
import com.bestiary.model.Look
import com.bestiary.render.AGSL_BLACK_HOLE_FOR_TEST
import com.bestiary.render.bodySource
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Compiles every AGSL program with the platform's own shader compiler. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShaderCompileTest {
    @Test
    fun allShadersCompile() {
        val failures = ArrayList<String>()
        val sources = listOf("BlackHole" to AGSL_BLACK_HOLE_FOR_TEST) +
            Look.entries.mapNotNull { l -> bodySource(l)?.let { l.name to it } } +
            com.bestiary.model.Art.entries.mapNotNull { a -> com.bestiary.render.landmarkSource(a)?.let { "Art_" + a.name to it } }
        for ((name, src) in sources) {
            try {
                RuntimeShader(src)
            } catch (e: Exception) {
                failures += "$name: ${e.message}"
            }
        }
        assertTrue(failures.joinToString("\n\n"), failures.isEmpty())
        dumpForPreview(sources)
    }

    /** Writes the programs and each specimen's parameters to build/preview, for the WebGL preview tool. */
    private fun dumpForPreview(sources: List<Pair<String, String>>) {
        val dir = java.io.File("build/preview/shaders").apply { mkdirs() }
        for ((name, src) in sources) java.io.File(dir, "$name.agsl").writeText(src)
        fun c(col: androidx.compose.ui.graphics.Color) = "[${col.red},${col.green},${col.blue}]"
        val rows = com.bestiary.model.Bestiary.all.map { e ->
            val st = com.bestiary.render.blackHoleStyle(e)
            val bh = st?.let {
                "{\"incl\":${it.inclinationDeg},\"hasDisk\":${it.hasDisk},\"diskInner\":${it.diskInner},\"diskOuter\":${it.diskOuter}," +
                    "\"hot\":${c(it.hot)},\"warm\":${c(it.warm)},\"cool\":${c(it.cool)},\"viewHalf\":${it.viewHalf}," +
                    "\"cluster\":${it.backdrop == com.bestiary.render.Backdrop.Cluster},\"wormhole\":${it.wormhole},\"spin\":${it.spin}}"
            } ?: "null"
            "\"${e.id}\":{\"look\":\"${e.look.name}\",\"accent\":${c(e.accent)},\"bodyScale\":${com.bestiary.render.bodyScale(e.look)}," +
                "\"jet\":${com.bestiary.render.jetFor(e)},\"bh\":$bh}"
        }
        val arts = com.bestiary.model.Art.entries.filter { com.bestiary.render.landmarkSource(it) != null }.map { a ->
            "\"lm_${a.name}\":{\"look\":\"Art_${a.name}\",\"lm\":true,\"reach\":${com.bestiary.render.artReach(a)},\"accent\":[1,1,1],\"bodyScale\":1,\"jet\":0,\"bh\":null}"
        }
        java.io.File("build/preview/specimens.json").writeText("{" + (rows + arts).joinToString(",") + "}")
    }
}
