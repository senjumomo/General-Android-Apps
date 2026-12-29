package com.longebb.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.longebb.game.*
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Panels, meters and buttons. Units are 1/400 of the screen height. */
class Hud(private val scene: Scene, private val face: Typeface) {
    class Hit(val box: RectF, val id: String)

    val hits = ArrayList<Hit>()
    var w = 800f
    /** Clear of the camera cutout on either side. */
    var inset = 16f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val r = RectF()

    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, max: Float = 9999f, halo: Int = 0) {
        txt.textSize = size; txt.color = color; txt.textAlign = align
        val wide = txt.measureText(s)
        if (wide > max) txt.textSize = size * max / wide
        if (halo != 0) {
            txt.style = Paint.Style.STROKE; txt.strokeWidth = 4f; txt.strokeJoin = Paint.Join.ROUND; txt.color = halo
            c.drawText(s, x, y, txt)
            txt.style = Paint.Style.FILL; txt.color = color
        }
        c.drawText(s, x, y, txt)
    }

    /** A cut-paper label: uneven corners, thick key line, colour a touch off-register. */
    fun card(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, color: Int, line: Float = 2.4f, seed: Int = 0) {
        fun j(i: Int) = (World.hash(i, seed, 77) - .5f) * 4.5f
        val path = Path().apply {
            moveTo(x0 + j(1), y0 + j(2)); lineTo((x0 + x1) / 2, y0 + j(3)); lineTo(x1 + j(4), y0 + j(5))
            lineTo(x1 + j(6), y1 + j(7)); lineTo((x0 + x1) / 2, y1 + j(8)); lineTo(x0 + j(9), y1 + j(10)); close()
        }
        p.style = Paint.Style.FILL; p.color = Ink.LINE
        c.save(); c.translate(1.8f, 2.4f); c.drawPath(path, p); c.restore()
        p.color = color; c.drawPath(path, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = line; p.strokeJoin = Paint.Join.ROUND; p.color = Ink.LINE; c.drawPath(path, p)
        p.style = Paint.Style.FILL
    }

    private fun hit(x0: Float, y0: Float, x1: Float, y1: Float, id: String) { hits += Hit(RectF(x0, y0, x1, y1), id) }

    private fun picture(c: Canvas, i: Item, x: Float, y: Float, size: Float, alpha: Int = 255) {
        c.save(); c.translate(x, y); c.scale(size / 52, size / 52); scene.put(c, scene.blocks.item(i), 0f, 0f, alpha); c.restore()
    }

    fun button(c: Canvas, label: String, x: Float, y: Float, wide: Float, id: String, color: Int = Ink.CORAL, high: Float = 44f) {
        card(c, x - wide / 2, y - high / 2, x + wide / 2, y + high / 2, color, 3f, id.hashCode())
        text(c, label, x, y + 7.5f, 22f, if (color == Ink.PAPER || color == Ink.MUSTARD) Ink.LINE else Ink.PAPER, Paint.Align.CENTER, wide - 14)
        hit(x - wide / 2 - 4, y - high / 2 - 4, x + wide / 2 + 4, y + high / 2 + 4, id)
    }

    // ---- playing ----

    fun play(c: Canvas, s: Sim, t: Float, stick: FloatArray?, held: Boolean, open: Boolean, selected: Int) {
        gauge(c, 0, "Health", s.health, Ink.CORAL, t); gauge(c, 1, "Belly", s.belly, Ink.MUSTARD, t); gauge(c, 2, "Dry", s.dry, Ink.MINT, t)
        tideChart(c, s)
        text(c, s.goal(), w / 2, 76f, 16f, Ink.PAPER, Paint.Align.CENTER, halo = Ink.LINE)
        if (s.messageAge < 2.6f && !open) {
            txt.textSize = 18f
            val half = txt.measureText(s.message) / 2 + 14
            card(c, w / 2 - half, 88f, w / 2 + half, 114f, Ink.PAPER, 2f, 5)
            text(c, s.message, w / 2, 107f, 18f, Ink.LINE, Paint.Align.CENTER)
        }
        pack(c, s, selected)
        button(c, "Craft", w - inset - 82, 36f, 80f, "craft", if (RECIPES.any { s.canCraft(it) }) Ink.CORAL else Ink.TEAL)
        button(c, "II", w - inset - 20, 36f, 34f, "pause", Ink.PAPER)
        if (open) { craftPanel(c, s); return }
        wayHome(c, s)
        // Action button, wearing the name of whatever it will do.
        val tg = s.target
        val ax = w - inset - 62; val ay = 296f; val rad = if (held) 46f else 50f
        p.color = Ink.LINE; c.drawCircle(ax + 2, ay + 3, rad + 3, p)
        p.color = if (tg == null) Ink.SLATE else if (tg.ready) Ink.CORAL else Ink.WOOD
        c.drawCircle(ax, ay, rad, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Ink.PAPER; c.drawCircle(ax, ay, rad - 6, p); p.style = Paint.Style.FILL
        text(c, tg?.label ?: "—", ax, ay + 8, 24f, Ink.PAPER, Paint.Align.CENTER, 80f)
        hit(ax - 74, ay - 74, w, ay + 74, "act")
        // Stick
        val bx = stick?.get(0) ?: (inset + 84f); val by = stick?.get(1) ?: 296f
        p.color = Color.argb(if (stick == null) 60 else 110, 27, 36, 64); c.drawCircle(bx, by, 48f, p)
        p.color = Color.argb(if (stick == null) 130 else 235, 244, 234, 210)
        c.drawCircle(bx + (stick?.get(2) ?: 0f) * 34, by + (stick?.get(3) ?: 0f) * 34, 20f, p)
    }

    /** Meters are tide gauges: a marked ruler with the level printed along it. */
    private fun gauge(c: Canvas, i: Int, name: String, v: Float, color: Int, t: Float) {
        val low = v < 25 && sin(t * 9) > 0
        val x = inset; val y = 14f + i * 25; val len = 116f
        card(c, x, y, x + len + 50, y + 20, if (low) Ink.CORAL else Ink.PAPER, 2f, i)
        text(c, name, x + 5, y + 15, 14f, Ink.LINE)
        p.color = Ink.LINE; c.drawRect(x + 47, y + 4, x + 47 + len, y + 16, p)
        p.color = color; c.drawRect(x + 49, y + 6, x + 49 + (len - 4) * (v / 100).coerceIn(0f, 1f), y + 14, p)
        p.color = Ink.LINE; for (k in 1..3) c.drawRect(x + 47 + len * k / 4 - .7f, y + 4, x + 48 + len * k / 4, y + 10, p)
    }

    /** The day as a tide table, with a little boat riding along it. */
    private fun tideChart(c: Canvas, s: Sim) {
        val half = 104f; val x0 = w / 2 - half; val y0 = 12f; val y1 = 54f
        card(c, x0 - 8, y0 - 3, w / 2 + half + 8, y1 + 4, if (s.kingTide) Ink.ROSE else Ink.PAPER, 2.4f, 9)
        fun sea(q: Float) = y1 - 5 - Sim.tideAt(q) * 14
        val path = Path().apply { moveTo(x0, y1); for (k in 0..52) lineTo(x0 + 2 * half * k / 52, sea(k / 52f)); lineTo(x0 + 2 * half, y1); close() }
        p.color = if (s.kingTide) Ink.PLUM else Ink.TEAL; c.drawPath(path, p)
        val bx = x0 + 2 * half * s.phase; val by = sea(s.phase)
        p.color = Ink.LINE; c.drawPath(Path().apply { moveTo(bx - 10, by - 6); lineTo(bx + 10, by - 6); lineTo(bx + 6, by + 1); lineTo(bx - 6, by + 1); close() }, p)
        c.drawRect(bx - 1, by - 22, bx + 1, by - 6, p)
        p.color = Ink.CORAL; c.drawPath(Path().apply { moveTo(bx + 1, by - 21); lineTo(bx + 10, by - 9); lineTo(bx + 1, by - 9); close() }, p)
        val soon = 5 - s.day % 5
        text(c, "Day ${s.day}", x0, y0 + 15, 17f, Ink.LINE)
        if (s.phase > .25f || soon > 1) text(c, if (s.kingTide) "King tide tonight" else if (soon == 1) "King tide tomorrow" else "", x0, y0 + 29, 12f, Ink.LINE)
    }

    private fun pack(c: Canvas, s: Sim, selected: Int) {
        val size = 37f; val x0 = w / 2 - Sim.SLOTS * size / 2
        for (i in 0 until Sim.SLOTS) {
            val x = x0 + i * size; val slot = s.slots.getOrNull(i)
            val on = slot != null && (slot.item == Item.LANTERN && s.lanternLit || slot.item == Item.OILSKIN && s.wearing)
            card(c, x + 1.5f, 354f, x + size - 1.5f, 390f, if (on) Ink.MUSTARD else if (slot == null) 0xFFC9BFA8.toInt() else Ink.PAPER, 2f, 20 + i)
            if (slot == null) continue
            picture(c, slot.item, x + size / 2, 371f, 31f)
            if (slot.item.durability > 0) {
                p.color = Ink.LINE; c.drawRect(x + 5, 384f, x + size - 5, 388f, p)
                p.color = Ink.CORAL; c.drawRect(x + 6, 385f, x + 6 + (size - 12) * slot.dur / slot.item.durability, 387f, p)
            } else if (slot.count > 1) {
                text(c, "${slot.count}", x + size - 5, 387f, 15f, Ink.LINE, Paint.Align.RIGHT, halo = Ink.PAPER)
            }
            hit(x, 346f, x + size, 400f, "slot$i")
        }
        val item = s.slots.getOrNull(selected)?.item ?: return
        card(c, w / 2 - 150, 316f, w / 2 + 150, 347f, Ink.PAPER, 2f, 40)
        text(c, item.title, w / 2 - 142, 329f, 14f, Ink.LINE); text(c, item.blurb, w / 2 - 142, 342f, 11.5f, Ink.TEAL, max = 205f)
        button(c, "Drop", w / 2 + 116, 331f, 52f, "drop$selected", Ink.CORAL, 23f)
    }

    /** Points back to the Dead Lamp when it is off screen. */
    private fun wayHome(c: Canvas, s: Sim) {
        val dx = World.MID - s.x; val dy = (World.MID - 90 - s.y) * Scene.TILT
        if (hypot(dx, dy) < 420) return
        c.save(); c.translate(w - inset - 24, 92f)
        p.color = Ink.LINE; c.drawCircle(1f, 2f, 21f, p); p.color = Ink.PAPER; c.drawCircle(0f, 0f, 19f, p)
        c.rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat())
        p.color = Ink.CORAL; c.drawPath(Path().apply { moveTo(15f, 0f); lineTo(-7f, -9f); lineTo(-3f, 0f); lineTo(-7f, 9f); close() }, p)
        c.restore()
        text(c, "Lamp", w - inset - 24, 127f, 13f, Ink.PAPER, Paint.Align.CENTER, halo = Ink.LINE)
    }

    private fun craftPanel(c: Canvas, s: Sim) {
        val x0 = w / 2 - 285; val y0 = 84f
        p.color = Color.argb(120, 20, 32, 58); c.drawRect(0f, 0f, w, 400f, p)
        hits.clear() // the panel is modal
        hit(-50f, -50f, w + 50, 450f, "close")
        card(c, x0 - 10, y0 - 40, x0 + 580, y0 + 262, Ink.TEAL, 3.4f, 60)
        hit(x0 - 10, y0 - 40, x0 + 580, y0 + 262, "none")
        text(c, "Make something", x0 + 4, y0 - 12, 25f, Ink.PAPER)
        button(c, "Close", x0 + 535, y0 - 18, 72f, "close", Ink.PAPER, 32f)
        RECIPES.forEachIndexed { i, rc ->
            val x = x0 + (i % 3) * 191; val y = y0 + (i / 3) * 85; val can = s.canCraft(rc)
            card(c, x, y, x + 184, y + 78, if (can) Ink.PAPER else 0xFF9DB5A9.toInt(), if (can) 3f else 2f, 70 + i)
            picture(c, rc.makes, x + 29, y + 30, 46f, if (can) 255 else 150)
            text(c, rc.makes.title, x + 56, y + 20, 18f, Ink.LINE, max = 122f)
            rc.needs.forEachIndexed { k, (item, n) ->
                val nx = x + 66 + k * 40; val have = s.count(item)
                picture(c, item, nx, y + 38, 26f)
                text(c, "$have/$n", nx, y + 62, 13.5f, if (have >= n) Ink.LINE else 0xFFA32F14.toInt(), Paint.Align.CENTER)
            }
            hit(x, y, x + 184, y + 78, "make$i")
        }
        s.message.takeIf { s.messageAge < 2f }?.let { text(c, it, w / 2, y0 + 284, 19f, Ink.PAPER, Paint.Align.CENTER) }
    }

    // ---- everything else ----

    fun shade(c: Canvas, a: Int = 150) { p.color = Color.argb(a, 20, 32, 58); c.drawRect(-60f, -10f, w + 60, 410f, p) }

    fun title(c: Canvas, canContinue: Boolean) {
        val x = inset + 170
        text(c, "The Long", x, 112f, 62f, Ink.LINE, Paint.Align.CENTER); text(c, "The Long", x - 3, 109f, 62f, Ink.PAPER, Paint.Align.CENTER)
        text(c, "Ebb", x, 204f, 118f, Ink.LINE, Paint.Align.CENTER); text(c, "Ebb", x - 4, 200f, 118f, Ink.CORAL, Paint.Align.CENTER)
        text(c, "The sea walked out. It only visits at night.", x, 232f, 17f, Ink.PAPER, Paint.Align.CENTER, halo = Ink.LINE)
        if (canContinue) { button(c, "Continue", x, 275f, 190f, "continue"); button(c, "New game", x - 50, 328f, 92f, "new", Ink.PAPER); button(c, "How to play", x + 50, 328f, 92f, "help", Ink.PAPER) }
        else { button(c, "Start", x, 275f, 190f, "new"); button(c, "How to play", x, 328f, 130f, "help", Ink.PAPER) }
    }

    fun help(c: Canvas) {
        shade(c, 190)
        card(c, w / 2 - 270, 28f, w / 2 + 270, 372f, Ink.PAPER, 3.4f, 80)
        text(c, "How to live on the seabed", w / 2, 66f, 30f, Ink.LINE, Paint.Align.CENTER)
        listOf(
            "Drag on the left to walk. The round button does whatever is closest.",
            "Hold the button to walk up to a thing and keep working at it.",
            "Tap something in your pack to eat, wear, light or set it down.",
            "Hold a finger on it to read about it or drop it.",
            "Each night a ghost tide rises. Out of the light you soak, then drown.",
            "A driftfire makes a dry circle. Feed it wood until morning.",
            "Yellow lights moving in the dark are not lanterns.",
            "Mend the Dead Lamp three times to bring the sea home.",
        ).forEachIndexed { i, l -> text(c, l, w / 2 - 238, 102f + i * 26, 18f, if (i % 2 == 0) Ink.LINE else Ink.TEAL, max = 480f) }
        button(c, "Got it", w / 2, 338f, 130f, "back")
    }

    fun paused(c: Canvas, sound: Boolean) {
        shade(c)
        text(c, "Paused", w / 2, 110f, 54f, Ink.PAPER, Paint.Align.CENTER)
        button(c, "Keep going", w / 2, 160f, 200f, "resume")
        button(c, if (sound) "Sound: on" else "Sound: off", w / 2, 212f, 200f, "sound", Ink.PAPER)
        button(c, "How to play", w / 2, 264f, 200f, "help", Ink.PAPER)
        button(c, "Save and leave", w / 2, 316f, 200f, "title", Ink.TEAL)
    }

    fun confirmNew(c: Canvas) {
        shade(c, 200)
        text(c, "Start over?", w / 2, 150f, 46f, Ink.PAPER, Paint.Align.CENTER)
        text(c, "Your saved game will be lost.", w / 2, 184f, 20f, Ink.PAPER, Paint.Align.CENTER)
        button(c, "Start over", w / 2 - 90, 240f, 160f, "newyes"); button(c, "Keep my game", w / 2 + 90, 240f, 160f, "back", Ink.PAPER)
    }

    fun over(c: Canvas, s: Sim) {
        shade(c, 185)
        text(c, "The tide took you", w / 2, 140f, 56f, Ink.CORAL, Paint.Align.CENTER)
        text(c, if (s.day == 1) "You didn't see the first morning" else "You lasted ${s.day - 1} night" + if (s.day == 2) "" else "s", w / 2, 176f, 23f, Ink.PAPER, Paint.Align.CENTER)
        button(c, "Try again", w / 2, 230f, 180f, "newyes"); button(c, "Title", w / 2, 284f, 180f, "title", Ink.PAPER)
    }

    fun victory(c: Canvas, s: Sim) {
        shade(c, 165)
        text(c, "The sea came home", w / 2, 130f, 58f, Ink.MUSTARD, Paint.Align.CENTER)
        text(c, "On day ${s.day} the Dead Lamp burned again, and the tide turned gentle.", w / 2, 168f, 20f, Ink.PAPER, Paint.Align.CENTER, min(w - 40, 700f))
        button(c, "Stay a while", w / 2, 226f, 190f, "resume"); button(c, "Title", w / 2, 280f, 190f, "title", Ink.PAPER)
    }
}
