package com.bestiary.render

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Surface maps of the Sun, Moon and planets: Solar System Scope's 2K textures
 * (https://www.solarsystemscope.com/textures/), CC BY 4.0.
 */
enum class Tex(val file: String, val opaque: Boolean = true, val wraps: Boolean = true) {
    EarthDay("earth_day.jpg"),
    EarthNight("earth_night.jpg"),
    EarthClouds("earth_clouds.jpg"),
    Moon("moon.jpg"),
    Mercury("mercury.jpg"),
    Venus("venus.jpg"),
    Mars("mars.jpg"),
    Jupiter("jupiter.jpg"),
    Saturn("saturn.jpg"),
    SaturnRing("saturn_ring.png", opaque = false, wraps = false),
    Uranus("uranus.jpg"),
    Neptune("neptune.jpg"),
    Sun("sun.jpg"),
}

/**
 * Decodes each map in the background the first time it is asked for, with halved copies down to
 * 256 texels wide so a small planet samples a small map and doesn't shimmer as it turns.
 * Until a map is ready, callers draw the procedural portrait instead.
 */
object PlanetTextures {
    @Volatile private var assets: AssetManager? = null
    private val levels = ConcurrentHashMap<Tex, List<Bitmap>>()
    private val requested = ConcurrentHashMap.newKeySet<Tex>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "planet-textures").apply { isDaemon = true } }

    fun attach(context: Context) {
        if (assets == null) assets = context.applicationContext.assets
    }

    /** The smallest copy of [t] at least [width] texels wide (or the largest there is), or null while it loads. */
    fun get(t: Tex, width: Float): Bitmap? {
        val l = levels[t] ?: run { request(t); return null }
        return l.lastOrNull { it.width >= width } ?: l.first()
    }

    private fun request(t: Tex) {
        val a = assets ?: return
        if (!requested.add(t)) return
        worker.execute {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = if (t.opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                }
                val full = a.open("textures/" + t.file).use { BitmapFactory.decodeStream(it, null, opts) } ?: return@execute
                val list = arrayListOf(full)
                var b = full
                while (b.width > 256) {
                    b = Bitmap.createScaledBitmap(b, b.width / 2, maxOf(1, b.height / 2), true)
                    list += b
                }
                levels[t] = list
            } catch (_: Exception) {
                // Stays procedural.
            }
        }
    }
}
