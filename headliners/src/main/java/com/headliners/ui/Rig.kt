package com.headliners.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.headliners.game.Who
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class Mood { CALM, EFFORT, HIT, GRIN, OUT }

/** Colours for one fighter. The second set is worn when both players choose the same person. */
class Dress(val skin: Int, val top: Int, val under: Int, val trim: Int, val legs: Int, val shoes: Int, val sole: Int, val hair: Int, val prop: Int)

val DRESS = mapOf(
    Who.FLAG to listOf(
        Dress(0xFFC98A5E.toInt(), 0xFF2B2E3B.toInt(), 0xFF4A4E5E.toInt(), 0xFFF4F1EA.toInt(), 0xFF23252F.toInt(), 0xFF1A1B22.toInt(), 0xFFE9E6DF.toInt(), 0xFF2A1D1A.toInt(), 0xFF1E8E4E.toInt()),
        Dress(0xFFC98A5E.toInt(), 0xFF7A2148.toInt(), 0xFFB0406F.toInt(), 0xFFFFE2A8.toInt(), 0xFF35314A.toInt(), 0xFFE9E6DF.toInt(), 0xFFB9B4C4.toInt(), 0xFF2A1D1A.toInt(), 0xFF1E8E4E.toInt())),
    Who.BASS to listOf(
        Dress(0xFFB67A52.toInt(), 0xFFF3EDDD.toInt(), 0xFFFFFFFF.toInt(), 0xFF2D3563.toInt(), 0xFF2E5688.toInt(), 0xFFF7F6F2.toInt(), 0xFFC3C6D0.toInt(), 0xFF1F1818.toInt(), 0xFFB9BDC9.toInt()),
        Dress(0xFFB67A52.toInt(), 0xFF3F7A64.toInt(), 0xFF2A2C38.toInt(), 0xFFE7A33A.toInt(), 0xFF6A5A48.toInt(), 0xFF2A2C38.toInt(), 0xFFE9E6DF.toInt(), 0xFF1F1818.toInt(), 0xFFB9BDC9.toInt())),
    Who.RED to listOf(
        Dress(0xFFD39B70.toInt(), 0xFFD3222F.toInt(), 0xFFA8937C.toInt(), 0xFF22242E.toInt(), 0xFF4B5A72.toInt(), 0xFF2A2C36.toInt(), 0xFFE9E6DF.toInt(), 0xFF1D1716.toInt(), 0xFFE8392B.toInt()),
        Dress(0xFFD39B70.toInt(), 0xFF2B6FD0.toInt(), 0xFFD9CDB6.toInt(), 0xFF22242E.toInt(), 0xFF3A3B46.toInt(), 0xFFE9E6DF.toInt(), 0xFFB9B4C4.toInt(), 0xFF1D1716.toInt(), 0xFFF2A21F.toInt())),
)
val CLOTH = intArrayOf(0xFFF6B81F.toInt(), 0xFF16834A.toInt(), 0xFFF6F4EE.toInt(), 0xFF1D3F94.toInt())

/** Draws the three fighters. Feet are at 0,0, they face right, and they stand about 300 units tall. */
class Rig(private val pen: Pen, private val photos: Map<Who, Bitmap> = emptyMap()) {
    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val place = RectF()

    private class Build(val chest: Float, val waist: Float, val arm: Float, val leg: Float)
    private val builds = mapOf(Who.FLAG to Build(43f, 31f, 15.5f, 19f), Who.BASS to Build(50f, 41f, 18f, 21.5f), Who.RED to Build(45f, 33f, 18f, 17.5f))
    private var kx = 0f
    private var ky = 0f

    /** Places the middle joint of a two-bone limb; [bend] picks which way it folds. */
    private fun joint(x0: Float, y0: Float, x1: Float, y1: Float, a: Float, b: Float, bend: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val d = hypot(dx, dy).coerceIn(1f, a + b - .5f)
        val along = (a * a - b * b + d * d) / (2 * d); val out = sqrt(maxOf(0f, a * a - along * along)) * bend
        val l = maxOf(1f, hypot(dx, dy)); val ux = dx / l; val uy = dy / l
        kx = x0 + ux * along - uy * out; ky = y0 + uy * along + ux * out
    }

