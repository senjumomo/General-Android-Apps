package com.longebb.game

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random

class Thing(val kind: Kind, var x: Float, var y: Float, val variant: Int = 0) {
    var hp = 0
    /** Seconds until it grows back; above 0 means picked bare or felled. */
    var regrow = 0f
    var fuel = 0f
    var item: Item? = null
    var count = 0
    var dur = 0
    /** Purely visual wobble after being hit. */
    var shake = 0f
    var fresh = 1f
    /** What a sea chest holds. */
    var store: ArrayList<Slot>? = null
    /** Set once it leaves the world, so nobody keeps walking toward it. */
    var gone = false
}

class Mob(val beast: Beast, var x: Float, var y: Float) {
    var hp = beast.hp
    val homeX = x
    val homeY = y
    var vx = 0f
    var vy = 0f
    var think = 0f
    var angry = 0f
    /** Counts down to the bite once a beast commits to it. */
    var windup = 0f
    var cooldown = 0f
    var hurt = 0f
    var faceLeft = false
    var walk = 0f
    /** 0 standing, 1 in full stride. Only the drawing cares. */
    var gait = 0f
    var pinned = 0f
    var scared = 0f
    /** Bosses and lungers count down to their next trick here. */
    var trick = 4f
    /** 0 to 1 while a toll or a snuffing spreads outward; purely for show past the moment it lands. */
    var ring = 0f
    /** Has it noticed you? Snapjaws and urchins sit still until they do. */
    var awake = false
}

/** The bare seabed: a biome per cell, and everything standing on it. */
class World(val seed: Long, val cave: Boolean = false) {
    val biomes = ByteArray(SIZE * SIZE)
    val things = ArrayList<Thing>()
    val mobs = ArrayList<Mob>()
    /** Everything the player set down, so lights and stations are quick to find. */
    val built = ArrayList<Thing>()
    /** Cells the player has been near, for the map. */
    val seen = ByteArray(SIZE * SIZE)
    /** When the player last left; growth and burning catch up from here. */
    var leftAt = 0f
    private val grid = Array(SIZE * SIZE) { ArrayList<Thing>(2) }

    fun biomeAt(cx: Int, cy: Int): Biome =
        if (cx !in 0 until SIZE || cy !in 0 until SIZE) Biome.TRENCH else BIOMES[biomes[cy * SIZE + cx].toInt()]

    fun biomeAt(x: Float, y: Float) = biomeAt(cell(x), cell(y))

    private fun bucket(x: Float, y: Float) =
        grid[cell(y).coerceIn(0, SIZE - 1) * SIZE + cell(x).coerceIn(0, SIZE - 1)]

    fun add(t: Thing) = t.also { things.add(it); bucket(it.x, it.y).add(it); if (it.kind.built) built.add(it) }

    fun remove(t: Thing) {
        things.remove(t)
        bucket(t.x, t.y).remove(t)
        if (t.kind.built) built.remove(t)
        t.gone = true
    }

    inline fun near(x: Float, y: Float, r: Float, visit: (Thing) -> Unit) =
        within(x - r, y - r, x + r, y + r, visit)

    inline fun within(x0: Float, y0: Float, x1: Float, y1: Float, visit: (Thing) -> Unit) {
        for (cy in maxOf(0, cell(y0))..minOf(SIZE - 1, cell(y1)))
            for (cx in maxOf(0, cell(x0))..minOf(SIZE - 1, cell(x1))) {
                val b = bucketAt(cx, cy)
                for (i in b.indices) visit(b[i])
            }
    }

    fun bucketAt(cx: Int, cy: Int): List<Thing> = grid[cy * SIZE + cx]

    fun free(x: Float, y: Float, r: Float): Boolean {
        if (biomeAt(x, y) == Biome.TRENCH) return false
        near(x, y, 130f) { if (it.kind.radius > 0 && hypot(it.x - x, it.y - y) < it.kind.radius + r) return false }
        return true
    }

