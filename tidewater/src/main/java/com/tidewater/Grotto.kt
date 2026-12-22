package com.tidewater

import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.MaterialInstance.FloatElement
import com.google.android.filament.RenderTarget
import com.google.android.filament.RenderTarget.AttachmentPoint
import com.google.android.filament.RenderableManager
import com.google.android.filament.RenderableManager.PrimitiveType
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.Texture.InternalFormat
import com.google.android.filament.TextureSampler
import com.google.android.filament.TextureSampler.MagFilter
import com.google.android.filament.TextureSampler.MinFilter
import com.google.android.filament.TextureSampler.WrapMode
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.VertexBuffer.AttributeType
import com.google.android.filament.VertexBuffer.VertexAttribute
import com.google.android.filament.View
import com.google.android.filament.Viewport
import java.nio.Buffer
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Decoded RGBA picture. */
class Pixels(val width: Int, val height: Int, val data: ByteBuffer)

/** Where the scene's files come from: the APK on a phone, a folder in the host test. */
interface SceneFiles {
    fun bytes(name: String): ByteArray
    fun picture(name: String): Pixels
}

/** Everything that can be decoded away from the main thread. */
class SceneData(private val files: SceneFiles) {
    val head = Json.parse(files.bytes("geo.json").decodeToString())
    private val raw = files.bytes("geo.bin").let { inflate(it, head["near"][0].int + head["near"][1].int) }
    val rock = RockMesh(raw, head, "m")
    val farRock = RockMesh(raw, head, "l")
    val distance = RockDistance(raw, head)
    val shore: ByteBuffer = direct(SHORE * SHORE * 4).also { b ->
        val o = head["shore"][0].int
        for (i in 0 until SHORE * SHORE) { b.put(i * 4, raw[o + i]); b.put(i * 4 + 1, raw[o + SHORE * SHORE + i]) }
    }
    /** Filament makes no smaller copies of 3D textures, so they are averaged here. */
    val noise = generateSequence(direct(inflate(files.bytes("noise.bin"), 64 * 64 * 64 * 4)) to 64) { (b, n) -> if (n == 1) null else halve(b, n) to n / 2 }.map { it.first }.toList()
    val probeScale = Json.parse(files.bytes("probes.json").decodeToString()).list.map { it.float }
    val albedo = List(4) { files.picture("c$it.webp") }
    val relief = List(4) { files.picture("n$it.jpg") }
    val probes = List(8) { files.picture("p$it.webp") }
    val materials = MATERIALS.associateWith { direct(files.bytes("$it.filamat")) }
    val sculpture = Part.sculpture()

    private fun halve(b: ByteBuffer, n: Int): ByteBuffer {
        val m = n / 2
        val out = direct(m * m * m * 4)
        for (z in 0 until m) for (y in 0 until m) for (x in 0 until m) for (c in 0..3) {
            var sum = 4
            for (k in 0..7) sum += b.get((((z * 2 + (k shr 2)) * n + y * 2 + (k shr 1 and 1)) * n + x * 2 + (k and 1)) * 4 + c).toInt() and 255
            out.put((sum shr 3).toByte())
        }
        out.flip()
        return out
    }

    companion object {
        const val SHORE = 192
        val MATERIALS = listOf("wave", "atmos", "skymap", "probemix", "caustic", "depth", "viewz", "rays", "back", "rocklite", "rock", "bronze", "glass", "water")
    }
}

/** How much work goes into a picture. */
enum class Tier(val label: String, val density: Float, val scale: Float, val fps: Int, val shadowTaps: Int, val rayTaps: Int) {
    BATTERY("Battery", 1.5f, .6f, 30, 4, 5),
    BALANCED("Balanced", 2f, .7f, 60, 7, 8),
    ULTRA("Ultra", 2.5f, .8f, 60, 12, 14),
}

/** What the controls set. */
data class Look(
    val tier: Tier = Tier.BALANCED,
    val sun: Float = .2f,
    val waves: Float = 1f,
    val bloom: Float = 1f,
    val exposure: Float = 0f,
    val focus: Float = .3f,
    val focusLock: Boolean = true,
    val scale: Float = Tier.BALANCED.scale,
    val adaptive: Boolean = true,
    val still: Boolean = false,
) {
    /** 2.5 m to 60 m. */
    val focusMeters get() = 2.5f * 24f.pow(focus)
}

/**
 * The scene, drawn with Filament. The rock's bounce light is path-traced ahead of time and stored per vertex; sun shadows,
 * waves, caustics, reflections and sun shafts are worked out live. Filament does temporal anti-aliasing, upscaling, depth of
 * field, bloom and tone mapping. All calls must come from the thread that made the [engine].
 */