    /** @param drift how fast the body is moving, for cloth and hair. @param puff how far the jacket has blown up, 0 to 1. */
    fun draw(c: Canvas, who: Who, pose: Pose, dress: Dress, mood: Mood = Mood.CALM, clock: Float = 0f, drift: Float = 0f, puff: Float = 0f, prop: Boolean = true) {
        val v = pose.v; val b = builds.getValue(who); val hipX = v[0]; val hipY = -v[1]
        c.save()
        if (v[14] != 0f) c.rotate(v[14], hipX, hipY)
        val lean = v[2] * PI.toFloat() / 180
        fun tx(x: Float, y: Float) = hipX + x * cos(lean) - y * sin(lean)
        fun ty(x: Float, y: Float) = hipY + x * sin(lean) + y * cos(lean)
        val chestX = tx(0f, -80f); val chestY = ty(0f, -80f)
        val farS = b.chest * .52f; val nearS = -b.chest * .62f

        arm(c, who, dress, b, tx(farS, -78f), ty(farS, -78f), chestX + v[6], chestY - v[7], false, clock, drift, prop, puff)
        leg(c, who, dress, b, hipX + 11, hipY + 2, v[10], -v[11], v[13], false)
        leg(c, who, dress, b, hipX - 12, hipY + 2, v[8], -v[9], v[12], true)

        c.save(); c.translate(hipX, hipY); c.rotate(v[2])
        val fat = 1f + puff * .42f
        c.save(); c.scale(fat, 1f + puff * .08f)
        when (who) { Who.FLAG -> flagTorso(c, dress); Who.BASS -> bassTorso(c, dress); Who.RED -> redTorso(c, dress) }
        c.restore()
        val raised = v[5] > 46f // An arm held high goes behind the face, not across it.
        if (raised) { c.save(); c.rotate(-v[2]); c.translate(-hipX, -hipY); arm(c, who, dress, b, tx(nearS, -76f), ty(nearS, -76f), chestX + v[4], chestY - v[5], true, clock, drift, prop, puff); c.restore() }
        c.translate(9f, -128f); c.rotate(v[3] * .8f - v[2] * .55f, 0f, 30f); c.scale(1.08f, 1.08f)
        head(c, who, dress, mood)
        c.restore()
        if (who == Who.FLAG && prop) scarf(c, tx(-8f, -88f), ty(-8f, -88f), clock, drift)

        if (!raised) arm(c, who, dress, b, tx(nearS, -76f), ty(nearS, -76f), chestX + v[4], chestY - v[5], true, clock, drift, prop, puff)
        c.restore()
    }

    // ---- limbs ----

    private fun arm(c: Canvas, who: Who, d: Dress, b: Build, sx: Float, sy: Float, hx0: Float, hy0: Float, near: Boolean, clock: Float, drift: Float, prop: Boolean, puff: Float) {
        var hx = hx0; var hy = hy0; val l = hypot(hx - sx, hy - sy); val most = 101f + if (l > 100f) minOf(14f, (l - 100f) * .3f) else 0f // A little stretch sells a punch.
        if (l > most) { hx = sx + (hx - sx) / l * most; hy = sy + (hy - sy) / l * most }
        joint(sx, sy, hx, hy, 52f, 50f + maxOf(0f, most - 101f), 1f)
        val ex = kx; val ey = ky; val r = b.arm * (1 + puff * .7f); val k = if (near) 0f else .26f
        val skin = shade(d.skin, k); val sleeve = shade(if (who == Who.BASS) d.trim else d.top, k)
        val under = shade(d.trim, k)
        val a = r * .78f; val w = r * .6f; val o = 3.4f
        // The forearm.
        pen.bone(c, ex, ey, a + o, hx, hy, w + o, INK)
        val fore = when (who) { Who.RED -> under; Who.BASS -> sleeve; else -> skin }
        pen.bone(c, ex, ey, a, hx, hy, w, shade(fore, .3f)); pen.bone(c, ex - 1.5f, ey - 2.5f, a * .7f, hx - 1f, hy - 2f, w * .68f, fore)
        fun at(t: Float) = floatArrayOf(ex + (hx - ex) * t, ey + (hy - ey) * t)
        val nx = -(hy - ey) / 50f; val ny = (hx - ex) / 50f
        fun band(t: Float, col: Int, wide: Float) { val q = at(t); val s = a + (w - a) * t + 1f; pen.stroke(c, q[0] - nx * s, q[1] - ny * s, q[0] + nx * s, q[1] + ny * s, INK, wide + 3f); pen.stroke(c, q[0] - nx * s, q[1] - ny * s, q[0] + nx * s, q[1] + ny * s, col, wide) }
        // The hand.
        val ax = (hx - ex) / 50f; val ay = (hy - ey) / 50f; val px = hx + ax * 9; val py = hy + ay * 9
        pen.dot(c, px, py, 14.2f + o, INK); pen.dot(c, px, py, 14.2f, shade(skin, .28f)); pen.dot(c, px - 1.5f, py - 2.5f, 11.4f, skin)
        for (i in -1..1) { val q = i * 5.6f; pen.stroke(c, px + ax * 7 + nx * q, py + ay * 7 + ny * q, px + ax * 12.5f + nx * q, py + ay * 12.5f + ny * q, shade(skin, .62f), 1.9f) }
        when (who) {
            Who.FLAG -> { band(.52f, 0xFF3A3C49.toInt(), 4f); if (near) { band(.72f, 0xFFE0313A.toInt(), 6f); val q = at(.72f); pen.stroke(c, q[0], q[1] + 8, q[0] - 3 - drift * .5f, q[1] + 24, INK, 7f); pen.stroke(c, q[0], q[1] + 8, q[0] - 3 - drift * .5f, q[1] + 24, 0xFFE0313A.toInt(), 4f) } }
            Who.BASS -> if (near) { band(.86f, 0xFFE0313A.toInt(), 5f) } else { band(.86f, d.prop, 7f); val q = at(.86f); pen.dot(c, q[0], q[1], 7.5f, INK); pen.dot(c, q[0], q[1], 5.4f, 0xFF39405A.toInt()) }
            Who.RED -> band(.97f, shade(under, .3f), 3f)
        }
        // The upper sleeve goes over the top.
        pen.bone(c, sx, sy, r + o, ex, ey, r * .86f + o, INK); pen.bone(c, sx, sy, r, ex, ey, r * .86f, shade(sleeve, .32f)); pen.bone(c, sx - 1.5f, sy - 3f, r * .74f, ex - 1.5f, ey - 2.5f, r * .6f, sleeve)
        if (who == Who.RED) for (t in floatArrayOf(.18f, .52f, .86f)) { // Quilting.
            val qx = sx + (ex - sx) * t; val qy = sy + (ey - sy) * t; val mx = -(ey - sy) / 52f; val my = (ex - sx) / 52f; val s = r * .95f
            pen.stroke(c, qx - mx * s, qy - my * s, qx + mx * s, qy + my * s, shade(d.top, .55f), 2.6f)
        }
        if (who == Who.FLAG) { val mx = -(ey - sy) / 52f; val my = (ex - sx) / 52f; val s = r * .9f; pen.stroke(c, ex - mx * s, ey - my * s, ex + mx * s, ey + my * s, INK, 9f); pen.stroke(c, ex - mx * s, ey - my * s, ex + mx * s, ey + my * s, shade(d.under, k), 5.5f) }
        if (who == Who.RED && near && prop) bucket(c, px, py, 1f, d.prop, (-drift * 2.2f + sin(clock * 5.2f) * 3f - ax * 26f).coerceIn(-80f, 80f))
    }

