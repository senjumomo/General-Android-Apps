package com.bestiary.render

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.bestiary.model.Entity
import com.bestiary.model.Art
import com.bestiary.model.Look

/** Whether this device can draw the GPU portraits (AGSL arrived in Android 13). */
val gpuPortraits: Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && System.getProperty("bestiary.cpuPortraits") == null

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Shaders {
    private val cache = HashMap<String, RuntimeShader>()
    val paint = Paint()

    val blackHole: RuntimeShader get() = cache.getOrPut("blackhole") { RuntimeShader(AGSL_BLACK_HOLE) }

    private val bitmaps = java.util.WeakHashMap<android.graphics.Bitmap, BitmapShader>()

    fun program(key: String, source: String): RuntimeShader = cache.getOrPut(key) { RuntimeShader(source) }

    fun bitmap(b: android.graphics.Bitmap, wraps: Boolean): BitmapShader = bitmaps.getOrPut(b) {
        BitmapShader(b, if (wraps) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }

    fun art(art: Art): RuntimeShader? {
        val src = landmarkSource(art) ?: return null
        return cache.getOrPut("art:" + art.name) { RuntimeShader(src) }
    }

    fun body(look: Look): RuntimeShader? {
        val src = bodySource(look) ?: return null
        return cache.getOrPut(look.name) { RuntimeShader(src) }
    }
}

// Uniforms are set as arrays: every Android version accepts that form.
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.f(name: String, vararg v: Float) = setFloatUniform(name, v)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.c(name: String, color: Color) = setFloatUniform(name, floatArrayOf(color.red, color.green, color.blue))

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.fill(shader: RuntimeShader, rect: Rect) {
    val paint = Shaders.paint
    paint.shader = shader
    drawIntoCanvas { it.nativeCanvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, paint) }
}

/**
 * A ray-traced black hole centred on [center], [pxPerM] pixels per unit of mass (horizon radius 2).
 * [fadeM] > 0 fades it out towards that radius, so it can sit among other things; [background]
 * paints the lensed starfield behind it.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun DrawScope.drawBlackHoleGpu(
    style: BlackHoleStyle,
    center: Offset,
    pxPerM: Float,
    t: Float,
    rect: Rect = Rect(Offset.Zero, size),
    background: Boolean = true,
    fadeM: Float = 0f,
    jet: Float = 0f,
    jetColor: Color = Color.White,
    localSky: Boolean = false,
) {
    val s = Shaders.blackHole
    val inc = Math.toRadians(style.inclinationDeg)
    s.f("origin", center.x, center.y)
    s.f("pxPerM", pxPerM)
    s.f("time", t)
    s.f("dp", density)
    s.f("bgOn", skyMode(background, localSky))
    s.f("incl", Math.sin(inc).toFloat(), Math.cos(inc).toFloat())
    s.f("disk", style.diskInner.toFloat(), style.diskOuter.toFloat())
    s.c("hot", style.hot)
    s.c("warm", style.warm)
    s.c("cool", style.cool)
    s.f("spin", style.spin)
    s.f("hasDisk", if (style.hasDisk) 1f else 0f)
    s.f("cluster", if (style.backdrop == Backdrop.Cluster) 1f else 0f)
    s.f("wormhole", if (style.wormhole) 1f else 0f)
    s.f("jet", jet)
    s.c("jetColor", jetColor)
    s.f("fade", fadeM)
    s.setFloatUniform("companion", style.companion ?: floatArrayOf(0f, 0f, 0f))
    fill(s, rect)
}

/** The shaders' bgOn: 1 paints the sky, 0.5 adds a patch of stars for lensing to bend, 0 nothing. */
private fun skyMode(background: Boolean, localSky: Boolean) = if (background) 1f else if (localSky) 0.5f else 0f

/**
 * Any other entity, its body of radius [radius] px centred on [center].
 * [context] lets it paint its surroundings (a nebula, a companion star); [background] paints stars. [edge] > 0 fades it out by that many radii from its centre.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun DrawScope.drawBodyGpu(
    e: Entity,
    center: Offset,
    radius: Float,
    t: Float,
    rect: Rect = Rect(Offset.Zero, size),
    background: Boolean = true,
    context: Boolean = true,
    edge: Float = 0f,
    localSky: Boolean = false,
): Boolean {
    val s = texturedShader(lookTexSpec(e.look), radius) ?: Shaders.body(e.look) ?: return false
    s.f("origin", center.x, center.y)
    s.f("radius", radius)
    s.f("time", t)
    s.f("dp", density)
    s.f("bgOn", skyMode(background, localSky))
    s.f("context", if (context) 1f else 0f)
    s.c("accent", e.accent)
    s.f("edge", edge)
    fill(s, rect)
    return true
}

/**
 * A familiar thing ([art]) of radius [radius] px centred on [center], fading out by [artReach]
 * radii. Returns false where it has no GPU portrait.
 */
fun DrawScope.drawArtGpu(art: Art, center: Offset, radius: Float, t: Float, clip: Rect = Rect(Offset.Zero, size)): Boolean {
    if (!gpuPortraits || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val reach = artReach(art)
    val rect = Rect(center, radius * reach).intersect(clip)
    if (rect.isEmpty) return true
    // The real surface map once it has loaded (a copy about as wide as the planet's equator in
    // pixels), the procedural portrait until then.
    val s = texturedShader(texSpec(art), radius) ?: Shaders.art(art) ?: return false
    s.f("origin", center.x, center.y)
    s.f("radius", radius)
    s.f("time", t)
    s.f("dp", density)
    s.f("bgOn", 0f)
    s.f("context", 0f)
    s.c("accent", artTint(art))
    s.f("edge", reach)
    fill(s, rect)
    return true
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun texturedShader(spec: TexSpec?, radius: Float): RuntimeShader? {
    if (spec == null) return null
    val want = (2 * Math.PI * radius).toFloat()
    val maps = spec.maps.map { (name, tex) -> Triple(name, tex, PlanetTextures.get(tex, want) ?: return null) }
    val s = Shaders.program(spec.key, spec.source)
    for ((name, tex, bitmap) in maps) {
        s.setInputShader(name, Shaders.bitmap(bitmap, tex.wraps))
        s.f(name + "Size", bitmap.width.toFloat(), bitmap.height.toFloat())
    }
    for ((name, v) in spec.floats) s.setFloatUniform(name, v)
    return s
}

/** Jet strength for an entity's portrait: 0 none, 1 broad, 2 narrow. */
fun jetFor(e: Entity): Float = when {
    e.look != Look.Quasar -> 0f
    e.id == "m87" -> 2f
    else -> 1f
}
