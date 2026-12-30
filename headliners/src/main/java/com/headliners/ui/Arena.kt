package com.headliners.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.headliners.game.Fight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class Place(val title: String) { MAIN("Main Stage"), SUNSET("Sunset Field"), LATE("After Hours") }

/** Soft round lights, added to whatever is under them. */
class Glow {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val made = HashMap<Int, Bitmap>()
    private fun of(col: Int) = made.getOrPut(col) {
        Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { val p = Paint(); p.shader = RadialGradient(64f, 64f, 64f, intArrayOf(fade(col, 1f), fade(col, .38f), fade(col, 0f)), floatArrayOf(0f, .32f, 1f), Shader.TileMode.CLAMP); Canvas(it).drawRect(0f, 0f, 128f, 128f, p) }
    }
    private val at = android.graphics.RectF()
    fun draw(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int, a: Float) { if (a <= .01f) return; paint.alpha = (a.coerceIn(0f, 1f) * 255).toInt(); at.set(x - rx, y - ry, x + rx, y + ry); c.drawBitmap(of(col), null, at, paint) }
}

/** What stands behind the fighters. Still things are painted once, slightly soft; lights and crowds move. */
class Arena(val place: Place, private val pen: Pen, private val glow: Glow) {
    private val wide = 2300
    private val back = Bitmap.createBitmap(wide, FLOOR.toInt() + 40, Bitmap.Config.ARGB_8888)
    private val rows = List(3) { Bitmap.createBitmap(1200, 150, Bitmap.Config.ARGB_8888) }
    private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
    private val floor = Paint()
    private val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val shape = Path()
    private val beams = when (place) { Place.MAIN -> intArrayOf(0xFFE8F1FF.toInt(), 0xFFB9D2FF.toInt()); Place.SUNSET -> intArrayOf(0xFFFFD08A.toInt(), 0xFFFF9E7A.toInt()); Place.LATE -> intArrayOf(0xFF4FE3D0.toInt(), 0xFFFF5C8A.toInt()) }
    private val shaders = beams.map { LinearGradient(0f, 0f, 0f, 640f, fade(it, .55f), fade(it, 0f), Shader.TileMode.CLAMP) }

    init {
        val c = Canvas(back); val r = Random(place.ordinal + 4)
        when (place) { Place.MAIN -> main(c, r); Place.SUNSET -> sunset(c, r); Place.LATE -> late(c, r) }
        rows.forEachIndexed { i, b -> crowd(Canvas(b), Random(i * 7 + place.ordinal), i) }
        val (a, b) = when (place) { Place.MAIN -> 0xFF4C5470.toInt() to 0xFF1A1D2B.toInt(); Place.SUNSET -> 0xFF8C6A48.toInt() to 0xFF402A33.toInt(); Place.LATE -> 0xFF343A5C.toInt() to 0xFF12142A.toInt() }
        floor.shader = LinearGradient(0f, FLOOR - 36, 0f, HIGH + 60, a, b, Shader.TileMode.CLAMP)
    }

    private fun wash(c: Canvas, vararg cols: Int) { pen.fill.shader = LinearGradient(0f, 0f, 0f, back.height.toFloat(), cols, null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, wide.toFloat(), back.height.toFloat(), pen.fill); pen.fill.shader = null }

    private fun truss(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, w: Float, col: Int) {
        val d = kotlin.math.hypot(x1 - x0, y1 - y0); val ux = (x1 - x0) / d; val uy = (y1 - y0) / d; val nx = -uy * w / 2; val ny = ux * w / 2
        for (s in intArrayOf(-1, 1)) pen.stroke(c, x0 + nx * s, y0 + ny * s, x1 + nx * s, y1 + ny * s, col, 5f)
        var t = 0f; var s = 1; while (t < d - w * .5f) { val e = minOf(d, t + w); pen.stroke(c, x0 + ux * t + nx * s, y0 + uy * t + ny * s, x0 + ux * e - nx * s, y0 + uy * e - ny * s, col, 3f); pen.stroke(c, x0 + ux * e + nx, y0 + uy * e + ny, x0 + ux * e - nx, y0 + uy * e - ny, col, 2.4f); t = e; s = -s }
    }