    private val shoe = path("M -15 -20 C -16 -8 -18 -2 -17 1 L 31 1 C 33 -8 26 -12 15 -15 L 9 -24 Z")

    private fun leg(c: Canvas, who: Who, d: Dress, b: Build, hx: Float, hy: Float, fx0: Float, fy0: Float, tilt: Float, near: Boolean) {
        var ax = fx0; var ay = fy0 - 16f; val l = hypot(ax - hx, ay - hy); val most = 138f
        if (l > most) { ax = hx + (ax - hx) / l * most; ay = hy + (ay - hy) / l * most }
        joint(hx, hy, ax, ay, 70f, 68f + .5f, -1f)
        val ex = kx; val ey = ky; val col = shade(d.legs, if (near) 0f else .3f); val r = b.leg; val o = 3.4f; val cuff = r * if (who == Who.BASS) .66f else .56f
        // Shoes stay level on the ground and follow the shin in the air.
        c.save(); c.translate(ax, ay + 16f); c.rotate(tilt)
        val boot = shade(d.shoes, if (near) 0f else .26f)
        pen.both(c, shoe, boot, 6.6f); c.save(); c.clipPath(shoe); pen.rect(c, -30f, -4.5f, 40f, 4f, shade(d.sole, if (near) 0f else .26f)); pen.stroke(c, -20f, -5.5f, 36f, -5.5f, INK, 1.6f)
        if (who == Who.BASS) { pen.stroke(c, 4f, -9f, 22f, -8f, shade(boot, .35f), 2.2f) } else pen.stroke(c, 2f, -17f, 10f, -13f, shade(d.sole, .2f), 2f)
        c.restore(); c.restore()
        pen.bone(c, hx, hy, r + o, ex, ey, r * .8f + o, INK); pen.bone(c, ex, ey, r * .8f + o, ax, ay, cuff + o, INK)
        val dark = shade(col, .34f)
        pen.bone(c, ex, ey, r * .8f, ax, ay, cuff, dark); pen.bone(c, hx, hy, r, ex, ey, r * .8f, dark)
        pen.bone(c, ex - 2, ey - 1, r * .52f, ax - 2, ay, cuff * .62f, col); pen.bone(c, hx - 2, hy, r * .72f, ex - 2, ey - 2, r * .52f, col)
        val sx = (ax - ex) / 68f; val sy = (ay - ey) / 68f; val tx = (ex - hx) / 70f; val ty = (ey - hy) / 70f
        if (who == Who.BASS) { // Cargo pocket, lying along the thigh.
            c.save(); c.translate(hx + (ex - hx) * .66f, hy + (ey - hy) * .66f); c.rotate((atan2(ty, tx) * 180 / PI).toFloat() - 90f)
            pen.fill.color = INK; c.drawRoundRect(-15.5f, -15.5f, 8.5f, 17.5f, 4f, 4f, pen.fill); pen.fill.color = mix(col, 0xFFFFFFFF.toInt(), .06f); c.drawRoundRect(-13f, -13f, 6f, 15f, 3f, 3f, pen.fill); pen.stroke(c, -13f, -4f, 6f, -4f, dark, 2.6f)
            c.restore()
            pen.stroke(c, ax - sy * cuff - sx * 4, ay + sx * cuff - sy * 4, ax + sy * cuff - sx * 4, ay - sx * cuff - sy * 4, shade(col, .5f), 3f)
        }
        if (who == Who.RED) for (i in 0..2) { val t = .25f + i * .24f; pen.oval(c, hx + (ex - hx) * t - 4 + i * 3, hy + (ey - hy) * t, 6f, 3.4f, fade(0xFFB9C6DA.toInt(), .3f)); pen.oval(c, ex + (ax - ex) * t + 1 - i * 2, ey + (ay - ey) * t, 4.6f, 3f, fade(0xFFB9C6DA.toInt(), .26f)) }
        pen.stroke(c, ex + sx * 3 - 7, ey + sy * 3 + 1, ex + sx * 3 + 6, ey + sy * 3 + 3, shade(col, .5f), 2.2f)
        if (who == Who.FLAG && near) { pen.line.color = INK; pen.line.strokeWidth = 3f; c.drawArc(hx - 19, hy + 2, hx - 1, hy + 24, -20f, 300f, false, pen.line) } // Key coil.
    }

