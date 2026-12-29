package com.longebb.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.longebb.game.Cue
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Everything you hear is made here: surf, a slow music box that never repeats, and the knocks. */
class Synth {
    private class Voice(val freq: Float, val len: Float, val vol: Float, val noise: Float, val bend: Float, val delay: Float) {
        var t = 0f; var ph = 0f; var lp = 0f
    }

    private val voices = ArrayList<Voice>()
    private val rnd = Random(11)
    private var t = 0.0
    private var surf = 0f
    private var deep = 0f
    private var gale = 0f
    private var nextNote = 2f
    private var degree = 4

    private fun hit(f: Float, len: Float, vol: Float, noise: Float = 0f, bend: Float = 0f, delay: Float = 0f) {
        if (voices.size < 24) voices += Voice(f, len, vol, noise, bend, delay)
    }

    fun cue(c: Cue) {
        when (c) {
            Cue.PICK -> { hit(520f, .09f, .16f, .3f); hit(780f, .1f, .12f, delay = .05f) }
            Cue.CHOP -> hit(170f, .14f, .42f, .55f, -.5f)
            Cue.MINE -> { hit(1150f, .16f, .16f); hit(260f, .09f, .32f, .6f) }
            Cue.HIT -> hit(120f, .16f, .46f, .5f, -.6f)
            Cue.HURT -> hit(210f, .3f, .42f, .25f, -.7f)
            Cue.EAT -> { hit(300f, .06f, .26f, .8f); hit(260f, .07f, .26f, .8f, delay = .13f) }
            Cue.CRAFT -> { hit(392f, .16f, .2f); hit(587f, .28f, .2f, delay = .1f) }
            Cue.PLACE -> hit(140f, .16f, .4f, .35f, -.3f)
            Cue.DENY -> hit(150f, .13f, .24f)
            Cue.FIRE -> hit(420f, .4f, .26f, 1f, -.4f)
            Cue.TIDE_IN -> for (k in 0..2) hit(98f, 2.6f, .3f, delay = k * 1.3f) // the drowned bell
            Cue.TIDE_OUT -> { hit(440f, .7f, .16f); hit(554f, .7f, .16f, delay = .2f); hit(659f, 1.2f, .16f, delay = .4f) }
            Cue.MEND -> { hit(330f, .4f, .2f); hit(220f, .12f, .3f, .5f) }
            Cue.BELL -> { hit(196f, 2.4f, .34f); hit(294f, 1.9f, .14f); hit(466f, 1.2f, .08f) }
            Cue.BOOM -> { hit(58f, .9f, .5f, .5f, -.4f); hit(900f, .3f, .3f, 1f, -.6f) }
            Cue.SPLASH -> { hit(500f, .22f, .34f, 1f, -.4f); hit(700f, .18f, .22f, 1f, delay = .12f) }
            Cue.WHISTLE -> { hit(1480f, .5f, .2f, .12f, .12f); hit(1560f, .5f, .14f, .12f, -.1f, .1f) }
            Cue.BLOCK -> { hit(620f, .14f, .3f, .3f); hit(140f, .12f, .34f, .4f) }
            Cue.PAGE -> { hit(1200f, .08f, .22f, 1f); hit(440f, .5f, .17f, delay = .1f); hit(659f, .7f, .17f, delay = .22f) }
            Cue.ROAR -> { hit(92f, .8f, .42f, .35f, .5f); hit(61f, 1f, .3f, .2f, -.3f) }
            Cue.BREAK -> { hit(410f, .07f, .34f, .75f, -.6f); hit(165f, .14f, .3f, .55f, -.45f, .04f) }
            Cue.WIN -> floatArrayOf(294f, 370f, 440f, 587f, 740f, 880f).forEachIndexed { i, f -> hit(f, 1.8f, .17f, delay = i * .19f) }
            Cue.DIE -> floatArrayOf(294f, 233f, 175f, 98f).forEachIndexed { i, f -> hit(f, 1.6f, .24f, delay = i * .34f) }
        }
    }

    private var drip = 1.6f
    private var pulse = 0f
    private var whisper = 2.4f