    /** The night of the photograph: white columns of light in the haze, a steel tower and a screen. */
    private fun main(c: Canvas, r: Random) {
        wash(c, 0xFF2C3246.toInt(), 0xFF6C7893.toInt(), 0xFFAEBAD0.toInt())
        glow.draw(c, 620f, 260f, 720f, 520f, 0xFFDCE8FF.toInt(), .8f); glow.draw(c, 1500f, 330f, 620f, 420f, 0xFFBFD0F5.toInt(), .55f)
        for (i in 0..7) { val x = 700f + i * 128; val top = 40f + (i % 3) * 18
            for (k in 3 downTo 0) pen.stroke(c, x, top, x + 84, top + 410, fade(0xFFEAF2FF.toInt(), .14f + (3 - k) * .1f), 26f + k * 22)
            truss(c, x - 22, top, x + 62, top + 410, 24f, 0xFF39415A.toInt()); for (k in 0..4) { glow.draw(c, x + 8 + k * 19, top + 40 + k * 86, 56f, 56f, 0xFFFFFFFF.toInt(), .9f) } }
        truss(c, 380f, -20f, 380f, 640f, 78f, 0xFF1E2234.toInt()); truss(c, 1960f, -20f, 1960f, 640f, 78f, 0xFF1E2234.toInt()); truss(c, 0f, 34f, 2300f, 34f, 44f, 0xFF1E2234.toInt())
        for (x in floatArrayOf(180f, 2130f)) { for (k in 0..6) { c.save(); c.translate(x, 70f + k * 40); c.rotate((k - 3) * 3f); pen.rect(c, -62f, 0f, 62f, 36f, 0xFF161926.toInt()); pen.rect(c, -56f, 4f, 56f, 9f, 0xFF2D3248.toInt()); c.restore() } }
        val hex = path("M 1760 120 L 1850 170 L 1850 380 L 1760 430 L 1670 380 L 1670 170 Z"); pen.line(c, hex, 0xFF1E2234.toInt(), 26f); pen.line(c, hex, 0xFFF4F0FF.toInt(), 9f); pen.fill(c, hex, fade(0xFFE9DEFF.toInt(), .4f))
        for (i in 0..14) glow.draw(c, r.nextFloat() * wide, 420f + r.nextFloat() * 200, 320f, 90f, 0xFFB9C6E2.toInt(), .22f)
        pen.rect(c, 0f, 0f, wide.toFloat(), 700f, fade(0xFF1B2240.toInt(), .34f)) // Keeps the faces brighter than the lights.
    }

    private fun sunset(c: Canvas, r: Random) {
        wash(c, 0xFF4A3B78.toInt(), 0xFFC25B7C.toInt(), 0xFFFF9A5E.toInt(), 0xFFFFD48C.toInt())
        glow.draw(c, 1420f, 430f, 560f, 420f, 0xFFFFE9B0.toInt(), .9f); pen.dot(c, 1420f, 430f, 74f, 0xFFFFF4D6.toInt())
        for (i in 0..11) { val x = r.nextFloat() * wide; val y = 60f + r.nextFloat() * 210; pen.oval(c, x, y, 130f + r.nextFloat() * 120, 7f + r.nextFloat() * 9, fade(0xFFFFC2A0.toInt(), .4f)) }
        pen.fill(c, path("M 0 560 L 0 470 L 190 410 L 330 316 L 390 300 L 940 296 L 1010 318 L 1090 400 L 1230 452 L 1330 420 L 1430 470 L 1640 500 L 2300 520 L 2300 660 L 0 660 Z"), 0xFF7A4777.toInt())
        for (x in floatArrayOf(430f, 520f, 640f, 740f, 850f, 960f)) pen.stroke(c, x, 306f, x - 26 + (x % 50), 420f, fade(0xFF5A3468.toInt(), .8f), 9f)
        pen.rect(c, 0f, 540f, wide.toFloat(), 660f, 0xFF5B3560.toInt())
        for (i in 0..15) { val x = i * 150f + r.nextFloat() * 50; val h = 50f + r.nextFloat() * 40; val col = listOf(0xFFE7584C, 0xFFF2B33D, 0xFF2F8F7F, 0xFFF3E9D8)[i % 4].toInt(); val y = 560f
            pen.fill(c, path("M ${x - 70} $y L $x ${y - h} L ${x + 70} $y Z"), mix(col, 0xFF7A3B5E.toInt(), .3f)); pen.fill(c, path("M ${x - 12} $y L $x ${y - h} L ${x + 26} $y Z"), mix(col, 0xFF4A2A50.toInt(), .55f)) }
        for (x in floatArrayOf(120f, 760f, 1330f, 2180f)) { pen.stroke(c, x, 620f, x, 190f, 0xFF3A2348.toInt(), 8f) }
    }