    fun generate() {
        val r = Random(seed)
        val s1 = r.nextInt(); val s2 = r.nextInt(); val s3 = r.nextInt()
        val c = SIZE / 2
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val d = hypot((x - c).toFloat(), (y - c).toFloat())
            val edge = d / (SIZE * 0.44f) + (noise(x / 9f, y / 9f, s1) - 0.5f) * 0.55f
            val a = noise(x / 11f, y / 11f, s2)
            val b = noise(x / 11f, y / 11f, s3)
            val biome = when {
                edge > 1f || x < 2 || y < 2 || x > SIZE - 3 || y > SIZE - 3 -> Biome.TRENCH
                d < 5 -> Biome.SAND
                a > 0.6f -> Biome.KELP
                a < 0.36f -> Biome.CORAL
                b > 0.62f -> Biome.WRECKS
                b < 0.34f -> Biome.SALT
                else -> Biome.SAND
            }
            biomes[y * SIZE + x] = biome.ordinal.toByte()
        }
        drownIslands(c)
        add(Thing(Kind.LIGHTHOUSE, MID, MID - 90f))
        for (y in 0 until SIZE) for (x in 0 until SIZE) populate(x, y, r)
        // Every world must be winnable and every first morning survivable.
        repeat(6) { scatter(r, Kind.CLAM, 900f, 2600f) }
        repeat(6) { scatter(r, Kind.BOULDER, 400f, 1500f) }
        repeat(4) { scatter(r, Kind.WRECK, 700f, 2200f) }
        repeat(8) { scatter(r, Kind.DRIFTWOOD, 120f, 480f) }
        repeat(6) { scatter(r, Kind.SHELLS, 120f, 480f) }
        repeat(6) { scatter(r, Kind.EELGRASS, 120f, 480f) }
        repeat(4) { scatter(r, Kind.GRAPES, 200f, 700f) }
        enrich(r)
        spawnMobs(r, 90)
    }

    /** The second layer: newer materials and places. Also run on worlds saved before these existed. */
    fun enrich(r: Random) {
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val roll = r.nextFloat()
            fun pick(vararg table: Pair<Kind, Float>): Kind? {
                var acc = 0f
                for ((k, p) in table) { acc += p; if (roll < acc) return k }
                return null
            }
            val kind = when (biomeAt(x, y)) {
                Biome.SAND -> pick(Kind.BONES to .02f, Kind.CLAY_BED to .03f)
                Biome.KELP -> pick(Kind.SEA_KALE to .08f, Kind.BONES to .01f)
                Biome.CORAL -> pick(Kind.CORAL_TREE to .16f)
                Biome.WRECKS -> pick(Kind.BONES to .04f, Kind.CLAY_BED to .02f)
                Biome.SALT -> pick(Kind.SALT_CRUST to .16f, Kind.CLAY_BED to .06f, Kind.BONES to .03f)
                else -> null
            } ?: continue
            val px = (x + .2f + r.nextFloat() * .6f) * CELL; val py = (y + .2f + r.nextFloat() * .6f) * CELL
            if (hypot(px - MID, py - MID) > 220f) plant(kind, px, py, r)
        }
        repeat(6) { scatter(r, Kind.CLAY_BED, 300f, 1700f) }
        repeat(5) { scatter(r, Kind.BONES, 300f, 1700f) }
        repeat(4) { scatter(r, Kind.SALT_CRUST, 500f, 2200f) }
        repeat(5) { scatter(r, Kind.CORAL_TREE, 500f, 2300f) }
        repeat(5) { scatter(r, Kind.SEA_KALE, 300f, 1700f) }
        repeat(3) { scatter(r, Kind.CAVE_MOUTH, 800f, 2500f) }
        repeat(7) { scatter(r, Kind.BURIED_CHEST, 700f, 3000f) }
        scatter(r, Kind.WHALE, 1100f, 2700f)?.let { w -> repeat(9) { near(r, Kind.BONES, w, 110f, 260f) } }
        // Somebody camped here once. Several somebodies.
        repeat(4) {
            scatter(r, Kind.SATCHEL, 800f, 2800f)?.let { s ->
                near(r, Kind.FIRE, s, 60f, 100f); near(r, Kind.TENT, s, 100f, 170f)?.hp = 1
                near(r, Kind.BONES, s, 60f, 200f); near(r, Kind.DRIFTWOOD, s, 60f, 200f); near(r, Kind.SCRAP_HEAP, s, 60f, 200f)
            }
        }
    }

    private fun near(r: Random, kind: Kind, t: Thing, min: Float, max: Float): Thing? {
        repeat(20) {
            val a = r.nextFloat() * TAU; val d = min + r.nextFloat() * (max - min)
            plant(kind, t.x + kotlin.math.cos(a) * d, t.y + kotlin.math.sin(a) * d, r)?.let { return it }
        }
        return null
    }

    /** Down in the trench: winding passages that the tide never leaves. */
    fun generateCave() {
        val r = Random(seed)
        val s1 = r.nextInt(); val s2 = r.nextInt(); val s3 = r.nextInt()
        val c = SIZE / 2
        var width = .075f
        do {
            for (y in 0 until SIZE) for (x in 0 until SIZE) {
                val d = hypot((x - c).toFloat(), (y - c).toFloat())
                val passage = kotlin.math.abs(noise(x / 8f, y / 8f, s1) - .5f) < width || noise(x / 7f, y / 7f, s2) > .74f
                val floor = d < 3.5f || passage && d < SIZE * .4f
                biomes[y * SIZE + x] = (if (!floor) Biome.TRENCH else if (noise(x / 6f, y / 6f, s3) > .6f) Biome.GLOWBED else Biome.CAVE).ordinal.toByte()
            }
            drownIslands(c)
            width += .02f
        } while (biomes.count { it.toInt() != 0 } < 750)
        add(Thing(Kind.CAVE_ROPE, MID, MID - 60f))
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val b = biomeAt(x, y)
            if (b == Biome.TRENCH) continue
            var roll = r.nextFloat()
            val table = if (b == Biome.GLOWBED) listOf(Kind.GLOWCAP to .26f, Kind.SEA_GLASS to .06f, Kind.OIL_SEEP to .05f, Kind.CLAM to .05f)
            else listOf(Kind.SEA_GLASS to .07f, Kind.OIL_SEEP to .05f, Kind.BOULDER to .07f, Kind.BONES to .06f, Kind.SCRAP_HEAP to .05f, Kind.GLOWCAP to .03f, Kind.CLAM to .04f)
            val kind = table.firstOrNull { roll -= it.second; roll < 0 }?.first ?: continue
            val px = (x + .25f + r.nextFloat() * .5f) * CELL; val py = (y + .25f + r.nextFloat() * .5f) * CELL
            if (hypot(px - MID, py - MID) > 150f) plant(kind, px, py, r)
        }
        repeat(5) { scatter(r, Kind.BURIED_CHEST, 700f, 2700f) }
        repeat(2) { scatter(r, Kind.SATCHEL, 600f, 2700f) }
        spawnMobs(r, 300)
        placeWidow()
    }

    /** She keeps to the floor furthest from the way out. */
    fun placeWidow() {
        var best = 0; var far = 0f
        for (i in biomes.indices) if (biomes[i].toInt() != 0) {
            val d = hypot(i % SIZE + .5f - SIZE / 2f, i / SIZE + .5f - SIZE / 2f)
            if (d > far) { far = d; best = i }
        }
        mobs.add(Mob(Beast.WIDOW, (best % SIZE + .5f) * CELL, (best / SIZE + .5f) * CELL))
    }

    /** Anything not reachable on foot from the middle becomes trench. */
    private fun drownIslands(c: Int) {
        val seen = BooleanArray(SIZE * SIZE)
        val stack = ArrayDeque(listOf(c * SIZE + c))
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            if (seen[i] || biomes[i].toInt() == 0) continue
            seen[i] = true
            stack.add(i - 1); stack.add(i + 1); stack.add(i - SIZE); stack.add(i + SIZE)
        }
        for (i in seen.indices) if (!seen[i]) biomes[i] = 0
    }

    private fun populate(cx: Int, cy: Int, r: Random) {
        val biome = biomeAt(cx, cy)
        if (biome == Biome.TRENCH) return
        val roll = r.nextFloat()
        fun pick(vararg table: Pair<Kind, Float>): Kind? {
            var acc = 0f
            for ((k, p) in table) { acc += p; if (roll < acc) return k }
            return null
        }
        val kind = when (biome) {
            Biome.SAND -> pick(Kind.EELGRASS to .13f, Kind.DRIFTWOOD to .06f, Kind.SHELLS to .06f, Kind.GRAPES to .05f, Kind.MAST_KELP to .03f, Kind.BOULDER to .02f)
            Biome.KELP -> pick(Kind.MAST_KELP to .25f, Kind.EELGRASS to .14f, Kind.GRAPES to .05f, Kind.DRIFTWOOD to .06f)
            Biome.CORAL -> pick(Kind.GRAPES to .14f, Kind.CLAM to .05f, Kind.SHELLS to .08f, Kind.BOULDER to .05f)
            Biome.WRECKS -> pick(Kind.WRECK to .11f, Kind.SCRAP_HEAP to .08f, Kind.DRIFTWOOD to .14f)
            Biome.SALT -> pick(Kind.BOULDER to .24f, Kind.SHELLS to .08f)
            else -> null
        } ?: return
        val x = (cx + 0.2f + r.nextFloat() * 0.6f) * CELL
        val y = (cy + 0.2f + r.nextFloat() * 0.6f) * CELL
        if (hypot(x - MID, y - MID) < 170f) return
        plant(kind, x, y, r)
    }

    fun plant(kind: Kind, x: Float, y: Float, r: Random): Thing? {
        if (!free(x, y, maxOf(24f, kind.radius))) return null
        return add(Thing(kind, x, y, r.nextInt(3)).also { it.hp = toughness(kind) })
    }

    private fun scatter(r: Random, kind: Kind, min: Float, max: Float): Thing? {
        repeat(250) {
            val a = r.nextFloat() * TAU
            val d = min + r.nextFloat() * (max - min)
            plant(kind, MID + kotlin.math.cos(a) * d, MID + kotlin.math.sin(a) * d, r)?.let { return it }
        }
        return null
    }

    fun spawnMobs(r: Random, tries: Int, avoidX: Float = MID, avoidY: Float = MID, apart: Float = 650f) {
        repeat(tries) {
            val x = r.nextFloat() * SIZE * CELL
            val y = r.nextFloat() * SIZE * CELL
            if (hypot(x - avoidX, y - avoidY) < apart || !free(x, y, 40f)) return@repeat
            val roll = r.nextFloat()
            val beast = when (biomeAt(x, y)) {
                Biome.KELP -> if (roll < .6f) Beast.JELLY else Beast.SKITTER
                Biome.CORAL -> if (roll < .42f) Beast.PINCHER else if (roll < .58f) Beast.MIMIC else Beast.SKITTER
                Biome.WRECKS -> if (roll < .55f) Beast.PINCHER else Beast.BOATBACK
                Biome.SALT -> if (roll < .4f) Beast.BOATBACK else if (roll < .7f) Beast.URCHIN else Beast.SKITTER
                Biome.CAVE, Biome.GLOWBED -> if (roll < .5f) Beast.EEL else if (roll < .8f) Beast.JELLY else Beast.SKITTER
                else -> if (roll < .2f) Beast.BOATBACK else if (roll < .33f) Beast.JELLY else if (roll < .42f) Beast.URCHIN else Beast.SKITTER
            }
            mobs.add(Mob(beast, x, y))
        }
    }

    companion object {
        const val SIZE = 72
        const val CELL = 100f
        const val MID = SIZE * CELL / 2
        const val TAU = 6.2831855f
        val BIOMES = Biome.entries.toTypedArray()

        fun cell(v: Float) = floor(v / CELL).toInt()

        fun toughness(k: Kind) = when (k) {
            Kind.MAST_KELP, Kind.BOULDER -> 4
            Kind.WRECK, Kind.CLAM -> 5
            Kind.CORAL_TREE, Kind.CLAY_BED -> 3
            Kind.BURIED_CHEST, Kind.GATE -> 4
            Kind.WALL, Kind.SPIKES, Kind.TRAP -> 6
            Kind.WHALE -> 14
            else -> 1
        }

        fun hash(x: Int, y: Int, s: Int): Float {
            var h = x * 374761393 + y * 668265263 + s * 982451653
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xffffff) / 16777216f
        }

        fun noise(x: Float, y: Float, s: Int): Float {
            val xi = floor(x).toInt(); val yi = floor(y).toInt()
            fun ease(t: Float) = t * t * (3 - 2 * t)
            val u = ease(x - xi); val v = ease(y - yi)
            val top = hash(xi, yi, s) * (1 - u) + hash(xi + 1, yi, s) * u
            val low = hash(xi, yi + 1, s) * (1 - u) + hash(xi + 1, yi + 1, s) * u
            return top * (1 - v) + low * v
        }
    }
}
