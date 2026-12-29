package com.longebb.game

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/** A flat binary save. Bump [VERSION] on any change; old saves are then ignored. */
object Save {
    private const val VERSION = 1

    fun write(s: Sim, out: OutputStream) = DataOutputStream(out.buffered()).use { o ->
        o.writeInt(VERSION); o.writeLong(s.seed)
        for (f in floatArrayOf(s.x, s.y, s.health, s.belly, s.dry, s.time)) o.writeFloat(f)
        o.writeInt(s.stage); o.writeBoolean(s.won); o.writeBoolean(s.lanternLit); o.writeBoolean(s.wearing)
        o.writeInt(s.mended.size)
        for ((i, n) in s.mended) { o.writeUTF(i.name); o.writeInt(n) }
        o.writeInt(s.slots.size)
        for (k in s.slots) { o.writeUTF(k.item.name); o.writeInt(k.count); o.writeInt(k.dur) }
        o.write(s.world.biomes)
        o.writeInt(s.world.things.size)
        for (t in s.world.things) {
            o.writeUTF(t.kind.name); o.writeFloat(t.x); o.writeFloat(t.y); o.writeInt(t.variant)
            o.writeInt(t.hp); o.writeFloat(t.regrow); o.writeFloat(t.fuel)
            o.writeUTF(t.item?.name ?: ""); o.writeInt(t.count); o.writeInt(t.dur)
        }
        o.writeInt(s.world.mobs.size)
        for (m in s.world.mobs) { o.writeUTF(m.beast.name); o.writeFloat(m.x); o.writeFloat(m.y); o.writeFloat(m.hp) }
    }

    /** Null when the save is missing, damaged or from another version. */
    fun read(input: InputStream): Sim? = try {
        DataInputStream(input.buffered()).use { i ->
            if (i.readInt() != VERSION) null else Sim(i.readLong(), fresh = false).apply {
                x = i.readFloat(); y = i.readFloat(); health = i.readFloat()
                belly = i.readFloat(); dry = i.readFloat(); time = i.readFloat()
                stage = i.readInt(); won = i.readBoolean(); lanternLit = i.readBoolean(); wearing = i.readBoolean()
                repeat(i.readInt()) { mended[Item.valueOf(i.readUTF())] = i.readInt() }
                repeat(i.readInt()) { slots += Slot(Item.valueOf(i.readUTF()), i.readInt(), i.readInt()) }
                i.readFully(world.biomes)
                repeat(i.readInt()) {
                    val t = Thing(Kind.valueOf(i.readUTF()), i.readFloat(), i.readFloat(), i.readInt())
                    t.hp = i.readInt(); t.regrow = i.readFloat(); t.fuel = i.readFloat()
                    t.item = i.readUTF().takeIf { it.isNotEmpty() }?.let { Item.valueOf(it) }
                    t.count = i.readInt(); t.dur = i.readInt()
                    world.add(t)
                }
                repeat(i.readInt()) {
                    world.mobs += Mob(Beast.valueOf(i.readUTF()), i.readFloat(), i.readFloat()).also { it.hp = i.readFloat() }
                }
            }
        }
    } catch (_: java.io.IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
