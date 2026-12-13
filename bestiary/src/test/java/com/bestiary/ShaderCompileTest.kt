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
            Look.entries.mapNotNull { l -> bodySource(l)?.let { l.name to it } }
        for ((name, src) in sources) {
            try {
                RuntimeShader(src)
            } catch (e: Exception) {
                failures += "$name: ${e.message}"
            }
        }
        assertTrue(failures.joinToString("\n\n"), failures.isEmpty())
    }
}