class Grotto(private val engine: Engine, private val data: SceneData) {
    val renderer: Renderer = engine.createRenderer()
    val rig = Rig { x, y, z -> data.distance(x, y, z) }
    private val gimbal = Gimbal()
    private val rnd = Random32(11)
    private val swell = Swell(44f, 20, 1.6, 15.0, 1.95, 1.0, .040, rnd)
    private val ripples = Swell(6.5f, 24, 2.0, 17.0, 1.2, 2.6, .043, rnd)

    private val materials = HashMap<String, Material>()
    private val instances = ArrayList<MaterialInstance>()
    private val entities = ArrayList<Int>()
    private val scenes = ArrayList<Scene>()
    private val views = ArrayList<View>()
    private val textures = ArrayList<Texture>()
    private val targets = ArrayList<RenderTarget>()
    private val vertexBuffers = ArrayList<VertexBuffer>()
    private val indexBuffers = ArrayList<IndexBuffer>()

    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)

    private val smooth = TextureSampler(MinFilter.LINEAR_MIPMAP_LINEAR, MagFilter.LINEAR, WrapMode.REPEAT)
    private val clamped = TextureSampler(MinFilter.LINEAR, MagFilter.LINEAR, WrapMode.CLAMP_TO_EDGE)
    private val exact = TextureSampler(MinFilter.NEAREST, MagFilter.NEAREST, WrapMode.CLAMP_TO_EDGE)
    private val around = TextureSampler(MinFilter.LINEAR_MIPMAP_LINEAR, MagFilter.LINEAR, WrapMode.REPEAT).apply { wrapModeT = WrapMode.CLAMP_TO_EDGE }

    // ── geometry shared by several passes ───────────────────────────────────────────────────────────────────────────
    private val quad = Mesh(vertices(3, VertexAttribute.POSITION to (AttributeType.FLOAT3 to floats(-1f, -1f, 1f, 3f, -1f, 1f, -1f, 3f, 1f))), shorts(0, 1, 2), 3)
    private val rock = rockMesh(data.rock)
    private val farRock = rockMesh(data.farRock)
    private val bed = bedMesh()
    private val parts = data.sculpture.map { p ->
        Mesh(vertices(p.vertices, VertexAttribute.POSITION to (AttributeType.FLOAT3 to p.points()), VertexAttribute.CUSTOM0 to (AttributeType.FLOAT4 to p.normals())), indices(p.triangles(), p.indices, false), p.indices)
    }

    // ── maps the shaders read ───────────────────────────────────────────────────────────────────────────────────────
    private val noise = texture(64, 64, InternalFormat.RGBA8, 7, 64, Texture.Sampler.SAMPLER_3D, Texture.Usage.DEFAULT).also { data.noise.forEachIndexed { i, b -> val n = 64 shr i; it.setImage(engine, i, 0, 0, 0, n, n, n, rgba(b)) } }
    private val shore = texture(SceneData.SHORE, SceneData.SHORE, InternalFormat.RGBA8).also { it.setImage(engine, 0, rgba(data.shore)) }
    private val albedo = stack(data.albedo, InternalFormat.SRGB8_A8)
    private val relief = stack(data.relief, InternalFormat.RGBA8)
    private val probes = data.probes.map { p -> texture(p.width, p.height, InternalFormat.RGBA8).also { it.setImage(engine, 0, rgba(p.data)) } }
    private val sunDepth = depth(2048)
    private val sculptureDepth = depth(512)

    private val swellPass = MapPass("wave", 256, 256, 9)
    private val ripplePass = MapPass("wave", 256, 256, 9)
    private val causticPass = MapPass("caustic", 256, 256, 9, gridMesh(150, 150) { u, v -> floatArrayOf(u * 1.2f - .1f, v * 1.2f - .1f, 0f) }, clear = true)
    private val airPass = MapPass("atmos", 192, 96, 1)
    private val hazePass = MapPass("atmos", 192, 96, 1)
    private val quickSky = MapPass("skymap", 512, 256, 9)
    private val fullSky = MapPass("skymap", 2048, 1024, 11)
    private val probePass = MapPass("probemix", 512, 256, 8)

    // ── scenes ──────────────────────────────────────────────────────────────────────────────────────────────────────
    private val rockDepthMaterial = instance("depth")
    private val sunShadow = pass(sunDepth, 2048, 2048, scene(entity(rock, rockDepthMaterial)))
    private val partDepth = parts.map { instance("depth") }
    private val sculptureShadow = pass(sculptureDepth, 512, 512, scene(*parts.mapIndexed { i, p -> entity(p, partDepth[i]) }.toIntArray()))

    private val shell = ArrayList<Pair<Int, Int>>() // entity, part
    private val mirrored = ArrayList<Pair<Int, Int>>()
    private val farMaterial = instance("viewz")
    private val distanceView = pass(null, 1, 1, scene(entity(farRock, farMaterial).also { place(it, false) }, *parts.mapIndexed { i, p -> entity(p, farMaterial).also { shell += it to i } }.toIntArray()))
    private val mirrorRock = instance("rocklite").also { it.setParameter("flip", -1f) }
    private val mirrorBronze = instance("bronze").also { it.setParameter("simple", 1f) }
    private val mirrorView = pass(null, 1, 1, scene(entity(farRock, mirrorRock).also { place(it, true) }, *(0..2).map { i -> entity(parts[i], mirrorBronze).also { mirrored += it to i } }.toIntArray()))
    private val rayMaterial = instance("rays")
    private val rayView = pass(null, 1, 1, scene(entity(quad, rayMaterial)))

    private val rockMaterial = instance("rock").also { it.setParameter("flip", 1f) }
    private val bronze = instance("bronze").also { it.setParameter("simple", 0f) }
    private val glass = instance("glass")
    private val water = instance("water")
    private val back = instance("back")
    private val mainScene = scene(
        *data.rock.clusters.map { c -> entity(rock, rockMaterial, c).also { place(it, false) } }.toIntArray(),
        entity(bed, rockMaterial).also { place(it, false) },
        *(0..2).map { i -> entity(parts[i], bronze).also { shell += it to i } }.toIntArray(),
        entity(parts[3], glass).also { shell += it to 3 },
        entity(gridMesh(96, 150, true) { u, v -> floatArrayOf(u, v, 0f) }, water),
        entity(quad, back, priority = 7),
    )
    val view: View = engine.createView().also { v ->
        views += v
        v.scene = mainScene; v.camera = camera; v.setShadowingEnabled(false); v.isPostProcessingEnabled = true; v.antiAliasing = View.AntiAliasing.NONE; v.dithering = View.Dithering.TEMPORAL
        v.vignetteOptions = View.VignetteOptions().apply { enabled = true; midPoint = .75f; roundness = .4f; feather = .9f; color = floatArrayOf(0f, 0f, 0f, .4f) }
    }

    private var mirror: Texture? = null
    private var distances: Texture? = null
    private var rays: Texture? = null
    private val sized = ArrayList<Any>()
    private var grading: ColorGrading? = null
    private var gradedAt = Float.NaN

    var width = 0; private set
    var height = 0; private set
    private var workScale = 0f
    private var sun = Sun(-1f)
    private var skyRow = 0
    private var skySharp = false
    private var frame = 0
    private var clock = 4.0
    private val wavePack = FloatArray(96)
    private val m16 = FloatArray(16)
    private val keep = Renderer.ClearOptions().apply { clear = false; discard = false }
    private val wipe = Renderer.ClearOptions().apply { clear = true; discard = true; clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0) }

    init {
        engine.lightManager // touch, so a missing native library fails here and not mid-frame
        camera.setExposure(1f) // materials write plain radiance; the exposure is part of the colour grade
        set("noise", noise, smooth); set("shore", shore, clamped)
        set("alb", albedo, smooth); set("nor", relief, smooth)
        set("sh", sunDepth, exact); set("shs", sculptureDepth, exact)
        set("wa", swellPass.map, smooth); set("wb", ripplePass.map, smooth); set("cau", causticPass.map, smooth)
        set("ar", airPass.map, around); set("am", hazePass.map, around); set("probe", probePass.map, around)
        set("tiles", swell.tile, ripples.tile); set("haze", Sun.HAZE)
        swellPass.material.apply { setParameter("tile", swell.tile, 1.15f); setParameter("count", swell.count) }
        ripplePass.material.apply { setParameter("tile", ripples.tile, .8f); setParameter("count", ripples.count) }
        causticPass.material.setParameter("scales", 2.5f, ripples.tile, 0f)
        airPass.material.setParameter("mie", 0f); hazePass.material.setParameter("mie", 1f)
        quickSky.material.setParameter("steps", 14); fullSky.material.setParameter("steps", 44)
        useSky(quickSky, 512)
    }

    /** Size in pixels of the surface that is drawn to. */
    fun resize(w: Int, h: Int) { width = w; height = h; view.viewport = Viewport(0, 0, w, h); workScale = 0f }

    /** Lowest share of the pixels that [Look.adaptive] and [Look.scale] settle on right now. */
    val currentScale: Float get() = view.getLastDynamicResolutionScale(FloatArray(2))[0]

    /** Work out the sharp sky in one go. Otherwise it is spread over a few pictures so that nothing stutters. */
    var patient = false

    /** Draws one picture. Returns false if the GPU is still busy and this one was skipped. */
    fun draw(target: SwapChain, nanos: Long, seconds: Float, look: Look, quality: Float = 1f, drawn: () -> Unit = {}): Boolean {
        if (width == 0 || height == 0) return true
        if (!look.still) clock += seconds
        prepare(seconds, look, quality)
        if (!renderer.beginFrame(target, nanos)) return false
        passes(look)
        renderer.setClearOptions(wipe)
        renderer.render(view)
        drawn()
        renderer.endFrame()
        frame++
        return true
    }

    // ── per frame ───────────────────────────────────────────────────────────────────────────────────────────────────
    private fun prepare(dt: Float, look: Look, quality: Float) {
        val choppy = .35f + .65f * min(look.waves, 1.6f)
        val crest = min(.62f, swell.height * .62f * look.waves + .4f * ripples.height * choppy) + .02f
        gimbal.update(clock)
        rig.update(dt, width.toFloat() / height, crest)
        options(look, quality)

        val a = rig.axes
        val e = rig.eye
        val near = .12
        val far = 3000.0
        val p = DoubleArray(16)
        p[0] = 1.0 / rig.tan[0]; p[5] = 1.0 / rig.tan[1]; p[8] = -rig.shiftX.toDouble(); p[9] = -rig.shiftY.toDouble()
        p[10] = -(far + near) / (far - near); p[11] = -1.0; p[14] = -2 * far * near / (far - near)
        camera.setCustomProjection(p, near, far)
        camera.setModelMatrix(floatArrayOf(a[0], a[1], a[2], 0f, a[3], a[4], a[5], 0f, -a[6], -a[7], -a[8], 0f, e[0], e[1], e[2], 1f))
        val v = floatArrayOf(a[0], a[3], -a[6], 0f, a[1], a[4], -a[7], 0f, a[2], a[5], -a[8], 0f, 0f, 0f, 0f, 1f)
        for (r in 0..2) v[12 + r] = -(v[r] * e[0] + v[4 + r] * e[1] + v[8 + r] * e[2])
        water.setParameter("vp", FloatElement.MAT4, times(FloatArray(16) { p[it].toFloat() }, v), 0, 1)

        val tm = engine.transformManager
        for ((entity, part) in shell) { gimbal.transform(part, false, m16); tm.setTransform(tm.getInstance(entity), m16) }
        for ((entity, part) in mirrored) { gimbal.transform(part, true, m16); tm.setTransform(tm.getInstance(entity), m16) }
        val light = sunView(sun.dir, gimbal.center, 1.6f)
        for (i in 0..3) { gimbal.transform(i, false, m16); partDepth[i].setParameter("mvp", FloatElement.MAT4, times(light, m16), 0, 1) }

        set("ro", e); set("ctr", gimbal.center); set("shSM", FloatElement.MAT4, light)
        set("cam", FloatElement.MAT3, a); set("tan", rig.tan[0], rig.tan[1]); set("shift", rig.shiftX, rig.shiftY)
        set("time", clock.toFloat()); set("frame", (frame % 1024).toFloat()); set("pix", 2 * rig.tan[1] / (height * workScale))
        set("taps", (if (look.still) Tier.ULTRA else look.tier).shadowTaps)
        rayMaterial.setParameter("steps", (if (look.still) Tier.ULTRA else look.tier).rayTaps)
        glass.setParameter("r0", FloatElement.MAT3, gimbal.parts[3].let { m -> FloatArray(9) { m[it % 3 * 3 + it / 3] } }, 0, 1)

        // A fan of water that covers just what the camera sees, fine underfoot and coarse at the horizon
        val steep = abs(rig.pitch) + atan(rig.tan[1] * (1 + rig.shiftY)) > 1.15f
        val half = if (steep) PI.toFloat() else min(PI.toFloat(), atan(rig.tan[0] * (1 + abs(rig.shiftX))) * 1.25f + abs(rig.pitch) * .9f + .12f)
        water.setParameter("fan", atan2(a[6], a[8]), half, .35f, 2600f)
        water.setParameter("crest", crest)
        water.setParameter("vari", swell.slope * 4 * look.waves * look.waves, ripples.slope * 5 * choppy * choppy)
        swell.pack(wavePack, clock, look.waves); swellPass.material.setParameter("waves", FloatElement.FLOAT4, wavePack, 0, 24)
        ripples.pack(wavePack, clock, choppy); ripplePass.material.setParameter("waves", FloatElement.FLOAT4, wavePack, 0, 24)

        if (sun.time != look.sun) relight(look.sun)
        camera.setFocusDistance(if (look.focusLock) max(1f, kotlin.math.sqrt((0..2).sumOf { ((e[it] - gimbal.center[it]) * (e[it] - gimbal.center[it])).toDouble() }).toFloat()) else look.focusMeters)
        val stops = sun.exposure + look.exposure
        if (gradedAt.isNaN() || abs(stops - gradedAt) > .01f) grade(stops)
    }

    private var sunMoved = false

    private fun relight(time: Float) {
        sun = Sun(time)
        sunMoved = true; skySharp = false; skyRow = 0
        set("sun", sun.dir); set("sunCol", sun.color); set("sunRefr", sun.bent)
        val m = sunView(sun.dir, floatArrayOf(0f, .6f, 0f), 11.5f)
        set("shM", FloatElement.MAT4, m)
        val s = data.head["size"].float
        val lo = data.head["lo"]
        // Stored a touch further from the sun than it is, so sunlit rock does not shadow itself
        val box = floatArrayOf(s, 0f, 0f, 0f, 0f, s, 0f, 0f, 0f, 0f, s, 0f, lo[0].float, lo[1].float, lo[2].float, 1f)
        rockDepthMaterial.setParameter("mvp", FloatElement.MAT4, times(m, box).also { it[14] += .003f }, 0, 1)

        // The two baked sun positions either side of this one
        val keys = data.head["keys"].list.map { it.float }
        var k = 0
        while (k < keys.size - 2 && time > keys[k + 1]) k++
        val t = ((time - keys[k]) / (keys[k + 1] - keys[k])).coerceIn(0f, 1f)
        set("gm", data.head["gmax"][k].float, data.head["gmax"][k + 1].float, t)
        probePass.material.apply { setParameter("p0", probes[k], clamped); setParameter("p1", probes[k + 1], clamped); setParameter("scales", data.probeScale[k], data.probeScale[k + 1], t) }
        if (k != lightKey) {
            for (i in 0..1) {
                rock.vertices.setBufferAt(engine, 2 + i, data.rock.light[k + i].duplicate().also { it.rewind() })
                farRock.vertices.setBufferAt(engine, 2 + i, data.farRock.light[k + i].duplicate().also { it.rewind() })
                val c = data.head["bed"][k + i]
                bed.vertices.setBufferAt(engine, 2 + i, direct(BED * 4).also { b -> repeat(BED) { for (j in 0..2) b.put((c[j].float * 255).toInt().toByte()); b.put(0) }; b.flip() })
            }
            lightKey = k
        }
    }

    private var lightKey = -1

    private fun passes(look: Look) {
        if (sunMoved) {
            airPass.run(); hazePass.run()
            quickSky.run(); useSky(quickSky, 512)
            probePass.run()
            renderer.setClearOptions(wipe); renderer.render(sunShadow)
            sunMoved = false
        } else while (!skySharp) {
            fullSky.run(skyRow, SKY_STRIP)
            skyRow += SKY_STRIP
            if (skyRow >= 1024) { fullSky.map.generateMipmaps(engine); useSky(fullSky, 2048); skySharp = true }
            if (!patient) break
        }
        swellPass.run(); ripplePass.run(); causticPass.run()
        renderer.setClearOptions(wipe)
        renderer.render(sculptureShadow); renderer.render(mirrorView); renderer.render(distanceView); renderer.render(rayView)
    }

    private fun useSky(p: MapPass, w: Int) { set("sky", p.map, around); set("skyL", (ln(w / 1024f) / ln(2f))) }

    private var applied: Any? = null

    private fun options(look: Look, quality: Float) {
        val scale = if (look.still) 1f else (look.scale * quality).coerceIn(.4f, 1f)
        if (scale != workScale) { workScale = scale; workTargets((width * scale / 2).toInt().coerceAtLeast(8), (height * scale / 2).toInt().coerceAtLeast(8)) }
        val key = listOf(scale, look.adaptive, look.bloom, look.still, look.tier)
        if (key == applied) return
        applied = key
        view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
            enabled = scale < 1f; homogeneousScaling = true; maxScale = scale; minScale = if (look.adaptive) min(.5f, scale) else scale
            quality(this)
        }
        view.temporalAntiAliasingOptions = View.TemporalAntiAliasingOptions().apply { enabled = true; feedback = if (look.still) .04f else .1f; filterWidth = 1f; lodBias = 0f }
        view.bloomOptions = View.BloomOptions().apply { enabled = look.bloom > .01f; strength = .06f * look.bloom; threshold = false; blendMode = View.BloomOptions.BlendMode.INTERPOLATE; resolution = if (look.tier == Tier.BATTERY) 256 else 384; levels = 7; highlight = 900f }
        view.depthOfFieldOptions = View.DepthOfFieldOptions().apply { enabled = true; cocScale = 1.8f; val rings = if (look.tier == Tier.ULTRA || look.still) 4 else 3; foregroundRingCount = rings; backgroundRingCount = rings; maxForegroundCOC = 16; maxBackgroundCOC = 16 }
    }

    /** MEDIUM is Qualcomm's Snapdragon Game Super Resolution, made for Adreno. */
    private fun quality(o: View.DynamicResolutionOptions) { o.quality = View.QualityLevel.MEDIUM; o.sharpness = .6f }

    private fun grade(stops: Float) {
        gradedAt = stops
        val next = ColorGrading.Builder().quality(ColorGrading.QualityLevel.MEDIUM).toneMapper(ToneMapper.ACES()).exposure(stops).build(engine)
        view.colorGrading = next
        grading?.let { engine.destroyColorGrading(it) }
        grading = next
    }

    private fun workTargets(w: Int, h: Int) {
        sized.forEach { if (it is RenderTarget) engine.destroyRenderTarget(it) else engine.destroyTexture(it as Texture) }; sized.clear()
        fun make(format: InternalFormat, v: View, withDepth: Boolean): Texture {
            val t = Texture.Builder().width(w).height(h).levels(1).format(format).usage(DRAWN).build(engine)
            val b = RenderTarget.Builder().texture(AttachmentPoint.COLOR, t); sized += t
            if (withDepth) { val z = Texture.Builder().width(w).height(h).levels(1).format(InternalFormat.DEPTH24).usage(Texture.Usage.DEPTH_ATTACHMENT).build(engine); sized += z; b.texture(AttachmentPoint.DEPTH, z) }
            val r = b.build(engine); sized.add(0, r)
            v.renderTarget = r; v.viewport = Viewport(0, 0, w, h)
            return t
        }
        mirror = make(InternalFormat.RGBA16F, mirrorView, true)
        distances = make(InternalFormat.R16F, distanceView, true)
        rays = make(InternalFormat.RG16F, rayView, false)
        set("mirror", mirror!!, clamped); set("viewz", distances!!, exact); set("rays", rays!!, exact)
        rayMaterial.setParameter("res", w.toFloat(), h.toFloat())
    }

    // ── building blocks ─────────────────────────────────────────────────────────────────────────────────────────────
    private class Mesh(val vertices: VertexBuffer, val indices: IndexBuffer, val count: Int)

    /** Draws a material over a whole picture that later shaders read. */
    private inner class MapPass(name: String, private val w: Int, private val h: Int, private val levels: Int, mesh: Mesh = quad, private val clear: Boolean = false) {
        val map = texture(w, h, InternalFormat.RGBA16F, levels, usage = DRAWN or if (levels > 1) Texture.Usage.GEN_MIPMAPPABLE else 0)
        val material = instance(name)
        private val v = pass(null, w, h, scene(entity(mesh, material)))

        init {
            v.renderTarget = RenderTarget.Builder().texture(AttachmentPoint.COLOR, map).build(engine).also { targets += it }
            if (material.material.hasParameter("res")) material.setParameter("res", w.toFloat(), h.toFloat())
        }

        fun run() { v.viewport = Viewport(0, 0, w, h); renderer.setClearOptions(if (clear) wipe else keep); renderer.render(v); if (levels > 1) map.generateMipmaps(engine) }
        fun run(row: Int, rows: Int) { v.viewport = Viewport(0, row, w, rows); renderer.setClearOptions(keep); renderer.render(v) }
    }

    private fun instance(name: String): MaterialInstance {
        val m = materials.getOrPut(name) { val b = data.materials.getValue(name); Material.Builder().payload(b, b.remaining()).build(engine) }
        return m.createInstance().also { instances += it }
    }

    private fun pass(depth: Texture?, w: Int, h: Int, s: Scene): View = engine.createView().also { v ->
        views += v
        v.scene = s; v.camera = camera; v.viewport = Viewport(0, 0, w, h); v.isPostProcessingEnabled = false; v.setShadowingEnabled(false)
        if (depth != null) v.renderTarget = RenderTarget.Builder().texture(AttachmentPoint.DEPTH, depth).build(engine).also { targets += it }
    }

    private fun scene(vararg e: Int): Scene = engine.createScene().also { s -> scenes += s; s.addEntities(e) }

    private fun entity(mesh: Mesh, material: MaterialInstance, part: Cluster? = null, priority: Int = 4): Int {
        val e = EntityManager.get().create()
        entities += e
        val b = RenderableManager.Builder(1).material(0, material).priority(priority).castShadows(false).receiveShadows(false)
            .geometry(0, PrimitiveType.TRIANGLES, mesh.vertices, mesh.indices, part?.start ?: 0, part?.count ?: mesh.count)
        if (part != null) {
            val lo = data.head["lo"]; val s = data.head["size"].float
            val min = FloatArray(3) { (part.box[it] - lo[it].float) / s }; val max = FloatArray(3) { (part.box[it + 3] - lo[it].float) / s }
            b.boundingBox(Box(FloatArray(3) { (min[it] + max[it]) / 2 }, FloatArray(3) { (max[it] - min[it]) / 2 + .002f }))
        } else b.culling(false).boundingBox(Box(0f, 0f, 0f, 1f, 1f, 1f))
        b.build(engine, e)
        engine.transformManager.create(e)
        return e
    }

    /** Rock positions are stored as shares of a box. */
    private fun place(entity: Int, upsideDown: Boolean) {
        val s = data.head["size"].float; val lo = data.head["lo"]; val f = if (upsideDown) -1f else 1f
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(entity), floatArrayOf(s, 0f, 0f, 0f, 0f, s * f, 0f, 0f, 0f, 0f, s, 0f, lo[0].float, lo[1].float * f, lo[2].float, 1f))
    }

    private fun rockMesh(m: RockMesh) = Mesh(
        vertices(m.vertices, VertexAttribute.POSITION to (AttributeType.USHORT4 to m.positions), VertexAttribute.CUSTOM0 to (AttributeType.BYTE4 to m.normals), VertexAttribute.CUSTOM1 to (AttributeType.UBYTE4 to m.light[0].duplicate()), VertexAttribute.CUSTOM2 to (AttributeType.UBYTE4 to m.light[1].duplicate())),
        indices(m.triangles, m.indices, true), m.indices,
    )

    /** Sandy floor beyond the modelled rock. */
    private fun bedMesh(): Mesh {
        val lo = data.head["lo"]; val s = data.head["size"].float; val e = 7.94f; val f = 74f; val y = (-2.62f - lo[1].float) / s
        val p = ArrayList<Float>()
        for ((x0, z0, x1, z1) in listOf(listOf(-f, -f, f, -e), listOf(-f, e, f, f), listOf(-f, -e, -e, e), listOf(e, -e, f, e)))
            for ((x, z) in listOf(x0 to z0, x1 to z1, x1 to z0, x0 to z0, x0 to z1, x1 to z1)) { p += (x - lo[0].float) / s; p += y; p += (z - lo[2].float) / s }
        val up = direct(BED * 4).also { b -> repeat(BED) { b.put(0).put(0).put(127).put(0) }; b.flip() }
        val v = vertices(BED, VertexAttribute.POSITION to (AttributeType.FLOAT3 to floats(*p.toFloatArray())), VertexAttribute.CUSTOM0 to (AttributeType.BYTE4 to up), VertexAttribute.CUSTOM1 to (AttributeType.UBYTE4 to direct(BED * 4)), VertexAttribute.CUSTOM2 to (AttributeType.UBYTE4 to direct(BED * 4)))
        return Mesh(v, shorts(*IntArray(BED) { it }), BED)
    }

    private fun gridMesh(nu: Int, nv: Int, facingUp: Boolean = false, at: (Float, Float) -> FloatArray): Mesh {
        val n = (nu + 1) * (nv + 1)
        val p = direct(n * 12); val q = direct(n * 16); val ix = direct(nu * nv * 12)
        for (j in 0..nv) for (i in 0..nu) { at(i.toFloat() / nu, j.toFloat() / nv).forEach { p.putFloat(it) }; q.putFloat(-.70710678f).putFloat(0f).putFloat(0f).putFloat(.70710678f) }
        for (j in 0 until nv) for (i in 0 until nu) { val a = j * (nu + 1) + i; for (k in intArrayOf(a, a + 1, a + nu + 1, a + nu + 1, a + 1, a + nu + 2)) ix.putShort(k.toShort()) }
        p.flip(); q.flip(); ix.flip()
        val v = if (facingUp) vertices(n, VertexAttribute.POSITION to (AttributeType.FLOAT3 to p), VertexAttribute.TANGENTS to (AttributeType.FLOAT4 to q)) else vertices(n, VertexAttribute.POSITION to (AttributeType.FLOAT3 to p))
        return Mesh(v, indices(ix, nu * nv * 6, false), nu * nv * 6)
    }

    private fun vertices(n: Int, vararg a: Pair<VertexAttribute, Pair<AttributeType, ByteBuffer>>): VertexBuffer {
        val b = VertexBuffer.Builder().vertexCount(n).bufferCount(a.size)
        a.forEachIndexed { i, (attr, v) -> b.attribute(attr, i, v.first); if (v.first in PACKED) b.normalized(attr) }
        return b.build(engine).also { vb -> vertexBuffers += vb; a.forEachIndexed { i, (_, v) -> vb.setBufferAt(engine, i, v.second.also { it.rewind() }) } }
    }

    private fun indices(b: ByteBuffer, n: Int, wide: Boolean): IndexBuffer =
        IndexBuffer.Builder().indexCount(n).bufferType(if (wide) IndexBuffer.Builder.IndexType.UINT else IndexBuffer.Builder.IndexType.USHORT).build(engine).also { indexBuffers += it; it.setBuffer(engine, b.also { d -> d.rewind() }) }

    private fun shorts(vararg v: Int) = indices(direct(v.size * 2).also { b -> v.forEach { b.putShort(it.toShort()) }; b.flip() }, v.size, false)
    private fun floats(vararg v: Float) = direct(v.size * 4).also { b -> v.forEach { b.putFloat(it) }; b.flip() }

    private fun texture(w: Int, h: Int, format: InternalFormat, levels: Int = 1, depth: Int = 1, kind: Texture.Sampler = Texture.Sampler.SAMPLER_2D, usage: Int = Texture.Usage.DEFAULT or if (levels > 1) Texture.Usage.GEN_MIPMAPPABLE else 0): Texture =
        Texture.Builder().width(w).height(h).depth(depth).levels(levels).sampler(kind).format(format).usage(usage).build(engine).also { textures += it }

    private fun depth(n: Int) = texture(n, n, InternalFormat.DEPTH24, usage = Texture.Usage.DEPTH_ATTACHMENT or Texture.Usage.SAMPLEABLE)

    private fun stack(p: List<Pixels>, format: InternalFormat) = texture(p[0].width, p[0].height, format, 11, p.size, Texture.Sampler.SAMPLER_2D_ARRAY).also { t ->
        p.forEachIndexed { i, x -> t.setImage(engine, 0, 0, 0, i, x.width, x.height, 1, rgba(x.data)) }
        t.generateMipmaps(engine)
    }

    private fun rgba(b: Buffer) = Texture.PixelBufferDescriptor(b.also { it.rewind() }, Texture.Format.RGBA, Texture.Type.UBYTE)

    // Sets a value on every material that has it
    private inline fun each(name: String, f: (MaterialInstance) -> Unit) = instances.forEach { if (it.material.hasParameter(name)) f(it) }
    private fun set(name: String, t: Texture, s: TextureSampler) = each(name) { it.setParameter(name, t, s) }
    private fun set(name: String, v: Float) = each(name) { it.setParameter(name, v) }
    private fun set(name: String, v: Int) = each(name) { it.setParameter(name, v) }
    private fun set(name: String, x: Float, y: Float) = each(name) { it.setParameter(name, x, y) }
    private fun set(name: String, x: Float, y: Float, z: Float) = each(name) { it.setParameter(name, x, y, z) }
    private fun set(name: String, v: FloatArray) = set(name, v[0], v[1], v[2])
    private fun set(name: String, kind: FloatElement, v: FloatArray) = each(name) { it.setParameter(name, kind, v, 0, 1) }

    /** Frees everything except the engine. */
    fun destroy() {
        engine.flushAndWait()
        views.forEach { engine.destroyView(it) }
        scenes.forEach { engine.destroyScene(it) }
        entities.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        instances.forEach { engine.destroyMaterialInstance(it) }
        materials.values.forEach { engine.destroyMaterial(it) }
        grading?.let { engine.destroyColorGrading(it) }
        sized.forEach { if (it is RenderTarget) engine.destroyRenderTarget(it) else engine.destroyTexture(it as Texture) }
        targets.forEach { engine.destroyRenderTarget(it) }
        textures.forEach { engine.destroyTexture(it) }
        vertexBuffers.forEach { engine.destroyVertexBuffer(it) }
        indexBuffers.forEach { engine.destroyIndexBuffer(it) }
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroyRenderer(renderer)
    }

    private companion object {
        const val BED = 24
        const val SKY_STRIP = 64
        val DRAWN = Texture.Usage.COLOR_ATTACHMENT or Texture.Usage.SAMPLEABLE
        val PACKED = setOf(AttributeType.USHORT4, AttributeType.BYTE4, AttributeType.UBYTE4)
    }
}