    fun fill(out: ShortArray, tide: Float, wind: Float = 0f, cave: Boolean = false, danger: Boolean = false, dread: Float = 0f) {
        val dt = 1f / RATE
        for (i in out.indices) {
            t += dt
            nextNote -= dt
            if (nextNote <= 0) {
                // A lydian music box by day; darker, lower and lonelier once the water is in.
                degree = (degree + rnd.nextInt(-3, 4)).coerceIn(0, 9)
                val scale = if (tide > .4f || cave || dread > .35f) DARK else LIGHT
                val f = scale[degree % scale.size] * (1 shl degree / scale.size) * if (tide > .4f || cave) .5f else 1f
                hit(f, 1.9f, .075f)
                if (rnd.nextFloat() < .3f) hit(f * 1.5f, 1.6f, .04f, delay = .26f)
                nextNote = (if (tide > .4f || cave) 1.1f else .52f) * rnd.nextInt(1, 5)
            }
            if (cave) {
                drip -= dt
                if (drip <= 0f) {
                    val f = 760f + rnd.nextFloat() * 520f
                    hit(f, .16f, .055f, bend = -.35f)
                    drip = 1.4f + rnd.nextFloat() * 2.8f
                }
            }
            if (dread > .1f) {
                whisper -= dt
                if (whisper <= 0f) {
                    val f = 220f + rnd.nextFloat() * 140f
                    hit(f, .75f, .08f * dread, noise = .85f, bend = -.18f)
                    whisper = (2.6f - dread * 1.3f) + rnd.nextFloat() * 1.8f
                }
            }
            if (danger) {
                pulse -= dt
                if (pulse <= 0f) {
                    hit(64f, .14f, .18f, bend = -.25f)
                    hit(52f, .16f, .12f, bend = -.2f, delay = .19f)
                    pulse = .92f
                }
            } else {
                pulse = 0f
            }
            val white = rnd.nextFloat() * 2 - 1
            surf += (white - surf) * .06f; deep += (white - deep) * .012f
            val swell = .5f + .5f * sin(t * .55).toFloat()
            var s = if (cave) {
                deep * .55f + sin(t * 2 * PI * 41).toFloat() * .055f * (.65f + .35f * sin(t * .45).toFloat())
            } else {
                surf * (.05f + .16f * swell * (.35f + tide)) + deep * tide * .8f +
                    sin(t * 2 * PI * 49).toFloat() * .05f * tide * (.6f + .4f * sin(t * .9).toFloat())
            }
            gale += (white - gale) * (.03f + .025f * sin(t * 1.7).toFloat()); s += gale * wind * .9f
            var k = voices.size
            while (--k >= 0) {
                val v = voices[k]
                v.t += dt
                val a = v.t - v.delay
                if (a < 0) continue
                if (a > v.len) { voices.removeAt(k); continue }
                val e = exp(-4.5f * a / v.len) * minOf(1f, a * 500) * minOf(1f, (v.len - a) * 200)
                v.ph += v.freq * (1 + v.bend * a / v.len) * dt
                if (v.ph > 1000) v.ph -= 1000
                v.lp += (white - v.lp) * .35f
                val tone = sin(v.ph * 2 * PI.toFloat()) + .28f * sin(v.ph * 5.4f * PI.toFloat()) * e
                s += (tone * (1 - v.noise) + v.lp * v.noise * 1.6f) * e * v.vol
            }
            out[i] = (s.coerceIn(-1f, 1f) * 30000).toInt().toShort()
        }
    }

    companion object {
        const val RATE = 22050
        private val LIGHT = floatArrayOf(293.7f, 329.6f, 370f, 440f, 554.4f)
        private val DARK = floatArrayOf(293.7f, 349.2f, 392f, 440f, 466.2f)
    }
}

class Sound {
    @Volatile var on = true
    @Volatile var tide = 0f
    @Volatile var wind = 0f
    @Volatile var cave = false
    @Volatile var danger = false
    @Volatile var dread = 0f
    @Volatile private var running = false
    private var thread: Thread? = null
    private val cues = ConcurrentLinkedQueue<Cue>()

    fun play(c: Cue) { if (on && running) cues += c }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "synth").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(500); thread = null
        cues.clear()
    }

    private fun loop() {
        val size = AudioTrack.getMinBufferSize(Synth.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (size <= 0) return
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Synth.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(size, 4096)).build()
        } catch (_: UnsupportedOperationException) { return }
        val synth = Synth(); val buf = ShortArray(512)
        track.play()
        while (running) {
            while (true) synth.cue(cues.poll() ?: break)
            if (on) synth.fill(buf, tide, wind, cave, danger, dread) else buf.fill(0)
            if (track.write(buf, 0, buf.size) < 0) break
        }
        track.release()
    }
}
