package com.headliners.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.headliners.game.Event
import com.headliners.game.Sfx
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Every sound is made here, sample by sample. */
class Synth {
    private class Voice(val f0: Float, val f1: Float, val len: Float, val vol: Float, val noise: Float, val edge: Float, val delay: Float) { var t = 0f; var ph = 0f; var lp = 0f }
    private val voices = ArrayList<Voice>()
    private val rnd = Random(5)
    private var beat = 0.0
    private var step = -1
    private var low = 0f

    /** Slides from f0 to f1. [noise] swaps tone for hiss and [edge] makes the tone buzz. */
    private fun v(f0: Float, f1: Float, len: Float, vol: Float, noise: Float = 0f, edge: Float = 0f, delay: Float = 0f) { if (voices.size < 40) voices += Voice(f0, f1, len, vol, noise, edge, delay) }

    fun cue(s: Sfx, p: Float) {
        when (s) {
            Sfx.SWISH -> v(900f, 300f, .12f, .12f + p * .06f, 1f)
            Sfx.FLAG -> { v(1400f, 300f, .16f, .2f, 1f); v(2600f, 900f, .05f, .26f, 1f, delay = .15f) }
            Sfx.JAB -> { v(210f, 70f, .1f, .5f); v(2200f, 600f, .05f, .3f, 1f) }
            Sfx.HEAVY -> { v(170f, 38f, .24f, .8f); v(1600f, 200f, .12f, .42f, 1f); v(90f, 45f, .2f, .3f, 0f, .6f) }
            Sfx.BLOCK -> { v(420f, 300f, .07f, .26f, .3f); v(1300f, 900f, .04f, .14f, 1f) }
            Sfx.COUNTER -> { v(120f, 620f, .22f, .4f, 0f, .5f); v(1500f, 200f, .25f, .4f, 1f) }
            Sfx.JUMP -> v(210f, 420f, .1f, .12f)
            Sfx.LAND -> v(130f, 60f, .08f, .22f, .3f)
            Sfx.THUD -> { v(95f, 34f, .28f, .7f); v(500f, 100f, .12f, .24f, 1f) }
            Sfx.SPLASH -> { v(1900f, 400f, .3f, .24f + p * .1f, 1f); v(420f, 900f, .1f, .12f); v(600f, 1200f, .08f, .08f, delay = .07f) }
            Sfx.BOOM -> { v(120f, 28f, .55f, .85f); v(900f, 90f, .4f, .42f, 1f) }
            Sfx.ROCKET -> v(500f, 1900f, .4f, .1f, .55f)
            Sfx.FLAME -> v(700f, 1800f, .4f, .34f, 1f)
            Sfx.BEAM -> { v(55f, 48f, .95f, .6f, .1f, .8f); v(220f, 210f, .95f, .2f, 0f, .9f) }
            Sfx.SUPER -> { v(110f, 880f, .6f, .3f, 0f, .7f); v(300f, 2600f, .6f, .2f, 1f); v(70f, 40f, .5f, .7f, delay = .55f) }
            Sfx.GRAB -> v(300f, 160f, .1f, .3f, .4f)
            Sfx.BELL -> for (k in 0..1) { v(880f, 876f, .5f, .2f, delay = k * .16f); v(1320f, 1316f, .4f, .1f, delay = k * .16f) }
            Sfx.KI -> { v(1250f, 260f, .16f, .3f, .15f, .6f); v(2600f, 500f, .12f, .28f, 1f) }
            Sfx.CHARGE -> { v(90f, 620f, .8f, .32f, .1f, .6f); v(180f, 1240f, .8f, .16f, 0f, .2f); v(500f, 2600f, .8f, .2f, 1f) }
            Sfx.RAY -> { v(70f, 46f, 1.1f, .75f, .15f, .8f); v(900f, 330f, .9f, .24f, .1f, .8f); v(3000f, 900f, 1.0f, .42f, 1f); v(120f, 30f, .5f, .7f) }
            Sfx.WARP -> { v(2400f, 5200f, .07f, .2f); v(3200f, 700f, .11f, .24f, .4f, .4f, delay = .05f) }
            Sfx.AURA -> { v(300f, 900f, .5f, .3f, 1f); v(75f, 110f, .5f, .36f, .1f, .6f) }
            Sfx.GOLDEN -> { v(130f, 26f, 1.0f, .9f); v(400f, 3000f, .9f, .4f, 1f); v(220f, 880f, .8f, .22f, 0f, .7f); v(1760f, 2640f, .7f, .08f, delay = .1f) }
            Sfx.CLASH -> { v(80f, 62f, .5f, .5f, .2f, .9f); v(2200f, 1500f, .4f, .26f, 1f) }
            Sfx.KO -> { v(200f, 24f, 1.1f, .9f); v(2400f, 80f, .9f, .4f, 1f); v(440f, 110f, .9f, .22f, 0f, .7f) }
        }
    }