    // ---- bodies: hips at 0,0 and shoulders at -88 ----

    private val flagBody = path("M -38 -84 C -44 -60 -36 -34 -34 -2 L -36 14 C -14 22 14 22 35 14 L 33 -4 C 36 -34 44 -60 37 -82 C 24 -96 -20 -98 -38 -84 Z")
    private val flagV = path("M -7 -96 L 11 -50 L 25 -94 Z")
    private val flagShade = path("M -40 -90 C -46 -60 -38 -30 -40 20 L -14 24 C -22 -6 -20 -40 -26 -66 Z")
    private val pipeA = path("M 11 -50 C 9 -30 8 -10 9 20"); private val pipeB = path("M 27 -90 C 22 -56 17 -24 18 20")
    private val chain = path("M -2 -90 C 4 -74 9 -64 12 -60 C 15 -66 20 -78 22 -90")
    private val lapelA = path("M -9 -97 L -16 -78 L 2 -66 L 11 -50 L -3 -92 Z"); private val lapelB = path("M 25 -96 L 34 -78 L 22 -66 L 12 -50 L 20 -92 Z")

    private fun flagTorso(c: Canvas, d: Dress) {
        neck(c, d)
        pen.both(c, flagBody, d.top, 6.8f)
        c.save(); c.clipPath(flagBody)
        pen.fill(c, flagShade, shade(d.top, .38f)); pen.fill(c, flagV, shade(d.skin, .12f))
        pen.stroke(c, 10f, -76f, 11f, -58f, shade(d.skin, .4f), 2f)
        pen.line(c, chain, 0xFFDADDE8.toInt(), 1.9f)
        pen.line(c, pipeA, d.trim, 2.8f); pen.line(c, pipeB, d.trim, 2.8f)
        pen.stroke(c, -22f, -26f, -6f, -20f, shade(d.top, .5f), 2.4f); pen.stroke(c, -24f, -8f, -4f, -6f, shade(d.top, .5f), 2.4f)
        c.restore()
        pen.both(c, lapelA, d.under, 3.6f); pen.both(c, lapelB, d.under, 3.6f)
    }

    private val bassBody = path("M -45 -82 C -52 -56 -48 -28 -43 -2 L -42 14 C -16 24 18 24 42 13 L 42 -4 C 49 -32 52 -58 43 -80 C 28 -96 -26 -98 -45 -82 Z")
    private val teeShade = path("M -14 -90 C -20 -50 -20 -20 -16 26 L 0 26 C -6 -10 -6 -50 0 -88 Z")
    private val coatA = path("M -4 -97 C -20 -98 -40 -92 -46 -80 C -54 -50 -48 -20 -45 16 L -19 21 C -24 -12 -22 -44 -15 -70 L 0 -84 Z")
    private val coatB = path("M 24 -97 C 34 -94 42 -88 45 -78 C 53 -50 47 -20 44 15 L 33 18 C 36 -16 37 -46 33 -70 L 20 -84 Z")
    private val navyA = path("M -60 -100 L -30 -100 C -34 -70 -38 -50 -40 24 L -60 24 Z")

    private fun bassTorso(c: Canvas, d: Dress) {
        neck(c, d)
        pen.both(c, bassBody, d.under, 6.8f)
        c.save(); c.clipPath(bassBody)
        pen.fill(c, teeShade, shade(d.under, .16f))
        pen.stroke(c, 2f, -16f, 24f, -10f, shade(d.under, .22f), 2.4f); pen.stroke(c, 6f, -2f, 22f, 0f, shade(d.under, .22f), 2.4f); pen.stroke(c, 14f, -52f, 26f, -56f, shade(d.under, .18f), 2.2f)
        c.restore()
        for (p in listOf(coatA, coatB)) { pen.both(c, p, d.top, 5f) }
        c.save(); c.clipPath(coatA); pen.fill(c, navyA, d.trim); pen.stroke(c, -31f, -96f, -40f, 20f, INK, 2.4f); c.restore()
        for (y in floatArrayOf(-62f, -34f, -6f)) { pen.dot(c, -23f - (y + 62) * -.0f, y, 2.9f, INK); pen.dot(c, 38f, y, 2.6f, INK) }
        pen.line(c, chain, 0xFFE4C67A.toInt(), 2.1f)
    }

