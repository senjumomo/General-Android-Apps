package com.tidewater

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** The phone side: the surface, the frame clock, heat, tilt and the controls. The scene itself is in [Grotto]. */
class MainActivity : ComponentActivity(), SurfaceHolder.Callback, Choreographer.FrameCallback, SensorEventListener {
    private var look by mutableStateOf(Look())
    private var stage by mutableStateOf<Stage>(Stage.Loading)
    private var stats by mutableStateOf(Stats())
    private var tilt by mutableStateOf(false)

    private lateinit var surfaceView: SurfaceView
    private val choreographer by lazy { Choreographer.getInstance() }
    private val sensors by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    private val power by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }

    private var engine: Engine? = null
    private var grotto: Grotto? = null
    private var chain: SwapChain? = null
    private var running = false
    private var last = 0L
    private var drawn = 0
    private var stillFrames = 0

    /** 1 when cool, lower as the phone heats up. */
    private var coolness = 1f
    private var heatListener: PowerManager.OnThermalStatusChangedListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        surfaceView = SurfaceView(this).also { it.holder.addCallback(this) }
        val overlay = ComposeView(this)
        setContentView(FrameLayout(this).apply { addView(surfaceView, MATCH_PARENT, MATCH_PARENT); addView(overlay, MATCH_PARENT, MATCH_PARENT) })
        surfaceView.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) sizeSurface() }
        overlay.setContent {
            Controls(
                look, stage, stats, tilt,
                onLook = ::change,
                onTilt = ::useTilt,
                onOrbit = { x, y -> grotto?.rig?.orbit(x, y) },
                onZoom = { grotto?.rig?.zoom(it) },
                onHome = { grotto?.rig?.home() },
                onCover = { x, y -> grotto?.rig?.let { it.panX = x; it.panY = y } },
            )
        }
        load()
    }

    /** Files are read and unpacked on another thread. The engine must live on this one. */
    private fun load() = thread(name = "scene files") {
        val result = runCatching {
            SceneData(object : SceneFiles {
                override fun bytes(name: String) = assets.open(name).use { it.readBytes() }
                override fun picture(name: String): Pixels {
                    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false; inScaled = false }
                    val bitmap = checkNotNull(assets.open(name).use { BitmapFactory.decodeStream(it, null, options) }) { "$name is unreadable" }
                    val out = direct(bitmap.width * bitmap.height * 4)
                    bitmap.copyPixelsToBuffer(out)
                    out.flip()
                    return Pixels(bitmap.width, bitmap.height, out).also { bitmap.recycle() }
                }
            })
        }
        runOnUiThread { if (!isDestroyed) result.fold(::build, ::fail) }
    }

    private fun build(data: SceneData) = try {
        Filament.init()
        val e = Engine.Builder().backend(Engine.Backend.OPENGL).build()
        engine = e
        grotto = Grotto(e, data).also { g ->
            @Suppress("DEPRECATION") val rate = windowManager.defaultDisplay.refreshRate
            g.renderer.setDisplayInfo(Renderer.DisplayInfo().apply { refreshRate = rate })
        }
        pace()
        surfaceView.holder.surface?.takeIf { it.isValid }?.let(::attach)
        sizeSurface()
    } catch (e: Throwable) {
        fail(e)
    }

    private fun fail(e: Throwable) {
        Log.e("Tidewater", "The scene could not start", e)
        stage = Stage.Failed
    }

    // ── settings ────────────────────────────────────────────────────────────────────────────────────────────────────
    private fun change(next: Look) {
        val before = look
        look = next
        if (next.still != before.still) stillFrames = 0
        if (next.tier != before.tier || next.still != before.still) sizeSurface()
        if (next.tier != before.tier) pace()
    }

    /** The surface never gets the panel's full pixel count; the display hardware stretches it for free. */
    private fun sizeSurface() {
        val w = surfaceView.width
        val h = surfaceView.height
        if (w == 0 || h == 0) return
        val density = resources.displayMetrics.density
        val share = (look.tier.density / density).coerceAtMost(1f)
        surfaceView.holder.setFixedSize((w * share / 2).roundToInt() * 2, (h * share / 2).roundToInt() * 2)
    }

    private fun pace() {
        val g = grotto ?: return
        @Suppress("DEPRECATION") val rate = windowManager.defaultDisplay.refreshRate
        g.renderer.setFrameRateOptions(Renderer.FrameRateOptions().apply { interval = (rate / look.tier.fps).roundToInt().coerceAtLeast(1); headRoomRatio = .08f; scaleRate = .125f; history = 15 })
        if (Build.VERSION.SDK_INT >= 30) surfaceView.holder.surface?.takeIf { it.isValid }?.setFrameRate(look.tier.fps.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
    }

    private fun useTilt(on: Boolean) {
        tilt = on
        sensors.unregisterListener(this)
        zero = null
        grotto?.rig?.let { it.tiltX = 0f; it.tiltY = 0f }
        if (on) sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } ?: run { tilt = false }
    }

    private var zero: FloatArray? = null
    private val spin = FloatArray(9)

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(spin, event.values)
        // How far the way the screen faces has moved from where it was at first, along the phone's own sides
        val z = zero ?: spin.clone().also { zero = it }
        val x = z[0] * spin[2] + z[3] * spin[5] + z[6] * spin[8]
        val y = z[1] * spin[2] + z[4] * spin[5] + z[7] * spin[8]
        grotto?.rig?.let { it.tiltX = (x * .45f).coerceIn(-.3f, .3f); it.tiltY = (y * .35f).coerceIn(-.2f, .2f) }
        for (i in 0..8) z[i] += (spin[i] - z[i]) * .004f // drift back, so a new way of holding the phone becomes the middle
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    // ── frames ──────────────────────────────────────────────────────────────────────────────────────────────────────
    private val history = Array(1) { Renderer.FrameInfo() }
    private var tally = 0
    private var tallyFrom = 0L

    override fun doFrame(nanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        val g = grotto ?: return
        val target = chain ?: return
        val fps = if (coolness < .75f) 30 else look.tier.fps
        // A finished still needs no more work
        if (look.still && stillFrames > STILL_FRAMES) return
        if (nanos - last < 1_000_000_000L / fps - 3_000_000L) return
        val seconds = if (last == 0L) .016f else ((nanos - last) / 1e9f).coerceAtMost(.1f)
        val ok = try { g.draw(target, nanos, seconds, look, coolness) } catch (e: Throwable) { running = false; fail(e); return }
        if (!ok) return
        last = nanos
        if (look.still) stillFrames++
        if (++drawn == 3) stage = Stage.Running // by then the first picture has made it to the screen
        count(g, nanos)
    }

    private fun count(g: Grotto, nanos: Long) {
        tally++
        val span = nanos - tallyFrom
        if (span < 500_000_000L) return
        if (tallyFrom != 0L) {
            val gpu = if (g.renderer.getFrameInfoHistory(history) > 0) history[0].denoisedGpuFrameDuration.takeIf { it > 0 } else null
            val s = g.currentScale
            stats = Stats((tally * 1e9 / span).roundToInt(), gpu?.let { it / 1e6f }, (g.width * s).roundToInt(), (g.height * s).roundToInt(), coolness < 1f)
        }
        tally = 0
        tallyFrom = nanos
    }

    private fun start() { if (!running) { running = true; last = 0; tallyFrom = 0; tally = 0; choreographer.postFrameCallback(this) } }
    private fun stop() { running = false; choreographer.removeFrameCallback(this) }

    // ── surface and life cycle ──────────────────────────────────────────────────────────────────────────────────────
    private fun attach(surface: Surface) {
        val e = engine ?: return
        chain?.let { e.destroySwapChain(it) }
        chain = e.createSwapChain(surface)
        surfaceView.holder.surfaceFrame.let { grotto?.resize(it.width(), it.height()) }
        pace()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = attach(holder.surface)
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { grotto?.resize(width, height); stillFrames = 0 }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val e = engine ?: return
        chain?.let { e.destroySwapChain(it) }
        chain = null
        e.flushAndWait() // the surface is gone once this returns, so nothing may still be drawing to it
    }

    override fun onResume() {
        super.onResume()
        WindowCompat.getInsetsController(window, window.decorView).apply { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) }
        if (Build.VERSION.SDK_INT >= 29) {
            val listen = PowerManager.OnThermalStatusChangedListener { status ->
                coolness = when { status >= PowerManager.THERMAL_STATUS_SEVERE -> .7f; status >= PowerManager.THERMAL_STATUS_MODERATE -> .85f; else -> 1f }
            }
            power.addThermalStatusListener(mainExecutor, listen)
            heatListener = listen
        }
        if (tilt) useTilt(true)
        start()
    }

    override fun onPause() {
        stop()
        sensors.unregisterListener(this)
        if (Build.VERSION.SDK_INT >= 29) heatListener?.let { power.removeThermalStatusListener(it) }
        heatListener = null
        super.onPause()
    }

    override fun onDestroy() {
        stop()
        chain?.let { engine?.destroySwapChain(it) }
        chain = null
        grotto?.destroy()
        grotto = null
        engine?.destroy()
        engine = null
        super.onDestroy()
    }

    private companion object { const val STILL_FRAMES = 90 }
}

sealed interface Stage {
    data object Loading : Stage
    data object Running : Stage
    data object Failed : Stage
}

data class Stats(val fps: Int = 0, val gpuMs: Float? = null, val width: Int = 0, val height: Int = 0, val hot: Boolean = false)
