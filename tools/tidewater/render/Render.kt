package com.tidewater

import com.google.android.filament.Engine
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executor
import javax.imageio.ImageIO

/**
 * Draws the app's real scene with the real engine on this computer and saves the pictures. Needs a desktop build of
 * Filament's JNI library, and a folder with the desktop materials and PNG copies of the WebP files. See the README.
 *
 * Arguments: <libfilament-jni.so> <desktop files> <assets> <out> <VULKAN|OPENGL> shot...
 * where a shot is name:width:height:frames:sun:yaw:pitch:distance:scale[:waves]
 */
private class Files(private val extra: File, private val assets: File) : SceneFiles {
    override fun bytes(name: String) = (File(extra, name).takeIf { it.exists() } ?: File(assets, name)).readBytes()
    override fun picture(name: String): Pixels {
        val image = ImageIO.read(if (name.endsWith(".webp")) File(extra, name.replace(".webp", ".png")) else File(assets, name))
        val rgb = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val out = direct(rgb.size * 4)
        for (c in rgb) out.put((c shr 16).toByte()).put((c shr 8).toByte()).put(c.toByte()).put(-1)
        out.flip()
        return Pixels(image.width, image.height, out)
    }
}

fun main(args: Array<String>) {
    System.load(File(args[0]).absolutePath)
    val engine = Engine.create(Engine.Backend.valueOf(args[4]))
    val grotto = Grotto(engine, SceneData(Files(File(args[1]), File(args[2]))))
    grotto.patient = true
    var blank = 0
    for (shot in args.drop(5)) {
        val f = shot.split(":")
        val (name, w, h, frames) = listOf(f[0]) + f.subList(1, 4)
        val v = f.drop(4).map { it.toFloat() }
        val width = w.toInt(); val height = h.toInt(); val count = frames.toInt()
        val chain = engine.createSwapChain(width, height, SwapChain.CONFIG_READABLE)
        grotto.resize(width, height)
        grotto.rig.jump(v[1], v[2], v[3])
        val pixels = direct(width * height * 4)
        var done = false
        val look = Look(sun = v[0], scale = v[4], waves = v.getOrElse(5) { 1f }, adaptive = false)
        var started = System.nanoTime()
        for (i in 1..count) {
            if (i == 2) { engine.flushAndWait(); started = System.nanoTime() }
            var tries = 0
            while (!grotto.draw(chain, 0L, .016f, look) {
                    if (i == count) grotto.renderer.readPixels(0, 0, width, height, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.UBYTE).apply { setCallback(Executor { it.run() }) { done = true } })
                }) { check(tries++ < 200) { "every frame was skipped" }; engine.flushAndWait() }
        }
        engine.flushAndWait()
        val spent = System.nanoTime() - started
        repeat(20) { if (!done) { grotto.draw(chain, 0L, 0f, look); engine.flushAndWait() } } // the callback arrives with a later picture
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        var sum = 0L; var least = 255; var most = 0
        for (y in 0 until height) for (x in 0 until width) {
            val o = (y * width + x) * 4
            val c = IntArray(3) { pixels.get(o + it).toInt() and 255 }
            image.setRGB(x, y, (c[0] shl 16) or (c[1] shl 8) or c[2]); sum += c[1]; least = minOf(least, c[1]); most = maxOf(most, c[1])
        }
        ImageIO.write(image, "png", File(args[3], "$name.png"))
        engine.destroySwapChain(chain)
        val mean = sum / (width * height)
        val good = done && mean in 20..235 && most - least > 120
        if (!good) blank++
        println("$name: ${spent / 1_000_000 / maxOf(1, count - 1)} ms a frame, mean $mean, range $least to $most${if (good) "" else "  BLANK"}")
    }
    grotto.destroy(); engine.destroy()
    if (blank > 0) kotlin.system.exitProcess(1)
}
