package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.longebb.game.*
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** What the player has open, picked and prefers. Lives outside the game itself. */
class Ui {
    /** 0 is everything that can be made right now; the rest are the groups in order. */
    var tab = 0
    var page = 0
    var recipe: Item? = null
    val recipeBack = ArrayList<Pair<Item, Int>>()
    var hint = ""
    var selected = -1
    var placing: Item? = null
    var chest: Thing? = null
    var journalTab = 0
    var entry = -1
    var helpPage = 0
    var hero = Hero.PIM
    var gentle = true
    var saved = ""

    var sound = true
    var buzz = true
    var autoLight = true
    var lefty = false
    var hints = true
    var ink = true
    var turn = Turn.AUTO
}

/** Panels, meters and buttons. Units are at most 1/400 of the short side of the screen, and there are always 640 along the long one. */
class Hud(private val scene: Scene, private val face: Typeface) {
    class Hit(val box: RectF, val id: String)

    val hits = ArrayList<Hit>()
    var w = 800f
    var h = 400f
    /** Clear of the camera cutout on either side. */
    var inset = 16f
    /** Clear of one in the top edge. */
    var top = 0f
    /** Held upright, so things stack instead of sitting side by side. */
    private val tall get() = h > w
    /** Where the pack begins. */
    private val deck get() = if (tall) h - 96 else h - 46
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }

    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, max: Float = 9999f, halo: Int = 0) {
        txt.textSize = size; txt.color = color; txt.textAlign = align
        val wide = txt.measureText(s)
        if (wide > max) txt.textSize = size * max / wide
        if (halo != 0) {
            txt.style = Paint.Style.STROKE; txt.strokeWidth = 4f; txt.strokeJoin = Paint.Join.ROUND; txt.color = halo; txt.alpha = Color.alpha(color)
            c.drawText(s, x, y, txt)
            txt.style = Paint.Style.FILL; txt.color = color
        }
        c.drawText(s, x, y, txt)
    }

    /** Breaks a sentence over as many lines as it needs; returns where the next line would go. */
    fun prose(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, max: Float, align: Paint.Align = Paint.Align.LEFT): Float {
        txt.textSize = size
        var at = y; var row = ""
        for (word in s.split(' ')) {
            val next = if (row.isEmpty()) word else "$row $word"
            if (row.isNotEmpty() && txt.measureText(next) > max) { text(c, row, x, at, size, color, align); at += size * 1.16f; row = word; txt.textSize = size } else row = next
        }
        text(c, row, x, at, size, color, align)
        return at + size * 1.16f
    }

    /** A scrap of old paper: torn edge, browned rim, and an outline gone over twice. */
    fun card(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, color: Int, line: Float = 1.5f, seed: Int = 0) {
        fun torn(k: Int, amp: Float) = Path().apply {
            fun j(i: Int) = (World.hash(i, seed, 77 + k) - .5f) * amp
            val nx = ((x1 - x0) / 34).toInt().coerceIn(2, 12); val ny = ((y1 - y0) / 34).toInt().coerceIn(1, 8)
            moveTo(x0 + j(1), y0 + j(2))
            for (i in 1..nx) lineTo(x0 + (x1 - x0) * i / nx + j(i + 10), y0 + j(i + 30))
            for (i in 1..ny) lineTo(x1 + j(i + 50), y0 + (y1 - y0) * i / ny + j(i + 70))
            for (i in 1..nx) lineTo(x1 - (x1 - x0) * i / nx + j(i + 90), y1 + j(i + 110))
            for (i in 1 until ny) lineTo(x0 + j(i + 130), y1 - (y1 - y0) * i / ny + j(i + 150))
            close()
        }
        val edge = torn(0, 3.4f)
        p.style = Paint.Style.FILL; p.color = 0x70000000
        c.save(); c.translate(1.6f, 2.6f); c.drawPath(edge, p); c.restore()
        p.color = color; c.drawPath(edge, p)
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
        c.save(); c.clipPath(edge)
        p.color = 0x24301808; p.strokeWidth = 11f; c.drawPath(edge, p); p.strokeWidth = 5f; c.drawPath(edge, p)
        c.restore()
        p.color = Ink.LINE; p.strokeWidth = line; c.drawPath(edge, p)
        p.strokeWidth = line * .45f; c.drawPath(torn(1, 6f), p)
        p.style = Paint.Style.FILL
    }

    private var ox = 0f
    private var oy = 0f
    private var ok = 1f

    private fun hit(x0: Float, y0: Float, x1: Float, y1: Float, id: String) { hits += Hit(RectF(ox + x0 * ok, oy + y0 * ok, ox + x1 * ok, oy + y1 * ok), id) }

    /** A sheet in the middle of the screen, shrunk if it has to be. Whatever is behind it stops listening. */
    private inline fun sheet(c: Canvas, wide: Float, high: Float, outside: String, draw: () -> Unit) {
        hits.clear()
        shade(c, 150)
        hit(-60f, -60f, w + 60, h + 60, outside)
        ok = min(1f, min((w - 2 * inset + 12) / wide, (h - 2 * top - 8) / high)); ox = (w - wide * ok) / 2; oy = (h - high * ok) / 2
        c.save(); c.translate(ox, oy); c.scale(ok, ok)
        card(c, 0f, 0f, wide, high, 0xFF33291F.toInt(), 2.2f, 60)
        hit(0f, 0f, wide, high, "none")
        draw()
        c.restore()
        ox = 0f; oy = 0f; ok = 1f
    }

    /** Draws, and listens, somewhere else and at another size. */
    private inline fun moved(c: Canvas, dx: Float, dy: Float, k: Float = 1f, draw: () -> Unit) {
        val a = ox; val b = oy; val z = ok
        ox += dx * ok; oy += dy * ok; ok *= k
        c.save(); c.translate(dx, dy); c.scale(k, k); draw(); c.restore()
        ox = a; oy = b; ok = z
    }

    private fun picture(c: Canvas, i: Item, x: Float, y: Float, size: Float, alpha: Int = 255) {
        c.save(); c.translate(x, y); c.scale(size / 52, size / 52); scene.put(c, scene.blocks.item(i), 0f, 0f, alpha); c.restore()
    }

    fun button(c: Canvas, label: String, x: Float, y: Float, wide: Float, id: String, color: Int = Ink.RUST, high: Float = 44f) {
        card(c, x - wide / 2, y - high / 2, x + wide / 2, y + high / 2, color, 1.8f, id.hashCode())
        text(c, label, x, y + high * .16f, minOf(23f, high * .62f), if (color == Ink.PAPER || color == Ink.FLAME) Ink.LINE else Ink.BONE, Paint.Align.CENTER, wide - 12)
        hit(x - wide / 2 - 4, y - high / 2 - 4, x + wide / 2 + 4, y + high / 2 + 4, id)
    }

    private fun chip(c: Canvas, label: String, x: Float, y: Float, color: Int = Ink.PAPER, size: Float = 13f): Float {
        txt.textSize = size
        val wide = txt.measureText(label) + 14
        card(c, x, y, x + wide, y + size + 6, color, 1.2f, label.length)
        text(c, label, x + 7, y + size + .5f, size, if (color == Ink.PAPER || color == Ink.FLAME) Ink.LINE else Ink.BONE)
        return x + wide + 5
    }

    /** Mirrors left and right for left-handed play. */
    private var lefty = false
    private fun side(x: Float) = if (lefty) w - x else x

    // ---- playing ----

    fun play(c: Canvas, s: Sim, ui: Ui, t: Float, stick: FloatArray?, held: Boolean) {
        lefty = ui.lefty
        gauge(c, 0, "Health", s.health * 100 / s.hero.maxHealth, 0xFF7A4436.toInt(), t)
        gauge(c, 1, "Belly", s.belly, Ink.BRASS, t)
        gauge(c, 2, if (s.chilled) "Warm" else "Dry", s.dry, if (s.chilled) 0xFF56768A.toInt() else 0xFF66716A.toInt(), t)
        gauge(c, 3, "Nerve", s.nerve, 0xFF645473.toInt(), t)
        if (s.belly < 70 && s.slots.any { it.item.food > 0 && it.item.heal >= 0 && it.item.boon == null }) { button(c, "Eat", inset + if (tall) 170 else 187, top + 49, 34f, "eat", Ink.RUST, 21f) }
        hit(inset, top + 37, inset + if (tall) 150 else 166, top + 61, "eat")
        val boss = s.world.mobs.firstOrNull { it.beast.boss && hypot(it.x - s.x, it.y - s.y) < 640f }
        var x = inset; var y = top + if (!tall) 117f else if (boss == null) 142f else 154f
        if (s.drowning) x = chip(c, "Soaking", x, y, 0xFF7A3A2E.toInt())
        else if (s.chilled) x = chip(c, "Chilled", x, y, 0xFF4C6472.toInt())
        if (s.nerve < 35f) x = chip(c, "Dread", x, y, 0xFF4A3859.toInt())
        if (s.gust > .5f && !s.sheltered) x = chip(c, "Wind", x, y, 0xFF7A5634.toInt())
        if (s.snuffed > 0f) x = chip(c, "Snuffed", x, y, 0xFF5A2A22.toInt())
        for ((b, left) in s.boons.entries.sortedBy { it.key }) { if (x > inset + 150) { x = inset; y += 23 }; x = chip(c, "${b.title} ${ceil(left).toInt()}", x, y, Ink.FLAME) }
        if (s.held > 0) x = chip(c, "Clock held ${ceil(s.held).toInt()}", x, y, Ink.FLAME)
        if (x > inset) y += 25
        ui.placing ?: s.pinned?.let { pinned(c, s, recipeFor(it) ?: return@let, inset, y) }

        tideChart(c, s)
        val urgent = s.belly < 20 || s.tide > .3f && !s.world.cave && !s.litAt(s.x, s.y) || s.gust > .3f && !s.sheltered
        val under = top + if (tall) 131f else 77f
        if (boss == null && (ui.hints || urgent)) text(c, s.goal(), w / 2, under, 17f, if (urgent) 0xFFE0A184.toInt() else Ink.BONE, Paint.Align.CENTER, w - 2 * inset - if (tall) 0 else 356, Ink.LINE)
        var my = if (tall) top + 212 else 88f
        boss?.let { b ->
            text(c, b.beast.title, w / 2, under, 18f, Ink.BONE, Paint.Align.CENTER, halo = Ink.LINE)
            p.color = Ink.LINE; c.drawRect(w / 2 - 122, under + 5, w / 2 + 122, under + 17, p); p.color = Ink.EMBER; c.drawRect(w / 2 - 120, under + 7, w / 2 - 120 + 240 * (b.hp / b.beast.hp).coerceIn(0f, 1f), under + 15, p)
            if (!tall) my = 100f
        }
        if (s.messageAge < 2.8f) {
            txt.textSize = 18f
            val half = min(txt.measureText(s.message) / 2 + 14, w / 2 - 8)
            card(c, w / 2 - half, my, w / 2 + half, my + 26, Ink.PAPER, 1.5f, 5)
            text(c, s.message, w / 2, my + 19, 18f, Ink.LINE, Paint.Align.CENTER, 2 * half - 16)
        }
        if (s.bannerAge < 4f) {
            val a = (255 * min(1f, min(s.bannerAge * 3, 4 - s.bannerAge))).toInt().coerceIn(0, 255) shl 24
            val by = h * if (tall) .32f else .42f
            text(c, s.banner, w / 2, by, 44f, a or (Ink.BONE and 0xFFFFFF), Paint.Align.CENTER, w - if (tall) 30 else 260, a or 0x17120F)
            text(c, s.bannerSub, w / 2, by + 27, 20f, a or (Ink.PAPER and 0xFFFFFF), Paint.Align.CENTER, w - if (tall) 20 else 220, a or 0x17120F)
        }
        button(c, "II", w - inset - 17, top + 34, 34f, "pause", Ink.PAPER, 40f)
        button(c, "Map", w - inset - 67, top + 34, 54f, "map", Ink.PAPER, 40f)
        button(c, "Craft", w - inset - 137, top + 34, 74f, "craft", if (RECIPES.any { it.at != Station.POT && s.canCraft(it) }) Ink.RUST else Ink.PLUM, 40f)
        pointers(c, s)
        s.gains.takeLast(4).forEachIndexed { k, g ->
            val a = (255 * min(1f, (3.5f - g.age) * 2)).toInt().coerceIn(0, 255); val gy = top + (if (tall) 258 else 142) + k * 19
            picture(c, g.item, w - inset - 10, gy - 5, 20f, a)
            text(c, "+${g.count} ${g.item.title}", w - inset - 23, gy, 15.5f, (a shl 24) or (Ink.BONE and 0xFFFFFF), Paint.Align.RIGHT, halo = (a shl 24) or 0x17120F)
        }
        pack(c, s, ui)
        controls(c, s, ui, stick, held)
        info(c, s, ui)
    }

    private fun controls(c: Canvas, s: Sim, ui: Ui, stick: FloatArray?, held: Boolean) {
        val ax = side(w - inset - 62); val ay = deck - if (tall) 66 else 58; val rad = if (held) 46f else 50f; val out = if (lefty) 1 else -1
        val put = ui.placing
        if (put != null) {
            val fits = s.spot(put.places!!).third
            ring(c, ax, ay, rad, if (fits) Ink.RUST else 0xFF3B3028.toInt())
            text(c, "Set down", ax, ay + 3, 21f, Ink.BONE, Paint.Align.CENTER, 80f)
            text(c, "${s.count(put)} left", ax, ay + 20, 13f, Ink.PAPER, Paint.Align.CENTER, 76f)
            hit(ax - 70, ay - 62, ax + 78, ay + 62, "act")
            button(c, "Done", ax + out * 96, ay + 14, 62f, "unplace", Ink.PAPER, 38f)
        } else {
            val tg = s.target
            ring(c, ax, ay, rad, if (tg == null) 0xB3241C16.toInt() else if (tg.ready) Ink.RUST else 0xFF3B3028.toInt())
            text(c, tg?.label ?: "—", ax, ay + if (tg == null) 8 else 4, 24f, Ink.BONE, Paint.Align.CENTER, 82f)
            if (tg != null) text(c, tg.what, ax, ay + 21, 13f, Ink.PAPER, Paint.Align.CENTER, 74f)
            hit(ax - 62, ay - 62, ax + 78, ay + 62, "act")
            val foe = s.foe
            if (foe != null && tg?.label != "Strike") { // the big button is busy with something else
                ring(c, ax + out * 98, ay + 14, 33f, 0xFF6B2A1E.toInt()); text(c, "Strike", ax + out * 98, ay + 20, 18f, Ink.BONE, Paint.Align.CENTER, 56f)
                hit(ax + out * 98 - 38, ay - 24, ax + out * 98 + 38, ay + 52, "strike")
            }
            val lamp = s.lightSlot?.item ?: LAMPS.firstOrNull { s.has(it) }
            if (lamp != null) {
                val lx = ax + out * 76; val ly = ay - 56
                ring(c, lx, ly, 25f, if (s.lightSlot != null) Ink.FLAME else 0xFF3B3028.toInt()); picture(c, lamp, lx, ly, 34f)
                hit(lx - 30, ly - 30, lx + 30, ly + 30, "light")
            }
            val threat = foe != null || s.world.mobs.any { it.windup > 0f && hypot(it.x - s.x, it.y - s.y) < 380f } || s.wraiths.isNotEmpty()
            if (threat) {
                val dx = if (lamp != null) ax + out * 14 else ax + out * 76
                val dy = ay - 76
                val ready = s.dodgeCool <= 0f
                ring(c, dx, dy, 26f, if (ready) 0xFF45473A.toInt() else 0xB33B3028.toInt())
                if (!ready) {
                    p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Ink.PAPER
                    val frac = 1f - (s.dodgeCool / 2.1f).coerceIn(0f, 1f)
                    c.drawArc(RectF(dx - 23, dy - 23, dx + 23, dy + 23), -90f, 360f * frac, false, p)
                    p.style = Paint.Style.FILL
                }
                text(c, "Step", dx, dy + 5, 14.5f, if (ready) Ink.BONE else Ink.PAPER, Paint.Align.CENTER, 46f)
                hit(dx - 30, dy - 30, dx + 30, dy + 30, "dodge")
            }
            val extraY = if (threat) ay - 118 else ay - 72
            s.removable?.let { button(c, "Take down", ax + 12 * -out, extraY, 82f, "takedown", Ink.PLUM, 25f) }
            if (s.stokeable != null) {
                val sy = if (s.removable != null) extraY - 30 else extraY
                button(c, "Stoke", ax + 12 * -out, sy, 74f, "stoke", Ink.EMBER, 25f)
            }
        }
        val bx = stick?.get(0) ?: side(inset + 84f); val by = stick?.get(1) ?: (deck - if (tall) 66 else 58)
        p.color = Color.argb(if (stick == null) 80 else 120, 15, 11, 8); c.drawCircle(bx, by, 48f, p)
        p.color = Color.argb(if (stick == null) 110 else 215, 198, 184, 146)
        c.drawCircle(bx + (stick?.get(2) ?: 0f) * 34, by + (stick?.get(3) ?: 0f) * 34, 20f, p)
    }

    /** A recipe the player is working toward, ticking itself off. */
    private fun pinned(c: Canvas, s: Sim, r: Recipe, x: Float, y: Float) {
        val can = s.canCraft(r); val wide = 58f + r.needs.size * 38
        card(c, x, y, x + wide, y + 40, if (can) Ink.FLAME else 0xE0A59775.toInt(), 1.4f, 44)
        picture(c, r.makes, x + 21, y + 20, 34f)
        r.needs.forEachIndexed { k, (i, n) ->
            val nx = x + 62 + k * 38; val have = s.stock(i)
            picture(c, i, nx, y + 14, 23f); text(c, "$have/$n", nx, y + 35, 12.5f, if (have >= n) Ink.LINE else 0xFF6E1F12.toInt(), Paint.Align.CENTER)
        }
        if (can) text(c, "Tap to make", x + wide + 5, y + 25, 14f, Ink.BONE, halo = Ink.LINE)
        hit(x, y, x + wide + if (can) 74 else 0, y + 42, "pinned")
    }

    /** A round scrap with two wavering ink rings inside it. */
    private fun ring(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fun loop(q: Float, amp: Float, k: Int) = Path().apply {
            for (i in 0 until 26) {
                val a = i * World.TAU / 26; val d = q + (World.hash(i, k, 91) - .5f) * amp
                if (i == 0) moveTo(x + d, y) else lineTo(x + kotlin.math.cos(a) * d, y + sin(a) * d)
            }
            close()
        }
        p.style = Paint.Style.FILL; p.color = color; c.drawPath(loop(r, 3f, 1), p)
        p.style = Paint.Style.STROKE; p.color = Ink.LINE; p.strokeWidth = 2.4f; c.drawPath(loop(r, 3f, 1), p)
        p.strokeWidth = 1f; c.drawPath(loop(r + 1, 6f, 2), p)
        p.color = 0x99D6CBAE.toInt(); p.strokeWidth = 1.1f; c.drawPath(loop(r - 6, 2.4f, 3), p); p.strokeWidth = .6f; c.drawPath(loop(r - 7, 4.5f, 4), p)
        p.style = Paint.Style.FILL
    }

    /** Meters are tide gauges: a marked ruler with the level printed along it. */
    private fun gauge(c: Canvas, i: Int, name: String, v: Float, color: Int, t: Float) {
        val low = v < 25 && sin(t * 9) > 0
        val x = inset; val y = top + 14 + i * 25; val len = if (tall) 100f else 116f; val full = (len - 4) * (v / 100).coerceIn(0f, 1f)
        card(c, x, y, x + len + 50, y + 20, if (low) 0xFFB0654A.toInt() else Ink.PAPER, 1.4f, i)
        text(c, name, x + 5, y + 15, 14.5f, Ink.LINE)
        p.color = Ink.LINE; c.drawRect(x + 47, y + 4, x + 47 + len, y + 16, p)
        p.color = color; c.drawRect(x + 49, y + 6, x + 49 + full, y + 14, p)
        p.color = 0x55000000; for (k in 0 until (full / 5).toInt()) c.drawLine(x + 50 + k * 5, y + 14, x + 53 + k * 5, y + 9, p)
        p.color = Ink.LINE; for (k in 1..3) c.drawRect(x + 47 + len * k / 4 - .7f, y + 4, x + 48 + len * k / 4, y + 10, p)
    }

    /** The day as a tide table, with a little boat riding along it. */
    private fun tideChart(c: Canvas, s: Sim) {
        val half = if (tall) 96f else 104f; val x0 = if (tall) w - inset - 8 - 2 * half else w / 2 - half; val y0 = top + if (tall) 67 else 12; val y1 = y0 + 42
        card(c, x0 - 8, y0 - 3, x0 + 2 * half + 8, y1 + 4, if (s.kingTide) 0xFFA98773.toInt() else Ink.PAPER, 1.7f, 9)
        fun sea(q: Float) = y1 - 5 - Sim.tideAt(q) * 14
        val path = Path().apply { moveTo(x0, y1); for (k in 0..52) lineTo(x0 + 2 * half * k / 52, sea(k / 52f)); lineTo(x0 + 2 * half, y1); close() }
        p.color = if (s.kingTide) 0xFF4A211B.toInt() else 0xFF40463F.toInt(); c.drawPath(path, p)
        val bx = x0 + 2 * half * s.phase; val by = sea(s.phase)
        p.color = Ink.LINE; c.drawPath(Path().apply { moveTo(bx - 10, by - 6); lineTo(bx + 10, by - 6); lineTo(bx + 6, by + 1); lineTo(bx - 6, by + 1); close() }, p)
        c.drawRect(bx - 1, by - 22, bx + 1, by - 6, p)
        p.color = Ink.RUST; c.drawPath(Path().apply { moveTo(bx + 1, by - 21); lineTo(bx + 10, by - 9); lineTo(bx + 1, by - 9); close() }, p)
        // The notes keep out of the boat's way.
        val note = if (s.kingTide) "King tide tonight" else if (s.day % 5 == 4) "King tide tomorrow" else ""
        text(c, "Day ${s.day}", x0, y0 + 14, 17f, Ink.LINE)
        if (s.phase < .45f) text(c, if (note.isEmpty()) s.season.title else note, x0 + 2 * half, y0 + 14, 13.5f, Ink.SEPIA, Paint.Align.RIGHT, 118f)
        else { text(c, s.season.title, x0 + 50, y0 + 14, 13.5f, Ink.SEPIA, max = 66f); if (s.phase > .6f) text(c, note, x0, y0 + 28, 12.5f, Ink.SEPIA) }
    }

    private fun slot(c: Canvas, s: Slot?, x: Float, y: Float, size: Float, high: Float, seed: Int, picked: Boolean = false) {
        card(c, x + 1.5f, y, x + size - 1.5f, y + high, if (picked) Ink.BONE else if (s?.on == true) Ink.FLAME else if (s == null) 0xD6857A60.toInt() else Ink.PAPER, if (picked) 2.4f else 1.4f, seed)
        if (s == null) return
        picture(c, s.item, x + size / 2, y + high * .47f, min(size, high) * .85f)
        val i = s.item
        fun bar(v: Float, color: Int) { p.color = Ink.LINE; c.drawRect(x + 5, y + high - 6, x + size - 5, y + high - 2, p); p.color = color; c.drawRect(x + 6, y + high - 5, x + 6 + (size - 12) * v.coerceIn(0f, 1f), y + high - 3, p) }
        if (i.durability > 0) bar(s.dur / i.durability.toFloat(), if (s.dur * 5 < i.durability) 0xFFC0452A.toInt() else Ink.EMBER)
        else {
            if (i.keeps > 0 && s.fresh < .7f) bar(s.fresh, if (s.fresh < .3f) 0xFFC0452A.toInt() else Ink.LICHEN)
            if (s.count > 1) text(c, "${s.count}", x + size - 4, y + high - if (i.keeps > 0 && s.fresh < .7f) 9 else 5, 15f, Ink.LINE, Paint.Align.RIGHT, halo = Ink.PAPER)
        }
    }

    private fun pack(c: Canvas, s: Sim, ui: Ui) {
        if (tall) { // two rows, with Sort where the second one ends
            val size = min(44f, (w - 2 * inset + 10) / 9); val x0 = w / 2 - 4.5f * size
            for (i in 0 until Sim.SLOTS) {
                val it = s.slots.getOrNull(i); val x = x0 + i % 9 * size; val y = deck + i / 9 * 43
                slot(c, it, x, y, size, 40f, 20 + i, it != null && (i == ui.selected || it.item == ui.placing))
                if (it != null) hit(x, y - if (i < 9) 5 else 1, x + size, y + if (i < 9) 42 else 50, "slot$i")
            }
            button(c, "Sort", x0 + 8 * size, deck + 63, 2 * size - 8, "sort", Ink.PLUM, 34f)
            return
        }
        val size = min(37f, (w - 2 * inset - 46) / Sim.SLOTS); val x0 = w / 2 - Sim.SLOTS * size / 2 - 18; val y = deck
        for (i in 0 until Sim.SLOTS) {
            val it = s.slots.getOrNull(i)
            slot(c, it, x0 + i * size, y, size, 36f, 20 + i, it != null && (i == ui.selected || it.item == ui.placing))
            if (it != null) hit(x0 + i * size, y - 8, x0 + (i + 1) * size, h, "slot$i")
        }
        button(c, "Sort", x0 + Sim.SLOTS * size + 20, y + 18, 34f, "sort", Ink.PLUM, 30f)
    }

    /** The card for whatever a finger was held on. */
    private fun info(c: Canvas, s: Sim, ui: Ui) {
        val it = s.slots.getOrNull(ui.selected) ?: return
        val k = min(1f, (w - 12) / 412)
        // Upright it goes above the thumbs, not under them.
        moved(c, w / 2 - 206 * k, if (tall) deck - 262 else h - 116, k) { about(c, s, ui, it) }
    }

    private fun about(c: Canvas, s: Sim, ui: Ui, it: Slot) {
        val i = it.item; val x = 0f; val y = 0f
        card(c, x, y, x + 412, y + 64, Ink.PAPER, 1.8f, 40); hit(x, y, x + 412, y + 64, "none")
        picture(c, i, x + 28, y + 32, 46f)
        text(c, i.title, x + 56, y + 19, 18f, Ink.LINE); prose(c, s.inspect(i), x + 56, y + 34, 13.5f, Ink.SEPIA, 178f)
        val state = when {
            i.keeps > 0 -> { val d = it.fresh * i.keeps / s.hero.spoil; if (d < 1) "Rots within a day" else "Keeps ${d.toInt()} more day" + if (d.toInt() == 1) "" else "s" }
            i.durability > 0 && i.wear == Wear.LIGHT -> "${it.dur} seconds of light"
            i.durability > 0 -> "${it.dur} of ${i.durability} uses"
            else -> ""
        }
        if (state.isNotEmpty()) text(c, state, x + 236, y + 18, 13f, Ink.SEPIA, Paint.Align.RIGHT, 92f)
        val verb = s.verb(i)
        if (verb != null) button(c, verb, x + 276, y + 32, 66f, "use${ui.selected}", Ink.RUST, 38f)
        if (it.count > 1) { button(c, "Drop 1", x + 366, y + 18, 78f, "one${ui.selected}", Ink.PLUM, 25f); button(c, "Drop all", x + 366, y + 47, 78f, "drop${ui.selected}", Ink.PLUM, 25f) }
        else button(c, "Drop", x + 366, y + 32, 78f, "drop${ui.selected}", Ink.PLUM, 38f)
    }

    /** Small compasses for the places worth getting back to. */
    private fun pointers(c: Canvas, s: Sim) {
        var x = w - inset - 22; val y = top + if (tall) 165 else 82
        fun point(name: String, tx: Float, ty: Float, far: Float, color: Int = Ink.RUST) {
            val dx = tx - s.x; val dy = (ty - s.y) * Scene.TILT
            if (hypot(dx, dy) < far) return
            c.save(); c.translate(x, y)
            p.color = Ink.LINE; c.drawCircle(1f, 2f, 18f, p); p.color = Ink.PAPER; c.drawCircle(0f, 0f, 16.5f, p)
            c.rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat())
            p.color = color; c.drawPath(Path().apply { moveTo(13f, 0f); lineTo(-6f, -8f); lineTo(-2f, 0f); lineTo(-6f, 8f); close() }, p)
            c.restore()
            text(c, name, x, y + 32, 13.5f, Ink.BONE, Paint.Align.CENTER, halo = Ink.LINE)
            x -= 48
        }
        if (s.hasGrave && s.graveCave == s.world.cave) point("Your things", s.graveX, s.graveY, 80f, 0xFFC0452A.toInt())
        if (s.world.cave) point("Way up", World.MID, World.MID - 60, 260f) else {
            point("Lamp", World.MID, World.MID - 90, 420f)
            s.world.built.filter { it.kind == Kind.SIGNPOST }.minByOrNull { hypot(it.x - s.x, it.y - s.y) }?.let { point("Post", it.x, it.y, 380f, Ink.MOSS) }
        }
    }

    // ---- making things ----

    /** What the crafting sheet shows for a tab. */
    fun recipes(s: Sim, tab: Int) = if (tab == 0) RECIPES.filter { s.canCraft(it) } else RECIPES.filter { it.makes.group == Group.entries[tab - 1] }

    fun craft(c: Canvas, s: Sim, ui: Ui) = sheet(c, if (tall) 380f else 640f, if (tall) 748f else 384f, "close") {
        val names = listOf("Ready") + Group.entries.map { it.title }
        names.forEachIndexed { k, n ->
            val step = if (tall) 73f else 68f; val row = if (tall) 4 else 8
            val x = 10f + k % row * step; val y = k / row * 36f; val on = ui.tab == k
            card(c, x, y + 8, x + step - 3, y + 38, if (on) Ink.PAPER else 0xFF5A4A39.toInt(), if (on) 1.9f else 1.2f, 200 + k)
            text(c, n, x + step / 2 - 1.5f, y + 29, 17f, if (on) Ink.LINE else Ink.PAPER, Paint.Align.CENTER, step - 11)
            if (k > 0 && recipes(s, k).any { s.canCraft(it) }) { p.color = Ink.LINE; c.drawCircle(x + step - 8, y + 11, 5f, p); p.color = Ink.FLAME; c.drawCircle(x + step - 8, y + 11, 3.5f, p) }
            hit(x - 1, if (y == 0f) 0f else y + 5, x + step - 2, y + if (tall) 40 else 42, "tab$k")
        }
        button(c, "Close", if (tall) 340f else 595f, 23f, if (tall) 62f else 68f, "close", Ink.PAPER, 30f)
        val all = recipes(s, ui.tab)
        val shown = all.drop(ui.page * 20).take(20)
        if (all.isEmpty()) prose(c, "Nothing yet. Pick a tab above to see what each thing needs, and tap Pin to keep it on screen while you gather.", 34f, 130f, 18f, Ink.PAPER, 290f)
        shown.forEachIndexed { k, r ->
            val step = if (tall) 71.5f else 68f; val half = step / 2 - 2
            val x = 12f + k % 5 * step; val y = (if (tall) 84f else 48f) + k / 5 * 82; val can = s.canCraft(r); val known = s.knows(r)
            card(c, x, y, x + step - 4, y + 77, if (ui.recipe == r.makes) Ink.BONE else if (can) Ink.PAPER else 0xFF7C7059.toInt(), if (ui.recipe == r.makes) 2.6f else 1.3f, 70 + k)
            if (known) picture(c, r.makes, x + half, y + 32, 48f, if (can) 255 else 165) else { picture(c, r.makes, x + half, y + 32, 48f, 34); text(c, "?", x + half, y + 46, 38f, Ink.LINE, Paint.Align.CENTER) }
            text(c, if (known) r.makes.title else "Unknown", x + half, y + 71, 13f, Ink.LINE, Paint.Align.CENTER, step - 10)
            if (can) { p.color = Ink.EMBER; c.drawCircle(x + 57, y + 8, 3.6f, p) }
            else if (known && !s.near(r.at)) {
                val badge = when (r.at) { Station.BENCH -> "B"; Station.KILN -> "K"; Station.POT -> "P"; else -> "" }
                if (badge.isNotEmpty()) { p.color = 0xFF5A4A39.toInt(); c.drawCircle(x + 55, y + 10, 7f, p); text(c, badge, x + 55, y + 14, 10.5f, Ink.PAPER, Paint.Align.CENTER) }
            }
            if (s.pinned == r.makes) text(c, "Pin", x + 6, y + 14, 12f, Ink.RUST)
            hit(x, y, x + step - 1, y + 80, "pick${r.makes.name}")
        }
        if (all.size > 20) button(c, "More", if (tall) 340f else 595f, if (tall) 59f else 60f, if (tall) 62f else 68f, "more", Ink.PLUM, 26f)
        if (tall) moved(c, 0f, 368f) { detail(c, s, ui, 18f, 364f) } else detail(c, s, ui, 364f, 622f)
    }

    private fun detail(c: Canvas, s: Sim, ui: Ui, x: Float, right: Float) {
        val r = ui.recipe?.let { recipeFor(it) } ?: return
        val span = right - x; val mid = x + span / 2 + 1
        card(c, x - 8, 48f, right + 8, 374f, Ink.PAPER, 1.8f, 300)
        if (!s.knows(r)) {
            text(c, "?", mid, 150f, 90f, Ink.SEPIA, Paint.Align.CENTER)
            prose(c, "Somebody wrote this down once. Look for logbook pages in old satchels, wrecks and buried chests.", mid, 190f, 17f, Ink.LINE, 220f, Paint.Align.CENTER)
            if (ui.recipeBack.isNotEmpty()) button(c, "Back", mid, 345f, 100f, "recipeback", Ink.PLUM, 38f)
            return
        }
        picture(c, r.makes, x + 32, 86f, 66f)
        text(c, r.makes.title + if (r.count > 1) " x${r.count}" else "", x + 70, 74f, 22f, Ink.LINE, max = span - if (ui.recipeBack.isNotEmpty()) 122 else 72)
        if (ui.recipeBack.isNotEmpty()) button(c, "< Back", right - 28, 68f, 52f, "recipeback", Ink.PLUM, 22f)
        prose(c, r.makes.blurb, x + 70, 91f, 15f, Ink.SEPIA, span - 72)
        val here = s.near(r.at)
        text(c, if (r.at == Station.HAND) "Made by hand, anywhere" else if (here) "Made at the ${r.at.title.lowercase()}" else "Stand by a ${r.at.title.lowercase()} to make this", x + 2, 142f, 15f, if (here) Ink.LINE else 0xFF7A2415.toInt())
        r.needs.forEachIndexed { k, (i, n) ->
            val y = 152f + k * 34; val have = s.stock(i)
            card(c, x, y, right, y + 31, if (have >= n) 0xFFB3A67F.toInt() else 0xFFAD8E74.toInt(), 1.1f, 310 + k)
            picture(c, i, x + 18, y + 15, 30f); text(c, i.title, x + 38, y + 20, 17f, Ink.LINE, max = span - 140)
            text(c, "$have of $n", right - 52, y + 20, 16f, if (have >= n) Ink.LINE else 0xFF6E1F12.toInt(), Paint.Align.RIGHT)
            text(c, if (recipeFor(i) != null) "How?" else "Where?", right - 8, y + 20, 13f, Ink.SEPIA, Paint.Align.RIGHT)
            hit(x, y, right, y + 33, "need${i.name}")
        }
        val statsY = 158f + r.needs.size * 34f
        var sx = x + 2f
        val stats = itemStats(r.makes)
        for (st in stats) {
            txt.textSize = 12f
            val cw = txt.measureText(st) + 14
            if (sx + cw > right) break
            sx = chip(c, st, sx, statsY, 0xFF5A4A39.toInt(), 12f)
        }
        val hintY = if (stats.isNotEmpty()) statsY + 28f else statsY + 4f
        if (ui.hint.isNotEmpty()) prose(c, ui.hint, x + 4, hintY, 14f, Ink.RUST, span - 12)
        val can = s.canCraft(r)
        val many = if (can && r.makes.stack > 1) r.needs.minOf { (i, n) -> s.stock(i) / n }.coerceAtMost(10) else 1
        button(c, if (r.at == Station.POT) "Cook" else "Make", x + 2 + if (many > 1) (span - 74) / 4 else (span - 96) / 2, 345f, if (many > 1) (span - 74) / 2 else span - 96, "make", if (can) Ink.RUST else 0xFF6E6250.toInt(), 42f)
        if (many > 1) button(c, "Make $many", x + 2 + (span - 74) / 2 + 8 + (span - 126) / 4, 345f, (span - 126) / 2, "many$many", Ink.RUST, 42f)
        button(c, if (s.pinned == r.makes) "Unpin" else "Pin", right - 44, 345f, 74f, "pin", Ink.PLUM, 42f)
    }

    private fun itemStats(i: Item): List<String> = buildList {
        if (i.food > 0) add("Belly +${i.food}")
        if (i.heal != 0) add(if (i.heal > 0) "HP +${i.heal}" else "HP ${i.heal}")
        if (i == Item.CAPTAINS_CAKE) add("All boons")
        else if (i.boon != null) add("${i.boon.title} ${i.boon.seconds.toInt()}s")
        if (i.keeps > 0f) add("${i.keeps.toInt()}d fresh") else if (i.food > 0) add("Keeps")
        when (i) {
            Item.TRIDENT -> { add("Dmg 34"); add("Long") }
            Item.CLUB -> add("Dmg 28")
            Item.HARPOON -> { add("Dmg 20"); add("Long") }
            Item.BRASS_HATCHET -> { add("Dmg 16"); add("2x cut") }
            Item.HATCHET -> add("Dmg 11")
            Item.BRASS_PICK -> add("2x mine")
            Item.OILSKIN -> add("-40% dmg, -50% soak")
            Item.SHELL_ARMOUR -> add("-58% dmg")
            Item.SHIELD -> add("Block / 7s")
            Item.BOOTS -> add("-45% soak")
            else -> Unit
        }
        if (i.durability > 0 && i.wear == Wear.LIGHT) add("${i.durability}s light")
        else if (i.durability > 0) add("${i.durability} uses")
    }

    fun chest(c: Canvas, s: Sim, ui: Ui) = sheet(c, if (tall) 380f else 640f, if (tall) 584f else 330f, "close") {
        val store = ui.chest?.store ?: return@sheet
        if (tall) {
            text(c, "Sea chest", 18f, 32f, 25f, Ink.BONE); text(c, "Tap a thing to move it across", 18f, 54f, 15f, Ink.PAPER); button(c, "Close", 328f, 28f, 80f, "close", Ink.PAPER, 34f)
            for (k in 0 until Sim.CHEST_ROOM) { val x = 14f + k % 4 * 88; val y = 64f + k / 4 * 58; slot(c, store.getOrNull(k), x, y, 88f, 54f, 400 + k); if (k < store.size) hit(x, y, x + 88, y + 56, "out$k") }
            text(c, "Your pack", 18f, 324f, 20f, Ink.BONE); button(c, "Stash matching", 303f, 317f, 130f, "alike", Ink.RUST, 32f)
            for (k in 0 until Sim.SLOTS) { val x = 14f + k % 4 * 88; val y = 342f + k / 4 * 58; slot(c, s.slots.getOrNull(k), x, y, 88f, 54f, 420 + k); if (k < s.slots.size) hit(x, y, x + 88, y + 56, "in$k") }
            return@sheet
        }
        text(c, "Sea chest", 18f, 32f, 25f, Ink.BONE); text(c, "Tap a thing to move it across", 130f, 31f, 15f, Ink.PAPER)
        button(c, "Stash matching", 470f, 24f, 116f, "alike", Ink.RUST, 32f); button(c, "Close", 588f, 24f, 74f, "close", Ink.PAPER, 32f)
        for (k in 0 until Sim.CHEST_ROOM) { val x = 14f + k % 8 * 76.5f; val y = 48f + k / 8 * 58; slot(c, store.getOrNull(k), x, y, 76f, 54f, 400 + k); if (k < store.size) hit(x, y, x + 76, y + 56, "out$k") }
        text(c, "Your pack", 18f, 188f, 20f, Ink.BONE)
        for (k in 0 until Sim.SLOTS) { val x = 14f + k % 8 * 76.5f; val y = 198f + k / 8 * 58; slot(c, s.slots.getOrNull(k), x, y, 76f, 54f, 420 + k); if (k < s.slots.size) hit(x, y, x + 76, y + 56, "in$k") }
    }

    // ---- the map ----

    private var chart: Bitmap? = null
    private var chartOf: World? = null

    /** Paints the parts the player has walked past, with torn edges. Called each time the map is opened. */
    fun survey(w: World) {
        val n = World.SIZE; val k = 5; val size = n * k
        fun wander(x: Int, y: Int, seed: Int) = (World.noise(x / 7f, y / 7f, seed) - .5f) * 1.5f + (World.hash(x, y, seed) - .5f) * .2f
        val cell = IntArray(size * size) { i ->
            val x = i % size; val y = i / size
            val cx = kotlin.math.floor(x / k.toFloat() + wander(x, y, 61)).toInt(); val cy = kotlin.math.floor(y / k.toFloat() + wander(x, y, 62)).toInt()
            if (cx !in 0 until n || cy !in 0 until n || w.seen[cy * n + cx].toInt() == 0) -1 else w.biomeAt(cx, cy).ordinal
        }
        chartOf = w
        chart = Bitmap.createBitmap(IntArray(size * size) { i ->
            val b = cell[i]
            val edge = i % size > 0 && cell[i - 1] != b || i >= size && cell[i - size] != b
            when { edge -> 0xFF2A211A.toInt(); b < 0 -> 0; b == Biome.TRENCH.ordinal -> 0xFF3A3027.toInt(); else -> {
                val d = 1 + (World.noise(i % size / 9f, i / size / 9f, 63) - .5f) * .28f; val q = Scene.GROUND[b]
                Color.rgb((Color.red(q) * d).toInt().coerceAtMost(255), (Color.green(q) * d).toInt().coerceAtMost(255), (Color.blue(q) * d).toInt().coerceAtMost(255))
            } }
        }, size, size, Bitmap.Config.ARGB_8888)
    }

    fun map(c: Canvas, s: Sim) = sheet(c, if (tall) 380f else 640f, if (tall) 744f else 384f, "close") {
        val x0 = 12f; val y0 = 12f; val size = if (tall) 356f else 360f; val per = size / (World.SIZE * World.CELL)
        card(c, x0, y0, x0 + size, y0 + size, Ink.PAPER, 2f, 500)
        c.save(); c.clipRect(x0 + 3, y0 + 3, x0 + size - 3, y0 + size - 3)
        p.isFilterBitmap = true; p.color = Color.WHITE; p.alpha = 235
        chart?.takeIf { chartOf === s.world }?.let { c.drawBitmap(it, null, RectF(x0, y0, x0 + size, y0 + size), p) }
        p.alpha = 255
        fun seen(t: Thing) = s.world.seen[World.cell(t.y).coerceIn(0, 71) * World.SIZE + World.cell(t.x).coerceIn(0, 71)].toInt() != 0
        fun icon(i: Item, x: Float, y: Float) = picture(c, i, x0 + x * per, y0 + y * per, 19f)
        fun label(n: String, x: Float, y: Float) = text(c, n, x0 + x * per, y0 + y * per, 14f, Ink.LINE, Paint.Align.CENTER, halo = Ink.PAPER)
        for (t in s.world.things) when (t.kind) {
            Kind.CAVE_MOUTH -> if (seen(t)) { p.color = Ink.LINE; c.drawCircle(x0 + t.x * per, y0 + t.y * per, 5f, p); label("Cave", t.x, t.y - 160) }
            Kind.WHALE -> if (seen(t)) { icon(Item.BONE, t.x, t.y); label("Whale", t.x, t.y - 180) }
            Kind.SATCHEL -> if (seen(t)) label("Camp", t.x, t.y - 180)
            Kind.BENCH, Kind.KILN, Kind.CHEST, Kind.TENT, Kind.HEARTH, Kind.POT, Kind.SIGNPOST -> if (seen(t)) icon(t.kind.item!!, t.x, t.y)
            Kind.LIGHTHOUSE -> { p.color = Ink.RUST; c.drawPath(Path().apply { val x = x0 + t.x * per; val y = y0 + t.y * per; moveTo(x - 6, y + 5); lineTo(x - 3, y - 11); lineTo(x + 3, y - 11); lineTo(x + 6, y + 5); close() }, p); label("The Dead Lamp", t.x, t.y + 330) }
            Kind.CAVE_ROPE -> label("Way up", t.x, t.y - 120)
            else -> Unit
        }
        for (m in s.world.mobs) if (m.beast.boss && hypot(m.x - s.x, m.y - s.y) < 1600) { p.color = Ink.EMBER; c.drawCircle(x0 + m.x * per, y0 + m.y * per, 6f, p); label(m.beast.title, m.x, m.y - 180) }
        if (s.hasGrave && s.graveCave == s.world.cave) { icon(Item.CHEST, s.graveX, s.graveY); label("Your things", s.graveX, s.graveY - 200) }
        val px = x0 + s.x * per; val py = y0 + s.y * per
        p.color = Ink.LINE; c.drawCircle(px, py, 8f, p); p.color = Ink.FLAME; c.drawCircle(px, py, 6f, p); p.color = Ink.LINE; c.drawCircle(px + s.faceX * 3, py + s.faceY * 3, 1.8f, p)
        c.restore()
        if (tall) moved(c, 0f, 362f) { tidings(c, s, 14f, 368f) } else tidings(c, s, 388f, 628f)
    }

    /** What the map knows besides where things are. */
    private fun tidings(c: Canvas, s: Sim, x: Float, right: Float) {
        button(c, "Close", right - 33, 28f, 68f, "close", Ink.PAPER, 32f)
        text(c, if (s.world.cave) "The trench caves" else "The seabed", x, 38f, 24f, Ink.BONE, max = right - x - 80)
        val left = Sim.SEASON - (s.day - 1) % Sim.SEASON
        text(c, "Seasons", x, 74f, 18f, Ink.PAPER)
        Season.entries.forEachIndexed { k, q ->
            val y = 82f + k * 27; val now = q == s.season
            card(c, x - 2, y, right, y + 24, if (now) Ink.FLAME else 0xFF5A4A39.toInt(), 1.2f, 510 + k)
            text(c, q.title, x + 6, y + 17, 16f, if (now) Ink.LINE else Ink.PAPER)
            if (now) text(c, if (left == 1) "ends tonight" else "$left days left", right - 8, y + 17, 14f, Ink.LINE, Paint.Align.RIGHT)
        }
        var y = prose(c, s.season.blurb, x, 236f, 15.5f, Ink.PAPER, right - x - 2) + 8
        val king = 5 - s.day % 5
        text(c, if (s.kingTide) "King tide tonight" else if (king == 1) "King tide tomorrow night" else "King tide in $king nights", x, y, 16f, Ink.BONE); y += 22
        if (s.day < 10) { text(c, "Something big wakes on day 10", x, y, 16f, Ink.BONE); y += 22 }
        if (!s.won) prose(c, "Repair ${s.stage + 1} of ${REPAIRS.size}: ${REPAIRS[s.stage].title}", x, y, 16f, Ink.BONE, right - x - 2)
    }

    // ---- the journal ----

    fun journal(c: Canvas, j: Journal, ui: Ui) = sheet(c, if (tall) 380f else 640f, if (tall) 664f else 384f, "back") {
        listOf("Things", "Beasts", "People", "Records").forEachIndexed { k, n ->
            val on = ui.journalTab == k; val step = if (tall) 74 else 104; val x = 12f + k * step
            card(c, x, 8f, x + step - 6, 38f, if (on) Ink.PAPER else 0xFF5A4A39.toInt(), if (on) 1.9f else 1.2f, 600 + k); text(c, n, x + step / 2 - 3, 29f, 18f, if (on) Ink.LINE else Ink.PAPER, Paint.Align.CENTER, step - 12f)
            hit(x, 0f, x + step - 2, 42f, "page$k")
        }
        button(c, "Close", if (tall) 341f else 588f, 23f, if (tall) 58f else 74f, "back", Ink.PAPER, 30f)
        when (ui.journalTab) {
            0 -> {
                val per = if (tall) 8 else 15; val size = if (tall) 44.6f else 41f
                Item.entries.forEachIndexed { k, i ->
                    val x = 12f + k % per * size; val y = 46f + k / per * 46; val known = i in j.found || i in j.made
                    card(c, x, y, x + size - 3, y + 43, if (ui.entry == k) Ink.BONE else if (known) Ink.PAPER else 0xFF5F533F.toInt(), if (ui.entry == k) 2.2f else 1f, 610 + k)
                    picture(c, i, x + size / 2 - 1.5f, y + 21, 34f, if (known) 255 else 28)
                    if (i in j.made) { p.color = Ink.EMBER; c.drawCircle(x + size - 9, y + 6, 3f, p) }
                    hit(x, y, x + size, y + 46, "entry$k")
                }
                val i = Item.entries.getOrNull(ui.entry)
                val known = i != null && (i in j.found || i in j.made)
                val says = if (i == null) "Tap a thing to read about it. A dot means you have made it." else if (!known) "You haven't come across this yet." else "${i.title}. ${i.blurb}"
                val from = if (known) i!!.from else ""
                if (tall) { val y = prose(c, says, 16f, 72f + (Item.entries.size + per - 1) / per * 46, 16f, Ink.BONE, 350f); if (from.isNotEmpty()) prose(c, from, 16f, y, 14f, Ink.PAPER, 350f) }
                else { text(c, says, 16f, 346f, 17f, Ink.BONE, max = 606f); if (from.isNotEmpty()) text(c, from, 16f, 367f, 15f, Ink.PAPER, max = 606f) }
            }
            1 -> {
                Beast.entries.forEachIndexed { k, b ->
                    val row = if (tall) 4 else 6; val step = if (tall) 89.5f else 103f; val half = (step - 4) / 2
                    val x = 12f + k % row * step; val y = 48f + k / row * 136; val met = b in j.met || (j.slain[b] ?: 0) > 0
                    card(c, x, y, x + step - 4, y + 130, if (ui.entry == k) Ink.BONE else if (met) Ink.PAPER else 0xFF5F533F.toInt(), if (ui.entry == k) 2.2f else 1.2f, 700 + k)
                    val q = scene.blocks.beast(b, b == Beast.MIMIC); val z = min((step - 15) / q.w, 88f / q.h)
                    c.save(); c.translate(x + half - (q.left + q.w / 2) * z, y + 50 - (q.top + q.h / 2) * z); c.scale(z, z); scene.put(c, q, 0f, 0f, if (met) 255 else 26); c.restore()
                    text(c, if (met) b.title else "?", x + half, y + 109, 14.5f, Ink.LINE, Paint.Align.CENTER, step - 11)
                    if (met) text(c, "Beaten ${j.slain[b] ?: 0}", x + half, y + 124, 12f, Ink.SEPIA, Paint.Align.CENTER)
                    hit(x, y, x + step - 1, y + 134, "entry$k")
                }
                val b = Beast.entries.getOrNull(ui.entry)
                prose(c, if (b == null) "Tap a beast to read what you know of it." else if (b in j.met || (j.slain[b] ?: 0) > 0) b.blurb else "You haven't met this one. Lucky.", 16f, if (tall) 482f else 344f, 17f, Ink.BONE, if (tall) 350f else 606f)
            }
            2 -> Hero.entries.forEachIndexed { k, q -> if (tall) lying(c, q, j, 10f, 50f + k * 107, 360f, false) else person(c, q, j, 12f + k * 124, 50f, 119f, 322f, false) }
            else -> {
                val rows = listOf(
                    "Longest life" to if (j.bestDay == 0) "none yet" else "${j.bestDay} days", "Games started" to "${j.games}", "Lamps relit" to "${j.lampsLit}",
                    "Things made" to "${RECIPES.count { it.makes in j.made }} of ${RECIPES.size}", "Things found" to "${j.found.size} of ${Item.entries.size}",
                    "Beasts met" to "${j.met.size} of ${Beast.entries.size}", "Seasons lived through" to "${j.seasons.size} of ${Season.entries.size}", "Been down a trench cave" to if (j.caved) "yes" else "not yet",
                )
                val x = if (tall) 10f else 60f; val right = if (tall) 370f else 580f
                rows.forEachIndexed { k, (a, b) -> card(c, x, 52f + k * 39, right, 86f + k * 39, if (k % 2 == 0) Ink.PAPER else 0xFFB3A67F.toInt(), 1.2f, 720 + k); text(c, a, x + 16, 76f + k * 39, 20f, Ink.LINE); text(c, b, right - 16, 76f + k * 39, 20f, Ink.RUST, Paint.Align.RIGHT) }
            }
        }
    }

    /** One of them, feet at ([x], [y]). */
    private fun stand(c: Canvas, q: Hero, x: Float, y: Float, size: Float, open: Boolean) {
        c.save(); c.translate(x, y); val z = if (q.bare) size * .66f / .76f else size; c.scale(z, z)
        val a = if (open) 255 else 60
        for (s in listOf(-6f, 6f)) scene.put(c, scene.blocks.leg, s, -36f, a)
        scene.put(c, scene.blocks.coat(q), 0f, -32f, a); scene.put(c, scene.blocks.helmet(q), 0f, -66f, a)
        if (open && !q.bare) { p.color = Ink.BONE; c.drawCircle(1.5f, -95f, 4.2f, p); c.drawCircle(13f, -94.4f, 3.5f, p); p.color = Ink.LINE; c.drawCircle(2.6f, -94.6f, 1.3f, p); c.drawCircle(13.8f, -94f, 1.2f, p) }
        c.restore()
    }

    /** The same card on its side, for a list. */
    private fun lying(c: Canvas, q: Hero, j: Journal, x: Float, y: Float, wide: Float, picked: Boolean) {
        val open = j.unlocked(q); val at = x + 94; val room = wide - 104
        card(c, x, y, x + wide, y + 102, if (picked) Ink.BONE else if (open) Ink.PAPER else 0xFF6B5F4B.toInt(), if (picked) 3f else 1.4f, 740 + q.ordinal)
        stand(c, q, x + 46, y + 95, .56f, open)
        text(c, q.title, at, y + 26, 24f, Ink.LINE); text(c, q.trade, x + wide - 12, y + 25, 15f, Ink.SEPIA, Paint.Align.RIGHT)
        if (open) prose(c, q.bad, at, prose(c, q.good, at, y + 46, 15f, Ink.LINE, room) + 2, 15f, 0xFF7A2415.toInt(), room)
        else text(c, j.progress(q), at, prose(c, "To unlock: " + q.unlock.replaceFirstChar { it.lowercase() }, at, y + 48, 15f, Ink.LINE, room) + 3, 15f, Ink.RUST)
    }

    /** Someone who might go out there. */
    private fun person(c: Canvas, q: Hero, j: Journal, x: Float, y: Float, wide: Float, high: Float, picked: Boolean) {
        val open = j.unlocked(q); val mid = x + wide / 2
        card(c, x, y, x + wide, y + high, if (picked) Ink.BONE else if (open) Ink.PAPER else 0xFF6B5F4B.toInt(), if (picked) 3f else 1.4f, 740 + q.ordinal)
        stand(c, q, mid, y + 124, .76f, open)
        text(c, q.title, mid, y + 144, 24f, Ink.LINE, Paint.Align.CENTER); text(c, q.trade, mid, y + 160, 14.5f, Ink.SEPIA, Paint.Align.CENTER)
        if (open) { val at = prose(c, q.good, mid, y + 180, 14.5f, Ink.LINE, wide - 16, Paint.Align.CENTER); prose(c, q.bad, mid, at + 3, 14.5f, 0xFF7A2415.toInt(), wide - 16, Paint.Align.CENTER) }
        else { val at = prose(c, "To unlock: " + q.unlock.replaceFirstChar { it.lowercase() }, mid, y + 182, 15f, Ink.LINE, wide - 16, Paint.Align.CENTER); text(c, j.progress(q), mid, at + 3, 15f, Ink.RUST, Paint.Align.CENTER) }
    }

    // ---- everything else ----

    fun shade(c: Canvas, a: Int = 150) { p.color = Color.argb(a, 10, 7, 5); c.drawRect(-60f, -10f, w + 60, h + 10, p) }

    fun title(c: Canvas, ui: Ui, canContinue: Boolean) {
        val x = if (tall) w / 2 else inset + 170; var y = if (tall) top + 20 else (h - 400) / 2
        text(c, "The Long", x - 6, y + 92, 58f, Ink.BONE, Paint.Align.CENTER, halo = Ink.LINE)
        c.save(); c.rotate(-3f, x, y + 174); text(c, "Ebb", x, y + 188, 134f, Ink.BONE, Paint.Align.CENTER, halo = Ink.LINE); c.restore()
        text(c, "The sea walked out. It only visits at night.", x, y + 220, 18f, Ink.BONE, Paint.Align.CENTER, halo = Ink.LINE)
        if (tall) y = h - 424 // the name above the fire, the buttons below it
        button(c, if (canContinue) "Continue" else "Start", x, y + 262, 200f, if (canContinue) "continue" else "new")
        if (canContinue && ui.saved.isNotEmpty()) text(c, ui.saved, x, y + 299, 15f, Ink.PAPER, Paint.Align.CENTER, halo = Ink.LINE)
        val row = y + if (canContinue) 326f else 318f
        if (canContinue) { button(c, "New game", x - 52, row, 98f, "new", Ink.PAPER, 36f); button(c, "Journal", x + 52, row, 98f, "journal", Ink.PAPER, 36f); button(c, "How to play", x - 52, row + 42, 98f, "help", Ink.PAPER, 36f); button(c, "Settings", x + 52, row + 42, 98f, "settings", Ink.PAPER, 36f) }
        else { button(c, "How to play", x - 52, row, 98f, "help", Ink.PAPER, 36f); button(c, "Settings", x + 52, row, 98f, "settings", Ink.PAPER, 36f); button(c, "Journal", x, row + 42, 98f, "journal", Ink.PAPER, 36f) }
    }

    fun fresh(c: Canvas, j: Journal, ui: Ui, replaces: Boolean) = sheet(c, if (tall) 380f else 795f, if (tall) 712f else 390f, "none") {
        text(c, "Who goes out?", 18f, 34f, 27f, Ink.BONE)
        if (replaces) text(c, "This replaces your saved game", if (tall) 366f else 777f, 32f, if (tall) 14f else 16f, 0xFFE0A184.toInt(), Paint.Align.RIGHT)
        if (tall) Hero.entries.forEachIndexed { k, q -> val y = 46f + k * 106; lying(c, q, j, 10f, y, 360f, ui.hero == q); hit(8f, y - 2, 372f, y + 104, "hero$k") }
        else Hero.entries.forEachIndexed { k, q -> val x = 12f + k * 155; person(c, q, j, x, 44f, 150f, 252f, ui.hero == q); hit(x, 44f, x + 152, 298f, "hero$k") }
        if (tall) moved(c, 0f, 276f) { stakes(c, ui) } else stakes(c, ui)
    }

    /** How hard, and off you go. */
    private fun stakes(c: Canvas, ui: Ui) {
        for ((k, g) in listOf(true to ("Gentle tide" to "Fall, and wake at the lamp"), false to ("Hard tide" to "One life. That is all")).withIndex()) {
            val x = 12f + k * 178; val on = ui.gentle == g.first
            card(c, x, 306f, x + 172, 352f, if (on) Ink.FLAME else 0xFF5A4A39.toInt(), if (on) 2.2f else 1.2f, 760 + k)
            text(c, g.second.first, x + 10, 325f, 18f, if (on) Ink.LINE else Ink.PAPER); text(c, g.second.second, x + 10, 343f, 14f, if (on) Ink.SEPIA else Ink.PAPER, max = 154f)
            hit(x, 302f, x + 174, 356f, if (g.first) "gentle" else "hard")
        }
        if (tall) { button(c, "Back", 66f, 382f, 108f, "back", Ink.PAPER, 46f); button(c, "Begin", 248f, 382f, 236f, "begin", Ink.RUST, 46f) }
        else { button(c, "Back", 573f, 329f, 84f, "back", Ink.PAPER, 46f); button(c, "Begin", 701f, 329f, 158f, "begin", Ink.RUST, 46f) }
        text(c, if (ui.gentle) "Your pack stays where you fell, for you to fetch." else "Your game is deleted when you die.", 14f, if (tall) 426f else 374f, 15f, Ink.PAPER)
    }

    private class Choice(val id: String, val title: String, val on: Boolean, val note: String, val says: String = if (on) "On" else "Off")

    fun settings(c: Canvas, ui: Ui) = sheet(c, if (tall) 380f else 520f, if (tall) 520f else 384f, "none") {
        text(c, "Settings", 22f, 36f, 30f, Ink.BONE)
        val step = if (tall) 59 else 41; val right = if (tall) 370f else 502f; val left = if (tall) 10f else 18f
        listOf(
            Choice("sound", "Sound", ui.sound, "Surf, wind, music box and knocks"), Choice("buzz", "Vibration", ui.buzz, "A nudge when something hurts you"),
            Choice("autolight", "Light lamps for me", ui.autoLight, "Uses what you carry when it gets dark"), Choice("lefty", "Left-handed", ui.lefty, "Swaps the stick and the buttons"),
            Choice("hints", "Show what to do next", ui.hints, "The line under the tide table"),
            Choice("ink", "Living ink", ui.ink, "Firelight, water, limbs and a restless page. Off runs lighter"),
            Choice("turn", "Screen", ui.turn != Turn.AUTO, "Auto turns with your phone. Wide and Tall stay put", ui.turn.title),
        ).forEachIndexed { k, q ->
            val y = 48f + k * step
            card(c, left, y, right, y + step - 4, Ink.PAPER, 1.3f, 780 + k)
            text(c, q.title, left + 14, y + 17, 19f, Ink.LINE)
            if (tall) prose(c, q.note, left + 14, y + 32, 13.5f, Ink.SEPIA, 262f) else text(c, q.note, left + 14, y + 31, 13.5f, Ink.SEPIA)
            val mid = y + step / 2 - 2
            card(c, right - 76, mid - 13, right - 8, mid + 13, if (q.on) Ink.RUST else 0xFF7C7059.toInt(), 1.5f, 790 + k); text(c, q.says, right - 42, mid + 6, 18f, Ink.BONE, Paint.Align.CENTER)
            hit(left, y, right, y + step - 1, q.id)
        }
        button(c, "Done", if (tall) 190f else 260f, if (tall) 488f else 358f, 140f, "back", Ink.RUST, 40f)
    }

    fun help(c: Canvas, ui: Ui) = sheet(c, if (tall) 380f else 580f, if (tall) 560f else 370f, "none") {
        val (head, lines) = HELP[ui.helpPage]; val last = ui.helpPage == HELP.size - 1
        if (tall) {
            card(c, 8f, 8f, 372f, 552f, Ink.PAPER, 1.8f, 80)
            text(c, head, 190f, 50f, 30f, Ink.LINE, Paint.Align.CENTER)
            lines.forEachIndexed { i, (pic, l) -> val y = 72f + i * 69; picture(c, pic, 42f, y + 24, 40f); prose(c, l, 74f, y + 14, 17f, if (i % 2 == 0) Ink.LINE else Ink.SEPIA, 284f) }
            text(c, "${ui.helpPage + 1} of ${HELP.size}", 26f, 530f, 15f, Ink.SEPIA)
            if (!last) { button(c, "Next", 190f, 524f, 130f, "next", Ink.RUST, 38f); button(c, "Close", 314f, 524f, 90f, "back", Ink.PLUM, 34f) } else button(c, "Got it", 190f, 524f, 130f, "back", Ink.RUST, 38f)
            return@sheet
        }
        card(c, 8f, 8f, 572f, 362f, Ink.PAPER, 1.8f, 80)
        text(c, head, 290f, 48f, 30f, Ink.LINE, Paint.Align.CENTER)
        lines.forEachIndexed { i, (pic, l) -> val y = 66f + i * 40; picture(c, pic, 44f, y + 16, 36f); text(c, l, 74f, y + 21, 18f, if (i % 2 == 0) Ink.LINE else Ink.SEPIA, max = 480f) }
        text(c, "${ui.helpPage + 1} of ${HELP.size}", 40f, 344f, 15f, Ink.SEPIA)
        if (!last) { button(c, "Next", 290f, 336f, 130f, "next", Ink.RUST, 38f); button(c, "Close", 510f, 336f, 90f, "back", Ink.PLUM, 34f) } else button(c, "Got it", 290f, 336f, 130f, "back", Ink.RUST, 38f)
    }

    fun paused(c: Canvas, s: Sim) {
        shade(c)
        val y = (h - 400) / 2
        text(c, "Paused", w / 2, y + 92, 52f, Ink.PAPER, Paint.Align.CENTER)
        text(c, "Day ${s.day}, ${s.season.title}. ${s.hero.title} the ${s.hero.trade.lowercase()}", w / 2, y + 118, 18f, Ink.PAPER, Paint.Align.CENTER, w - 24)
        button(c, "Keep going", w / 2, y + 158, 210f, "resume")
        button(c, "Journal", w / 2 - 54, y + 212, 102f, "journal", Ink.PAPER); button(c, "Settings", w / 2 + 54, y + 212, 102f, "settings", Ink.PAPER)
        button(c, "How to play", w / 2, y + 264, 210f, "help", Ink.PAPER)
        button(c, "Save and leave", w / 2, y + 316, 210f, "title", Ink.PLUM)
    }

    fun over(c: Canvas, s: Sim) {
        shade(c, 185)
        val y = (h - 400) / 2
        text(c, "The tide took ${s.hero.title}", w / 2, y + 140, 54f, Ink.BONE, Paint.Align.CENTER, w - if (tall) 30 else 60)
        text(c, if (s.day == 1) "Before the first morning" else "After ${s.day - 1} night" + if (s.day == 2) "" else "s", w / 2, y + 176, 23f, Ink.PAPER, Paint.Align.CENTER)
        text(c, "Your journal remembers everything you found and made.", w / 2, y + 200, 17f, Ink.PAPER, Paint.Align.CENTER, w - 24)
        button(c, "Try again", w / 2, y + 244, 180f, "new"); button(c, "Journal", w / 2 - 47, y + 298, 86f, "journal", Ink.PAPER); button(c, "Title", w / 2 + 47, y + 298, 86f, "title", Ink.PAPER)
    }

    fun victory(c: Canvas, s: Sim) {
        shade(c, 165)
        val y = (h - 400) / 2
        text(c, "The sea came home", w / 2, y + 130, 58f, Ink.FLAME, Paint.Align.CENTER, w - if (tall) 30 else 60)
        prose(c, "On day ${s.day} the Dead Lamp burned again, and the tide turned gentle.", w / 2, y + 168, 20f, Ink.PAPER, min(w - 40, 700f), Paint.Align.CENTER)
        button(c, "Stay a while", w / 2, y + 226, 190f, "resume"); button(c, "Title", w / 2, y + 280, 190f, "title", Ink.PAPER)
    }

    private companion object {
        val LAMPS = listOf(Item.BRASS_LANTERN, Item.LANTERN, Item.TORCH)
        val HELP = listOf(
            "Getting about" to listOf(
                Item.BOOTS to "Drag on the left to walk, or tap any spot to go there.",
                Item.HATCHET to "The big round button does whatever is closest. Hold it to keep working.",
                Item.HAND_NET to "Or tap a thing in the world to go and deal with it.",
                Item.GRAPES to "Tap something in your pack to use it. Hold a finger on it for more.",
                Item.ROAST to "Tap the Belly gauge to eat the plainest food you carry.",
                Item.SIGNPOST to "The map fills in as you walk. Signposts give you an arrow home.",
            ),
            "Staying alive" to listOf(
                Item.DRIFTFIRE to "Each night a ghost tide rises. Out of the light you soak, then drown.",
                Item.TORCH to "Fires, lamps and torches keep a dry circle. Feed a fire until morning.",
                Item.WIDOW_LURE to "Yellow lights moving in the dark are not lanterns.",
                Item.JERKY to "Food rots. Dry it on a rack or pack it in salt before it does.",
                Item.TIDE_BELL to "Every fifth night is a king tide: smaller lights, more teeth.",
                Item.WALL to "The season changes every four days. The map says what is coming.",
            ),
            "Keeping your nerve" to listOf(
                Item.LANTERN to "Nerve is how well you hold together. The dark, the fog and caves wear it down.",
                Item.HEARTH to "A warm fire mends it. So do a good meal, a night's sleep and the Dead Lamp.",
                Item.CLOAK to "When it runs low, tide wraiths step out of the dark and come for you.",
                Item.CLUB to "Strike a wraith down, or steady your nerve, and it is gone.",
                Item.BOOTS to "Step shows up when something means you harm. It dodges the blow.",
                Item.SHELL_ARMOUR to "Boatbacks look after each other. Hit one and the herd will answer.",
            ),
            "Making things" to listOf(
                Item.PICK to "Start with a hatchet, a pick and a driftfire.",
                Item.BENCH to "Build a tinker's bench for better gear, then a kiln for brass and glass.",
                Item.CHEST to "Stand near your chests and you can craft straight out of them.",
                Item.SPADE to "In the craft list, tap a missing part to see where it comes from.",
                Item.TIDE_GLASS to "Oddities need logbook pages. Search satchels, wrecks and buried chests.",
                Item.LENS to "Mend the Dead Lamp seven times to bring the sea home.",
            ),
        )
    }
}
