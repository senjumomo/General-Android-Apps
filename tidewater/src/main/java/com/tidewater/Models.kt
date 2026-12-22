package com.tidewater

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.hypot
import kotlin.math.sin

fun direct(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
fun direct(data: ByteArray): ByteBuffer = direct(data.size).put(data).also { it.flip() }

fun inflate(data: ByteArray, size: Int): ByteArray {
    val out = ByteArray(size)
    val z = Inflater(true)
    z.setInput(data)
    var n = 0
    while (n < size) {
        val got = z.inflate(out, n, size - n)
        check(got > 0 || !z.finished()) { "scene data is cut short" }
        n += got
    }
    z.end()
    return out
}

/** A run of triangles and the box it fills. */
class Cluster(val start: Int, val count: Int, val box: FloatArray)

/** One rock mesh, delta-coded by tools/tidewater/pack.py. Positions are shares of the scene box, normals octahedral. */
class RockMesh(raw: ByteArray, head: Json, tag: String) {
    private val part = head[tag]
    val vertices = part["nv"].int
    val indices = part["ni"].int
    val clusters = part["cl"].list.map { c -> Cluster(c[0].int, c[1].int, FloatArray(6) { c[it + 2].float }) }
    val positions = direct(vertices * 8)
    val normals = direct(vertices * 4) // octahedral x, y, then ambient occlusion
    val triangles = direct(indices * 4)

    /** Path-traced light for each baked sun position: square roots, RGBA. */
    val light: List<ByteBuffer>

    init {
        fun at(k: String) = head[tag + k][0].int
        val nv = vertices
        val p = at("P")
        for (i in 0 until nv) positions.putShort(i * 8 + 6, -1) // w = 1: the shadow map uses it as is
        for (c in 0..2) {
            var a = 0
            for (i in 0 until nv) {
                val o = p + (c * nv + i) * 2
                a = (a + (raw[o].toInt() and 255) + ((raw[o + 1].toInt() and 255) shl 8)) and 0xffff
                positions.putShort((i * 4 + c) * 2, a.toShort())
            }
        }
        val n = at("N")
        val ao = at("A")
        for (i in 0 until nv) {
            normals.put(i * 4, raw[n + i])
            normals.put(i * 4 + 1, raw[n + nv + i])
            normals.put(i * 4 + 2, ((raw[ao + i].toInt() and 255) - 128).toByte())
        }
        val f = at("I")
        var high = -1
        for (i in 0 until indices) {
            val v = high + 1 - ((raw[f + i].toInt() and 255) + ((raw[f + indices + i].toInt() and 255) shl 8) + ((raw[f + 2 * indices + i].toInt() and 255) shl 16))
            triangles.putInt(i * 4, v)
            if (v > high) high = v
        }
        val g = at("G")
        light = List(head["keys"].list.size) { k ->
            val b = direct(nv * 4)
            for (c in 0..2) {
                var a = 0
                val o = g + (k * 3 + c) * nv
                for (i in 0 until nv) { a = (a + raw[o + i]) and 255; b.put(i * 4 + c, a.toByte()) }
            }
            b
        }
    }
}

/** Coarse distance to the nearest rock, used to keep the camera out of it. */
class RockDistance(raw: ByteArray, head: Json) {
    private val grid = raw.copyOfRange(head["near"][0].int, head["near"][0].int + head["near"][1].int)
    private fun at(i: Int, j: Int, k: Int) = (grid[i + 48 * (j + 30 * k)].toInt() and 255) / 51f - 1

    operator fun invoke(x: Float, y: Float, z: Float): Float {
        val u = ((x + 8) * 3 - .5f).coerceIn(0f, 46.999f)
        val v = ((y + 4) * 3 - .5f).coerceIn(0f, 28.999f)
        val w = ((z + 8) * 3 - .5f).coerceIn(0f, 46.999f)
        val i = u.toInt(); val j = v.toInt(); val k = w.toInt()
        fun row(j: Int, k: Int) = mix(at(i, j, k), at(i + 1, j, k), u - i)
        val inside = mix(mix(row(j, k), row(j + 1, k), v - j), mix(row(j, k + 1), row(j + 1, k + 1), v - j), w - k)
        val outside = hypot(hypot(max(kotlin.math.abs(x) - 8, 0f), max(y - 6, 0f)), max(kotlin.math.abs(z) - 8, 0f))
        return inside + outside
    }
}

fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** One rigid part of the sculpture in its own frame. Vertices are a position, then a normal and the part's number. */
class Part(id: Int, build: Part.() -> Unit) {
    private val key = id.toFloat()
    private val points = ArrayList<Float>()
    private val normals = ArrayList<Float>()
    private val index = ArrayList<Int>()

    init { build() }

    val vertices get() = points.size / 3
    val indices get() = index.size
    fun points() = floats(points)
    fun normals() = floats(normals)
    fun triangles(): ByteBuffer = direct(index.size * 2).also { b -> index.forEach { b.putShort(it.toShort()) }; b.flip() }
    private fun floats(v: List<Float>): ByteBuffer = direct(v.size * 4).also { b -> v.forEach { b.putFloat(it) }; b.flip() }

    /** A grid of points bent into shape by [f], which returns a position and a normal. */
    private fun sweep(nu: Int, nv: Int, f: (Double, Int) -> Pair<DoubleArray, DoubleArray>) {
        val base = vertices
        for (i in 0..nu) for (j in 0..nv) {
            val (p, n) = f(i.toDouble() / nu, j)
            p.forEach { points += it.toFloat() }
            n.forEach { normals += it.toFloat() }; normals += key
        }
        for (i in 0 until nu) for (j in 0 until nv) {
            val a = base + i * (nv + 1) + j
            val c = a + nv + 1
            index += listOf(a, c, a + 1, a + 1, c, c + 1)
        }
    }

    /** A flat band with rounded edges. */
    fun ring(radius: Double) {
        val r = .011
        val hx = .026 - r
        val hy = .061 - r
        val edge = ArrayList<DoubleArray>()
        listOf(hx to hy, -hx to hy, -hx to -hy, hx to -hy).forEachIndexed { q, (cx, cy) ->
            for (i in 0..4) { val a = (q + i / 4.0) * PI / 2; edge += doubleArrayOf(cx + cos(a) * r, cy + sin(a) * r, cos(a), sin(a)) }
        }
        edge += edge[0]
        sweep(168, edge.size - 1) { u, j ->
            val q = edge[j]
            val c = cos(u * TAU)
            val s = sin(u * TAU)
            doubleArrayOf((radius + q[0]) * c, q[1], (radius + q[0]) * s) to doubleArrayOf(q[2] * c, q[3], q[2] * s)
        }
    }

    /** The two pins a ring turns on, along x or z, with a ball at the outer end of each. */
    fun pins(alongZ: Boolean, from: Double, to: Double, ball: Double, size: Double) {
        fun turn(x: Double, y: Double, z: Double) = if (alongZ) doubleArrayOf(z, y, x) else doubleArrayOf(x, y, z)
        for (side in listOf(-1.0, 1.0)) {
            sweep(18, 1) { u, j -> val c = cos(u * TAU); val s = sin(u * TAU); turn(side * (if (j == 0) from else to), c * .021, s * .021) to turn(0.0, c, s) }
            sweep(20, 12) { u, j ->
                val h = j / 12.0 * PI
                val x = cos(h); val y = sin(h) * cos(u * TAU); val z = sin(h) * sin(u * TAU)
                turn(side * ball + x * size, y * size, z * size) to turn(x, y, z)
            }
        }
    }

    /** A ball that just encloses the cut glass, whose exact shape the shader traces. */
    fun ball(radius: Double) = sweep(32, 20) { u, j ->
        val h = j / 20.0 * PI
        val n = doubleArrayOf(sin(h) * cos(u * TAU), cos(h), sin(h) * sin(u * TAU))
        DoubleArray(3) { n[it] * radius } to n
    }

    companion object {
        fun sculpture() = listOf(
            Part(0) { ring(.64); pins(false, .47, .64, .475, .045) },
            Part(1) { ring(.86); pins(true, .64, .86, .90, .034) },
            Part(2) { ring(1.09); pins(false, .86, 1.13, 1.14, .045) },
            Part(3) { ball(.478) },
        )
    }
}

/** Just enough JSON for the scene's headers, so the scene code needs nothing from Android. */
class Json private constructor(private val v: Any?) {
    val int get() = (v as Double).toInt()
    val float get() = (v as Double).toFloat()
    @Suppress("UNCHECKED_CAST") val list get() = v as List<Json>
    operator fun get(key: String) = (v as Map<*, *>)[key] as? Json ?: error("scene data has no \"$key\"")
    operator fun get(i: Int) = list[i]

    companion object {
        fun parse(s: String): Json {
            var i = 0
            fun skip() { while (i < s.length && (s[i].isWhitespace() || s[i] == ',' || s[i] == ':')) i++ }
            fun text(): String { val e = s.indexOf('"', i + 1); return s.substring(i + 1, e).also { i = e + 1 } }
            fun value(): Json {
                skip()
                return when (s[i]) {
                    '{' -> { i++; val m = HashMap<String, Json>(); skip(); while (s[i] != '}') { val k = text(); m[k] = value(); skip() }; i++; Json(m) }
                    '[' -> { i++; val l = ArrayList<Json>(); skip(); while (s[i] != ']') { l += value(); skip() }; i++; Json(l) }
                    '"' -> Json(text())
                    else -> { val b = i; while (i < s.length && s[i] !in ",]} \n") i++; Json(s.substring(b, i).toDouble()) }
                }
            }
            return value()
        }
    }
}