    fun fill(out: ShortArray, music: Float, tune: Int, hot: Boolean) {
        val dt = 1f / RATE
        for (i in out.indices) {
            if (music > 0f) { beat += dt * 126.0 / 60 * 4; val s = beat.toInt(); if (s != step) { step = s; play(s, tune, hot, music) } }
            val white = rnd.nextFloat() * 2 - 1; var sum = 0f; var k = voices.size
            while (--k >= 0) {
                val v = voices[k]; v.t += dt; val a = v.t - v.delay
                if (a < 0) continue
                if (a > v.len) { voices.removeAt(k); continue }
                val q = a / v.len; val f = v.f0 + (v.f1 - v.f0) * (1 - (1 - q) * (1 - q)); v.ph += f * dt; if (v.ph > 1) v.ph -= v.ph.toInt()
                val e = exp(-4f * q) * minOf(1f, a * 700) * minOf(1f, (v.len - a) * 200)
                v.lp += (white - v.lp) * (f / 2600f).coerceIn(.03f, .9f)
                val tone = sin(v.ph * 2 * PI.toFloat()) * (1 - v.edge) + (v.ph * 2 - 1) * v.edge * .7f
                sum += (tone * (1 - v.noise) + v.lp * 1.7f * v.noise) * e * v.vol
            }
            low += (sum - low) * .72f
            out[i] = ((low * .8f).let { it / (1 + kotlin.math.abs(it) * .45f) } * 30000).coerceIn(-32000f, 32000f).toInt().toShort()
        }
    }

    private fun play(s: Int, tune: Int, hot: Boolean, m: Float) {
        val n = s % 16; val bar = s / 16; val root = ROOTS[tune % 3] * 2f.pow(CHORDS[tune % 3][bar % 4] / 12f)
        if (n % 4 == 0) { v(150f, 42f, .2f, .5f * m); v(1500f, 500f, .02f, .12f * m, 1f) }
        if (n == 4 || n == 12) v(1900f, 1300f, .13f, .2f * m, 1f)
        if (n % 4 == 2 || (hot && n % 2 == 1)) v(5200f, 5000f, .045f, .1f * m, 1f)
        if (BASS[tune % 3][n] == '1') v(root, root, .16f, .27f * m, 0f, .55f)
        if (bar % 8 >= 4 || hot) { val a = ARP[(n * 3 + bar) % 5]; if (n % 2 == 0 || n % 16 in 11..13) v(root * 4 * 2f.pow(a / 12f), root * 4 * 2f.pow(a / 12f), .13f, .085f * m, 0f, .35f) }
        if (n == 0) for (a in intArrayOf(0, 3, 7)) v(root * 2 * 2f.pow(a / 12f), root * 2 * 2f.pow(a / 12f), .7f, .055f * m, 0f, .5f)
    }

    companion object {
        const val RATE = 22050
        private val ROOTS = floatArrayOf(55f, 49f, 58.27f)
        private val CHORDS = listOf(intArrayOf(0, 0, -4, -2), intArrayOf(0, 5, 3, -2), intArrayOf(0, -4, 3, -2))
        private val BASS = listOf("0011001100110011", "1001001010010010", "0010101100101011")
        private val ARP = intArrayOf(0, 3, 7, 12, 10)
    }
}

class Sound {
    @Volatile var effects = true
    @Volatile var music = true
    @Volatile var tune = 0
    @Volatile var hot = false
    @Volatile var hush = false
    @Volatile private var running = false
    private var thread: Thread? = null
    private val cues = ConcurrentLinkedQueue<Event>()

    fun play(e: Event) { if (effects && running) cues += e }
    fun start() { if (running) return; running = true; thread = Thread({ loop() }, "synth").also { it.start() } }
    fun stop() { running = false; thread?.join(500); thread = null; cues.clear() }

    private fun loop() {
        val size = AudioTrack.getMinBufferSize(Synth.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (size <= 0) return
        val track = try {
            AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Synth.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(size, 2048)).build()
        } catch (_: UnsupportedOperationException) { return }
        val synth = Synth(); val buf = ShortArray(256)
        track.play()
        while (running) {
            while (true) { val e = cues.poll() ?: break; synth.cue(e.sfx, e.power) }
            synth.fill(buf, if (music) (if (hush) .35f else .8f) else 0f, tune, hot)
            if (track.write(buf, 0, buf.size) < 0) break
        }
        track.release()
    }
}