    private val redBody = path("M -41 -84 C -50 -58 -45 -28 -41 0 L -41 13 C -16 21 16 21 39 13 L 39 -2 C 45 -30 49 -58 41 -82 C 28 -97 -24 -99 -41 -84 Z")
    private val redTee = path("M 6 -96 C 8 -60 6 -20 9 24 L 25 22 C 25 -20 27 -60 23 -96 Z")
    private val seams = path("M -50 0 Q -22 6 6 0 M 24 0 Q 37 6 50 0"); private val shine = path("M -20 6.5 Q -9 11 1 6.5 M 28 6.5 Q 37 11 45 6.5")
    private val redShade = path("M -60 -100 L -30 -100 C -36 -60 -30 -20 -30 26 L -60 26 Z")
    private val collarA = path("M 5 -78 L -19 -88 C -20 -100 -16 -106 -9 -109 L 5 -92 Z"); private val collarB = path("M 23 -78 L 35 -88 C 35 -98 32 -104 28 -106 L 21 -92 Z")

    private fun redTorso(c: Canvas, d: Dress) {
        neck(c, d)
        pen.both(c, redBody, d.top, 7.4f)
        c.save(); c.clipPath(redBody)
        pen.fill(c, redShade, shade(d.top, .34f))
        for (i in 0..5) { val y = -78f + i * 16
            c.save(); c.translate(0f, y); pen.line(c, seams, shade(d.top, .55f), 2.8f); pen.line(c, shine, mix(d.top, 0xFFFFFFFF.toInt(), .3f), 2.4f); c.restore() }
        pen.fill(c, redTee, d.under); pen.stroke(c, 10f, -84f, 12f, 20f, shade(d.under, .3f), 5f)
        pen.stroke(c, 6f, -96f, 9f, 24f, INK, 3f); pen.stroke(c, 24f, -96f, 25f, 24f, INK, 3f)
        c.restore()
        pen.both(c, collarA, d.top, 4.4f); pen.both(c, collarB, d.top, 4.4f)
        pen.fill.color = INK; c.drawRoundRect(-32f, -66f, -17f, -46f, 4f, 4f, pen.fill); pen.stroke(c, -27f, -58f, -22f, -54f, 0xFFF4F1EA.toInt(), 2.4f)
    }

    private fun neck(c: Canvas, d: Dress) { pen.bone(c, 4f, -84f, 17.4f, 7f, -108f, 15.4f, INK); pen.bone(c, 4f, -84f, 14f, 7f, -108f, 12f, shade(d.skin, .34f)) }

    // ---- heads, about 80 units tall and drawn round 0,0 ----

    private val face = path("M -28 -18 C -30 0 -28 13 -23 23 C -16 36 -2 45 10 44 C 22 43 29 32 31 18 C 33 6 34 -6 31 -20 C 26 -40 -24 -42 -28 -18 Z")
    private val jawShade = path("M -30 -22 C -32 4 -28 20 -20 30 C -12 40 0 48 12 46 C 2 40 -10 30 -15 16 C -18 4 -17 -10 -18 -24 Z")
    private val nose = path("M 15 1 C 18 8 23 12 21 15 C 18 18 12 17 9 14")
    private val ear = path("M -26 -6 C -38 -12 -40 2 -35 9 C -32 15 -26 14 -25 9 Z")
    private val farEar = path("M 31 -5 C 38 -9 39 3 35 9 C 33 12 30 12 30 8 Z")
    private val beard = path("M -29 -6 C -29 10 -26 20 -21 27 C -14 39 -2 47 11 46 C 24 45 31 33 32 18 L 32 4 C 29 10 28 15 25 17 C 20 14 8 14 3 18 C -8 20 -18 14 -21 -6 Z")
    private val bigBeard = path("M -30 -8 C -31 12 -28 24 -23 32 C -15 46 -2 55 12 54 C 26 52 33 38 34 20 L 33 0 C 31 9 29 14 26 17 C 20 13 8 13 2 18 C -8 20 -18 12 -21 -8 Z")
    private val stash = path("M 2 21 C 8 15 14 17 16 18 C 19 16 25 17 28 21 C 24 21 20 20 16 21 C 10 20 6 21 2 21 Z")
    private val mouths = mapOf(
        Mood.CALM to path("M 6 28 C 12 31 20 31 25 27"), Mood.GRIN to path("M 3 24 C 11 27 20 27 27 23 C 26 34 21 37 15 37 C 9 37 5 32 3 24 Z"),
        Mood.EFFORT to path("M 5 25 C 12 23 20 23 26 25 L 25 33 C 19 35 11 35 6 33 Z"), Mood.HIT to path("M 9 26 C 13 22 21 22 23 27 C 24 36 20 40 15 40 C 10 40 7 33 9 26 Z"),
        Mood.OUT to path("M 6 32 C 11 27 19 27 25 32"))

