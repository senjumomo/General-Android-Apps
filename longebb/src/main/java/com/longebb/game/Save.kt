package com.longebb.game

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.random.Random

/** A flat binary save. Games from versions 1 and 2 are read and brought up to date. */
object Save {
    private const val VERSION = 3

    fun write(s: Sim, out: OutputStream) = DataOutputStream(out.buffered()).use { o ->
        o.writeInt(VERSION); o.writeLong(s.seed); o.writeUTF(s.hero.name)
        for (f in floatArrayOf(s.x, s.y, s.health, s.belly, s.dry, s.nerve, s.time, s.mouthX, s.mouthY, s.graveX, s.graveY, s.held)) o.writeFloat(f)
        for (b in booleanArrayOf(s.won, s.gentle, s.graveCave, s.hasGrave, s.world.cave)) o.writeBoolean(b)
        o.writeInt(s.stage); o.writeInt(s.widowFell); o.writeUTF(s.pinned?.name ?: "")
        o.writeInt(s.mended.size); for ((i, n) in s.mended) { o.writeUTF(i.name); o.writeInt(n) }
        o.writeInt(s.learned.size); for (i in s.learned) o.writeUTF(i.name)
        o.writeInt(s.boons.size); for ((b, t) in s.boons) { o.writeUTF(b.name); o.writeFloat(t) }
        slots(o, s.slots)
        world(o, s.surface); world(o, s.caves)
    }

    private fun slots(o: DataOutputStream, list: List<Slot>) {
        o.writeInt(list.size)
        for (k in list) { o.writeUTF(k.item.name); o.writeInt(k.count); o.writeInt(k.dur); o.writeFloat(k.fresh); o.writeBoolean(k.on) }
    }

    private fun world(o: DataOutputStream, w: World) {
        o.write(w.biomes); o.write(w.seen); o.writeFloat(w.leftAt)
        o.writeInt(w.things.size)
        for (t in w.things) {
            o.writeUTF(t.kind.name); o.writeFloat(t.x); o.writeFloat(t.y); o.writeInt(t.variant)
            o.writeInt(t.hp); o.writeFloat(t.regrow); o.writeFloat(t.fuel)
            o.writeUTF(t.item?.name ?: ""); o.writeInt(t.count); o.writeInt(t.dur); o.writeFloat(t.fresh)
            o.writeBoolean(t.store != null); t.store?.let { slots(o, it) }
        }
        o.writeInt(w.mobs.size)
        for (m in w.mobs) { o.writeUTF(m.beast.name); o.writeFloat(m.homeX); o.writeFloat(m.homeY); o.writeFloat(m.x); o.writeFloat(m.y); o.writeFloat(m.hp) }
    }

    /** Null when the save is missing, damaged or from a version this one can't read. */
    fun read(input: InputStream): Sim? = try {
        DataInputStream(input.buffered()).use { i -> when (i.readInt()) { VERSION -> current(i, hasNerve = true); 2 -> current(i, hasNerve = false); 1 -> first(i); else -> null } }
    } catch (_: java.io.IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun current(i: DataInputStream, hasNerve: Boolean) = Sim(i.readLong(), fresh = false, hero = Hero.valueOf(i.readUTF())).apply {
        x = i.readFloat(); y = i.readFloat(); health = i.readFloat(); belly = i.readFloat(); dry = i.readFloat()
        nerve = if (hasNerve) i.readFloat() else 100f
        time = i.readFloat()
        mouthX = i.readFloat(); mouthY = i.readFloat(); graveX = i.readFloat(); graveY = i.readFloat(); held = i.readFloat()
        won = i.readBoolean(); gentle = i.readBoolean(); graveCave = i.readBoolean(); hasGrave = i.readBoolean()
        val below = i.readBoolean()
        stage = i.readInt(); widowFell = i.readInt(); pinned = item(i.readUTF())
        repeat(i.readInt()) { mended[Item.valueOf(i.readUTF())] = i.readInt() }
        repeat(i.readInt()) { learned += Item.valueOf(i.readUTF()) }
        repeat(i.readInt()) { boons[Boon.valueOf(i.readUTF())] = i.readFloat() }
        slots(i, slots)
        world(i, surface); world(i, caves)
        if (below) world = caves
    }

    private fun item(n: String) = if (n.isEmpty()) null else Item.valueOf(n)

    private fun slots(i: DataInputStream, into: ArrayList<Slot>) = repeat(i.readInt()) {
        into += Slot(Item.valueOf(i.readUTF()), i.readInt(), i.readInt(), i.readFloat(), i.readBoolean())
    }

    private fun world(i: DataInputStream, w: World) {
        i.readFully(w.biomes); i.readFully(w.seen); w.leftAt = i.readFloat()
        repeat(i.readInt()) {
            val t = Thing(Kind.valueOf(i.readUTF()), i.readFloat(), i.readFloat(), i.readInt())
            t.hp = i.readInt(); t.regrow = i.readFloat(); t.fuel = i.readFloat()
            t.item = item(i.readUTF()); t.count = i.readInt(); t.dur = i.readInt(); t.fresh = i.readFloat()
            if (i.readBoolean()) t.store = ArrayList<Slot>().also { slots(i, it) }
            w.add(t)
        }
        repeat(i.readInt()) {
            val b = Beast.valueOf(i.readUTF())
            w.mobs += Mob(b, i.readFloat(), i.readFloat()).also { m -> m.x = i.readFloat(); m.y = i.readFloat(); m.hp = i.readFloat() }
        }
    }

    /** The first release: one world, three repairs, nothing worn but a lantern and an oilskin. */
    private fun first(i: DataInputStream) = Sim(i.readLong(), fresh = false).apply {
        x = i.readFloat(); y = i.readFloat(); health = i.readFloat(); belly = i.readFloat(); dry = i.readFloat(); time = i.readFloat()
        stage = i.readInt(); won = i.readBoolean()
        val lit = i.readBoolean(); val worn = i.readBoolean()
        repeat(i.readInt()) { mended[Item.valueOf(i.readUTF())] = i.readInt() }
        repeat(i.readInt()) { slots += Slot(Item.valueOf(i.readUTF()), i.readInt(), i.readInt()) }
        i.readFully(surface.biomes)
        repeat(i.readInt()) {
            val t = Thing(Kind.valueOf(i.readUTF()), i.readFloat(), i.readFloat(), i.readInt())
            t.hp = i.readInt(); t.regrow = i.readFloat(); t.fuel = i.readFloat()
            t.item = item(i.readUTF()); t.count = i.readInt(); t.dur = i.readInt()
            surface.add(t)
        }
        repeat(i.readInt()) { surface.mobs += Mob(Beast.valueOf(i.readUTF()), i.readFloat(), i.readFloat()).also { it.hp = i.readFloat() } }
        slots.firstOrNull { it.item == Item.LANTERN }?.on = lit
        slots.firstOrNull { it.item == Item.OILSKIN }?.on = worn
        if (won) stage = REPAIRS.size
        // The third repair asks for different things now; hand back what was already given to it.
        else for ((k, n) in mended.toMap()) if (REPAIRS[stage].needs.none { it.first == k }) { mended -= k; spill(k, n, x + 40f, y + 20f) }
        surface.enrich(Random(seed xor 0x2222))
        if (day > 10 && !won) surface.mobs += Mob(Beast.TOLLER, World.MID + 900f, World.MID).takeIf { surface.free(it.x, it.y, 60f) } ?: return@apply
    }
}
