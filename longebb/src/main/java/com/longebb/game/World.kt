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
}

/** The bare seabed: a biome per cell, and everything standing on it. */
class World(val seed: Long) {
    val biomes = ByteArray(SIZE * SIZE)
    val things = ArrayList<Thing>()
    val mobs = ArrayList<Mob>()
    private val grid = Array(SIZE * SIZE) { ArrayList<Thing>(2) }

    fun biomeAt(cx: Int, cy: Int): Biome =
        if (cx !in 0 until SIZE || cy !in 0 until SIZE) Biome.TRENCH else BIOMES[biomes[cy * SIZE + cx].toInt()]

    fun biomeAt(x: Float, y: Float) = biomeAt(cell(x), cell(y))

    private fun bucket(x: Float, y: Float) =
        grid[cell(y).coerceIn(0, SIZE - 1) * SIZE + cell(x).coerceIn(0, SIZE - 1)]

    fun add(t: Thing) = t.also { things.add(it); bucket(it.x, it.y).add(it) }

    fun remove(t: Thing) {
        things.remove(t)
        bucket(t.x, t.y).remove(t)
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
        spawnMobs(r, 60)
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
            Biome.TRENCH -> null
        } ?: return
        val x = (cx + 0.2f + r.nextFloat() * 0.6f) * CELL
        val y = (cy + 0.2f + r.nextFloat() * 0.6f) * CELL
        if (hypot(x - MID, y - MID) < 170f) return
        plant(kind, x, y, r)
    }

    fun plant(kind: Kind, x: Float, y: Float, r: Random): Boolean {
        if (!free(x, y, maxOf(24f, kind.radius))) return false
        add(Thing(kind, x, y, r.nextInt(3)).also { it.hp = toughness(kind) })
        return true
    }

    private fun scatter(r: Random, kind: Kind, min: Float, max: Float) {
        repeat(60) {
            val a = r.nextFloat() * TAU
            val d = min + r.nextFloat() * (max - min)
            if (plant(kind, MID + kotlin.math.cos(a) * d, MID + kotlin.math.sin(a) * d, r)) return
        }
    }

    fun spawnMobs(r: Random, tries: Int, avoidX: Float = MID, avoidY: Float = MID) {
        repeat(tries) {
            val x = r.nextFloat() * SIZE * CELL
            val y = r.nextFloat() * SIZE * CELL
            if (hypot(x - avoidX, y - avoidY) < 650f || !free(x, y, 40f)) return@repeat
            val roll = r.nextFloat()
            val beast = when (biomeAt(x, y)) {
                Biome.KELP -> if (roll < .6f) Beast.JELLY else Beast.SKITTER
                Biome.CORAL -> if (roll < .5f) Beast.PINCHER else Beast.SKITTER
                Biome.WRECKS -> if (roll < .55f) Beast.PINCHER else Beast.BOATBACK
                Biome.SALT -> if (roll < .5f) Beast.BOATBACK else Beast.SKITTER
                else -> if (roll < .2f) Beast.BOATBACK else if (roll < .35f) Beast.JELLY else Beast.SKITTER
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