    private val flagHair = path("M -31 -8 C -35 -22 -35 -34 -31 -42 C -36 -46 -33 -55 -26 -56 C -26 -63 -16 -67 -10 -63 C -6 -71 6 -71 10 -65 C 16 -70 27 -67 28 -60 C 36 -59 39 -51 35 -46 C 40 -41 38 -33 35 -29 C 33 -24 34 -18 32 -14 C 31 -24 28 -30 22 -33 C 10 -37 -8 -36 -17 -31 C -23 -27 -24 -18 -25 -8 Z")
    private val flagFade = path("M -31 -12 C -34 -24 -33 -34 -28 -42 L -15 -33 C -22 -28 -23 -16 -24 4 L -29 2 Z")
    private val flagLocks = listOf(path("M -22 -40 C -24 -50 -18 -56 -12 -56"), path("M -8 -40 C -10 -50 -4 -60 4 -60"), path("M 6 -40 C 6 -50 12 -58 19 -58"), path("M 20 -37 C 20 -46 24 -52 30 -51"))

    private val bassHair = path("M -30 -4 C -35 -20 -35 -36 -24 -46 C -12 -56 18 -57 27 -46 C 36 -38 36 -24 33 -8 C 32 -18 30 -25 26 -29 C 12 -34 -6 -33 -16 -29 C -23 -26 -24 -16 -24 -4 Z")

    private val redHair = path("M -31 -2 C -37 -18 -38 -36 -29 -46 C -24 -58 -6 -65 8 -61 C 22 -62 36 -54 37 -42 C 41 -36 40 -26 35 -18 C 34 -25 31 -29 26 -31 C 24 -27 18 -26 13 -28 C 8 -25 -2 -25 -8 -28 C -14 -26 -19 -25 -22 -26 C -24 -18 -23 -10 -25 -2 Z")
    private val redLocks = listOf(path("M -20 -34 C -12 -48 4 -54 20 -52"), path("M -6 -32 C 4 -44 18 -48 31 -44"), path("M 14 -31 C 20 -38 28 -40 35 -36"))

    /** A real face if there is a photograph of one, untouched, and a drawn one otherwise. */
    fun head(c: Canvas, who: Who, d: Dress, mood: Mood) {
        val photo = photos[who]
        if (photo != null) {
            val tall = 122f; val wide = tall * photo.width / photo.height; place.set(4f - wide / 2, 54f - tall, 4f + wide / 2, 54f)
            c.drawBitmap(photo, null, place, smooth); return stars(c, mood)
        }
        pen.both(c, farEar, shade(d.skin, .3f), 5.6f)
        pen.both(c, face, d.skin, 6.4f)
        c.save(); c.clipPath(face); pen.fill(c, jawShade, shade(d.skin, .24f)); pen.oval(c, 16f, -26f, 14f, 6f, mix(d.skin, 0xFFFFFFFF.toInt(), .16f)); c.restore()
        when (who) {
            Who.FLAG -> { c.save(); c.clipPath(face); pen.fill(c, beard, fade(d.hair, .5f)); pen.fill(c, flagFade, fade(d.hair, .62f)); c.restore(); pen.fill(c, stash, fade(d.hair, .8f)) }
            Who.BASS -> { pen.both(c, bigBeard, d.hair, 4.4f); pen.line(c, path("M -16 24 C -8 38 2 44 12 45"), mix(d.hair, 0xFFFFFFFF.toInt(), .16f), 2.6f); pen.fill(c, stash, d.hair) }
            Who.RED -> { c.save(); c.clipPath(face); pen.fill(c, beard, fade(d.hair, .27f)); c.restore(); pen.fill(c, stash, fade(d.hair, .5f)) }
        }
        pen.both(c, ear, d.skin, 5f); pen.line(c, path("M -34 0 C -33 -4 -29 -4 -29 1 C -29 5 -31 5 -31 8"), shade(d.skin, .5f), 2f)
        mouth(c, who, d, mood)
        // Noses catch the light down one side.
        pen.line(c, nose, shade(d.skin, .74f), 2.8f); pen.stroke(c, 17f, 3f, 18f, 10f, mix(d.skin, 0xFFFFFFFF.toInt(), .28f), 2.6f)
        when (who) {
            Who.FLAG -> { pen.both(c, flagHair, d.hair, 5f); for (l in flagLocks) pen.line(c, l, mix(d.hair, 0xFFFFFFFF.toInt(), .22f), 2.8f); brows(c, d, mood, -17f); clubmasters(c) }
            Who.BASS -> { pen.both(c, bassHair, d.hair, 5f); pen.line(c, path("M -20 -40 C -8 -50 12 -50 22 -44"), mix(d.hair, 0xFFFFFFFF.toInt(), .18f), 3f); brows(c, d, mood, -17f); squares(c) }
            Who.RED -> { eyes(c, mood); pen.both(c, redHair, d.hair, 5f); for (l in redLocks) pen.line(c, l, mix(d.hair, 0xFFFFFFFF.toInt(), .24f), 2.8f); brows(c, d, mood, -19f); slipped(c, mood) }
        }
        stars(c, mood)
    }