    private fun late(c: Canvas, r: Random) {
        wash(c, 0xFF0D1030.toInt(), 0xFF252556.toInt(), 0xFF5B3A78.toInt())
        for (i in 0..90) pen.dot(c, r.nextFloat() * wide, r.nextFloat() * 260, .8f + r.nextFloat() * 1.4f, fade(-1, .3f + r.nextFloat() * .5f))
        var x = -20f; while (x < wide) { val w = 90f + r.nextFloat() * 110; val h = 180f + r.nextFloat() * 250; pen.rect(c, x, 600 - h, x + w, 640f, 0xFF191A3A.toInt())
            var wy = 616 - h; while (wy < 560) { var wx = x + 12; while (wx < x + w - 16) { if (r.nextFloat() < .38f) pen.rect(c, wx, wy, wx + 9, wy + 13, fade(listOf(0xFFFFD98A, 0xFF8FD8FF, 0xFFFFA36B)[r.nextInt(3)].toInt(), .55f)); wx += 20 }; wy += 26 }; x += w + 6 }
        for ((i, sx) in listOf(210f, 800f, 1400f, 1980f).withIndex()) { // Food trucks.
            val col = listOf(0xFFD8433F, 0xFF23857C, 0xFFE59A2B, 0xFF5A55B8)[i].toInt()
            pen.fill.color = INK; c.drawRoundRect(sx - 158, 398f, sx + 158, 604f, 22f, 22f, pen.fill); pen.fill.color = col; c.drawRoundRect(sx - 153, 403f, sx + 153, 598f, 18f, 18f, pen.fill)
            pen.rect(c, sx - 110, 446f, sx + 74, 532f, 0xFFFFE3A1.toInt()); glow.draw(c, sx - 18, 490f, 190f, 120f, 0xFFFFC765.toInt(), .5f)
            pen.oval(c, sx - 60, 512f, 17f, 30f, 0xFF3A2440.toInt()); pen.dot(c, sx - 60, 480f, 13f, 0xFF3A2440.toInt())
            for (k in 0..7) pen.fill(c, path("M ${sx - 118 + k * 25} 438 L ${sx - 93 + k * 25} 438 L ${sx - 95 + k * 25} 464 L ${sx - 120 + k * 25} 464 Z"), if (k % 2 == 0) 0xFFF6F2E8.toInt() else mix(col, INK, .25f))
            for (k in intArrayOf(-92, 92)) { pen.dot(c, sx + k, 602f, 26f, INK); pen.dot(c, sx + k, 602f, 11f, 0xFF8A8FA8.toInt()) }
        }
    }

    private fun crowd(c: Canvas, r: Random, row: Int) {
        val base = when (place) { Place.MAIN -> 0xFF20243A.toInt(); Place.SUNSET -> 0xFF4A2A50.toInt(); Place.LATE -> 0xFF15163A.toInt() }
        val col = mix(base, when (place) { Place.MAIN -> 0xFF8792B0.toInt(); Place.SUNSET -> 0xFFB06A78.toInt(); Place.LATE -> 0xFF5B4A8A.toInt() }, (2 - row) * .22f)
        var x = 14f; val z = .8f + row * .16f
        while (x < 1190) { val y = 74f + r.nextFloat() * 20 - row * 4; val k = 17f * z
            for (o in intArrayOf(0, -1200, 1200)) { // Wraps, so the strip can repeat.
                pen.dot(c, x + o, y, k, col); pen.fill.color = col; c.drawRoundRect(x + o - k * 1.7f, y + k * .9f, x + o + k * 1.7f, 170f, k, k, pen.fill) }
            when (r.nextInt(6)) { 0 -> { pen.stroke(c, x + k, y + 30, x + k * 1.6f, y - 38, col, 9f * z); pen.dot(c, x + k * 1.6f, y - 42, 7f * z, col) }
                1 -> for (s in intArrayOf(-1, 1)) { pen.stroke(c, x + s * k, y + 30, x + s * k * 1.9f, y - 34, col, 9f * z); pen.dot(c, x + s * k * 1.9f, y - 38, 7f * z, col) }
                2 -> { pen.stroke(c, x - k, y + 30, x - k * .9f, y - 30, col, 9f * z); pen.rect(c, x - k * 1.4f, y - 52, x - k * .5f, y - 30, 0xFFDCEBFF.toInt()) } }
            x += k * 2.1f + r.nextFloat() * 9 }
    }