    private fun stars(c: Canvas, mood: Mood) {
        if (mood == Mood.OUT) for (i in 0..2) pen.dot(c, -26f + i * 28, -76f - (i % 2) * 8, 4.5f, 0xFFFFD84A.toInt())
    }

    private fun mouth(c: Canvas, who: Who, d: Dress, mood: Mood) {
        val m = if (mood == Mood.CALM && who == Who.BASS) Mood.GRIN else mood; val p = mouths.getValue(m)
        when (m) {
            Mood.CALM -> { pen.line(c, p, shade(d.skin, .8f), 3f); pen.stroke(c, 12f, 34f, 19f, 34f, shade(d.skin, .36f), 2.6f) }
            Mood.OUT -> pen.line(c, p, INK, 3f)
            Mood.HIT -> { pen.both(c, p, 0xFF5A1822.toInt(), 3.6f); pen.oval(c, 15f, 36f, 5f, 3f, 0xFFD9606A.toInt()) }
            else -> { pen.both(c, p, 0xFFF9F6F0.toInt(), 3.4f); if (m == Mood.EFFORT) { pen.stroke(c, 6f, 29f, 25f, 29f, INK, 1.6f); for (x in floatArrayOf(11f, 16f, 21f)) pen.stroke(c, x, 25f, x, 33f, INK, 1.2f) } }
        }
    }

    private fun brows(c: Canvas, d: Dress, mood: Mood, y: Float) {
        val a = when (mood) { Mood.EFFORT -> 4f; Mood.HIT, Mood.OUT -> -4f; else -> 0f }
        pen.stroke(c, -11f, y - a * .5f, 8f, y - 1f + a, d.hair, 5f); pen.stroke(c, 18f, y - 1f + a, 29f, y - a * .5f, d.hair, 4.6f)
    }

    private val clubA = path("M -12 -11 L 10 -11 C 11 2 6 10 -2 10 C -10 10 -13 2 -12 -11 Z"); private val clubB = path("M 17 -11 L 33 -11 C 34 2 30 9 25 9 C 19 9 16 2 17 -11 Z")
    private fun clubmasters(c: Canvas) {
        pen.stroke(c, -31f, -7f, -12f, -9f, 0xFFD9C38C.toInt(), 3f)
        for (p in listOf(clubA, clubB)) { pen.line(c, p, 0xFFC9CCD6.toInt(), 3.4f); pen.fill(c, p, 0xFF12141D.toInt()) }
        pen.stroke(c, -14f, -11f, 11f, -11f, 0xFF16322E.toInt(), 6.4f); pen.stroke(c, 17f, -11f, 34f, -11f, 0xFF16322E.toInt(), 6.4f); pen.stroke(c, 10f, -7f, 17f, -7f, 0xFFD9C38C.toInt(), 2.6f)
        glint(c, -7f, -4f); glint(c, 21f, -4f)
    }

    private val sqA = path("M -14 -12 L 11 -10 L 9 6 C 4 9 -6 9 -10 6 Z"); private val sqB = path("M 17 -10 L 35 -12 L 32 6 C 28 9 22 9 19 6 Z")
    private fun squares(c: Canvas) {
        pen.stroke(c, -31f, -6f, -13f, -9f, INK, 7f); pen.stroke(c, -31f, -6f, -13f, -9f, 0xFF7C818C.toInt(), 4f)
        for (p in listOf(sqA, sqB)) { pen.line(c, p, INK, 8f); pen.line(c, p, 0xFF7C818C.toInt(), 4.6f); pen.fill(c, p, 0xFF14151D.toInt()) }
        pen.stroke(c, 11f, -8f, 17f, -8f, 0xFF7C818C.toInt(), 4f)
        glint(c, -7f, -3f); glint(c, 21f, -3f)
    }

    private fun eyes(c: Canvas, mood: Mood) {
        if (mood == Mood.HIT || mood == Mood.OUT) { pen.stroke(c, -8f, -8f, 5f, -6f, INK, 3f); pen.stroke(c, 20f, -6f, 29f, -8f, INK, 3f); return }
        for ((x, w) in listOf(-1f to 7.6f, 24f to 5.6f)) { pen.oval(c, x, -8f, w, 5.2f, 0xFFF8F4EC.toInt()); pen.dot(c, x + 2f, -7.6f, 3.9f, 0xFF3A2218.toInt()); pen.dot(c, x + 3f, -9f, 1.2f, -1); pen.stroke(c, x - w, -9.5f, x + w, -11f, INK, 3f) }
    }

    /** He wears his down his nose. */
    private val slipA = path("M -13 -2 L 11 1 C 11 13 6 18 -2 17 C -10 16 -13 8 -13 -2 Z"); private val slipB = path("M 17 2 L 34 2 C 34 13 30 18 25 17 C 19 17 17 10 17 2 Z")
    private fun slipped(c: Canvas, mood: Mood) {
        c.save(); if (mood == Mood.HIT) c.rotate(-9f)
        pen.stroke(c, -31f, -7f, -13f, 0f, INK, 5f)
        for (p in listOf(slipA, slipB)) { pen.line(c, p, INK, 5.6f); pen.fill(c, p, 0xFF1C1D27.toInt()) }
        pen.stroke(c, -14f, -1f, 12f, 2f, INK, 6f); pen.stroke(c, 16f, 3f, 35f, 2f, INK, 6f)
        glint(c, -7f, 6f); glint(c, 21f, 7f)
        c.restore()
    }