    /** @param cam where the camera is looking, in fight units. @param hype 0 to 1: how loud the crowd is. */
    fun draw(c: Canvas, cam: Float, view: Float, clock: Float, hype: Float) {
        val off = cam - Fight.WIDE / 2; val beat = clock * 2.1f
        c.save(); c.translate(-wide / 2f - off * .32f, 0f); c.drawBitmap(back, 0f, 0f, soft)
        if (place == Place.SUNSET) wheel(c, 1830f, 330f, clock)
        if (place == Place.LATE) bulbs(c, clock)
        c.restore()
        for (i in 0..5) { // Slow sweeps rather than strobes.
            val x = (i - 2.5f) * 330f - off * .4f; val a = sin(clock * .55f + i * 1.9f) * 26f + (i - 2.5f) * -5f
            beam.shader = shaders[i % 2]; beam.alpha = ((.34f + .3f * sin(clock * 1.3f + i * 2.2f)) * (if (place == Place.SUNSET) 130 else 220) * (.7f + hype * .5f)).toInt().coerceIn(0, 255)
            c.save(); c.translate(x, -20f); c.rotate(a); shape.rewind(); shape.moveTo(-7f, 0f); shape.lineTo(7f, 0f); shape.lineTo(105f, 640f); shape.lineTo(-105f, 640f); shape.close(); c.drawPath(shape, beam); c.restore()
        }
        for (i in 0..2) { val hop = kotlin.math.abs(sin((beat + i * .33f) * PI.toFloat())) * (5f + hype * 13f); val y = FLOOR - 152f + i * 14 - hop + 16; var x = -off * (.5f + i * .1f) - 1800f
            while (x > -view / 2 - 1200) x -= 1200f; while (x < view / 2 + 10) { if (x > -view / 2 - 1200) c.drawBitmap(rows[i], x, y, soft); x += 1200f } }
        c.drawRect(-view / 2 - 20, FLOOR - 36, view / 2 + 20, HIGH + 80, floor)
        pen.rect(c, -view / 2 - 20, FLOOR - 40, view / 2 + 20, FLOOR - 33, fade(INK, .75f))
        for (i in -14..14) { val x = i * 150f - off % 150f; pen.stroke(c, x * .93f, FLOOR - 32, x * 1.25f, HIGH + 60, fade(INK, .22f), 3f) }
        for (y in floatArrayOf(FLOOR - 14, FLOOR + 30)) pen.stroke(c, -view / 2 - 20, y, view / 2 + 20, y, fade(INK, .16f), 2.4f)
        for (i in 0..3) glow.draw(c, (i - 1.5f) * 430 - off * .9f % 430, FLOOR + 32, 250f, 40f, beams[i % 2], .2f + .1f * sin(clock * 1.3f + i))
    }

    private fun wheel(c: Canvas, x: Float, y: Float, clock: Float) {
        val col = 0xFF452A55.toInt()
        pen.stroke(c, x, y, x - 90, 610f, col, 12f); pen.stroke(c, x, y, x + 90, 610f, col, 12f); pen.line.color = col; pen.line.strokeWidth = 8f; c.drawCircle(x, y, 188f, pen.line); pen.line.strokeWidth = 4f; c.drawCircle(x, y, 160f, pen.line)
        for (i in 0..11) { val a = clock * .16f + i * PI.toFloat() / 6; val px = x + cos(a) * 188; val py = y + sin(a) * 188; pen.stroke(c, x, y, px, py, col, 3.4f); pen.fill.color = intArrayOf(0xFFE7584C.toInt(), 0xFFF2B33D.toInt(), 0xFF2F8F7F.toInt())[i % 3]; c.drawRoundRect(px - 15, py + 4, px + 15, py + 32, 8f, 8f, pen.fill); glow.draw(c, px, py, 26f, 26f, 0xFFFFE3A1.toInt(), .7f) }
    }

    private fun bulbs(c: Canvas, clock: Float) {
        for (s in 0..5) { val x0 = s * 400f - 50; var px = x0; var py = 300f
            for (i in 0..12) { val t = i / 12f; val x = x0 + t * 400; val y = 300 + sin(t * PI.toFloat()) * 62; pen.stroke(c, px, py, x, y, 0xFF0E0F26.toInt(), 3f); px = x; py = y
                if (i in 1..11) { val a = .6f + .3f * sin(clock * 2 + i + s * 2f); glow.draw(c, x, y + 10, 30f, 30f, 0xFFFFC765.toInt(), a); pen.dot(c, x, y + 9, 4.4f, 0xFFFFF0CC.toInt()) } } }
    }

    companion object { const val FLOOR = 604f; const val HIGH = 720f }
}