    private fun glint(c: Canvas, x: Float, y: Float) { pen.stroke(c, x, y + 4, x + 5, y - 3, 0xFFEAF2FF.toInt(), 2.6f); pen.stroke(c, x + 5, y + 4, x + 8, y, fade(0xFFEAF2FF.toInt(), .6f), 1.6f) }

    // ---- things they carry ----

    /** The flag tied at the neck: a knot, and a tail that trails behind. */
    private fun scarf(c: Canvas, x: Float, y: Float, clock: Float, drift: Float) {
        ribbon(c, x - 12, y + 4, x - 62 - drift * 3.4f, y + 34 - kotlin.math.abs(drift) * 1.6f + sin(clock * 4) * 4, 25f, clock, .7f)
        c.save(); c.translate(x + 6, y - 6); pen.line(c, band, INK, 6.4f); c.clipPath(band)
        for (i in 0..3) pen.line(c, folds[i], CLOTH[i], 8f)
        c.restore()
        pen.dot(c, x - 13, y + 1, 12.5f, INK); pen.dot(c, x - 13, y + 1, 9.6f, 0xFFF6F4EE.toInt()); pen.stroke(c, x - 17, y - 3, x - 10, y + 5, 0xFFB9BCCB.toInt(), 2.2f)
        for (s in intArrayOf(-1, 1)) pen.stroke(c, x - 13, y + 10, x - 13 + s * 5 - drift * .6f, y + 34, 0xFFF6F4EE.toInt(), 2.4f)
    }

    private val band = path("M -20 -6 C -6 10 18 14 38 0 L 36 12 C 20 30 -8 26 -24 10 Z")
    private val folds = List(4) { path("M -30 ${-8 + it * 7} C -6 ${8 + it * 7} 18 ${12 + it * 7} 44 ${-4 + it * 7}") }
    private val edge = Path()
    private val flat = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A striped cloth strip from one point to another, rippling more towards the loose end. */
    fun ribbon(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, wide: Float, clock: Float, wild: Float = 1f) {
        val d = maxOf(1f, hypot(x1 - x0, y1 - y0)); val nx = -(y1 - y0) / d; val ny = (x1 - x0) / d; val n = 12
        fun px(t: Float, o: Float): Float { val w = sin(t * 7f - clock * 9f) * 11f * t * wild + o * (.55f + .45f * t); return x0 + (x1 - x0) * t + nx * w }
        fun py(t: Float, o: Float): Float { val w = sin(t * 7f - clock * 9f) * 11f * t * wild + o * (.55f + .45f * t); return y0 + (y1 - y0) * t + ny * w }
        fun strip(a: Float, b: Float) { edge.rewind(); for (i in 0..n) { val t = i / n.toFloat(); if (i == 0) edge.moveTo(px(t, a), py(t, a)) else edge.lineTo(px(t, a), py(t, a)) }; for (i in n downTo 0) { val t = i / n.toFloat(); edge.lineTo(px(t, b), py(t, b)) }; edge.close() }
        val side = if (ny >= 0) 1f else -1f
        strip(-wide / 2, wide / 2); pen.line(c, edge, INK, 6.6f)
        for (i in 0..3) { val a = (-wide / 2 + wide * i / 4) * side; strip(a, a + wide / 4 * side + .6f * side); flat.color = CLOTH[i]; c.drawPath(edge, flat) }
    }

    private val pail = path("M -23 0 L 23 0 L 17 42 C 8 46 -8 46 -17 42 Z")

    /** Hangs from the hand at x,y. */
    fun bucket(c: Canvas, x: Float, y: Float, z: Float, col: Int, swing: Float, full: Boolean = true) {
        c.save(); c.translate(x, y); c.rotate(swing); c.scale(z, z)
        pen.line.color = INK; pen.line.strokeWidth = 7f; c.drawArc(-22f, 0f, 22f, 56f, 180f, 180f, false, pen.line); pen.line.color = 0xFFF6F4EE.toInt(); pen.line.strokeWidth = 3.6f; c.drawArc(-22f, 0f, 22f, 56f, 180f, 180f, false, pen.line)
        c.translate(0f, 28f); pen.both(c, pail, shade(col, .26f), 6.6f)
        c.save(); c.clipPath(pail); pen.rect(c, -11f, 0f, 30f, 50f, col); pen.stroke(c, 10f, 10f, 8f, 36f, mix(col, -1, .5f), 4f); c.restore()
        pen.oval(c, 0f, 0f, 26f, 8.6f, INK); pen.oval(c, 0f, 0f, 22.6f, 5.8f, if (full) 0xFF8FD6F2.toInt() else shade(col, .5f)); if (full) pen.stroke(c, -10f, -1f, 4f, -2f, -1, 2.2f)
        c.restore()
    }
}
