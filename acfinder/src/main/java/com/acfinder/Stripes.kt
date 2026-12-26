package com.acfinder

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * Reading a remote with an ordinary camera.
 *
 * A phone camera exposes its rows one after another, so with a very short exposure and
 * the remote's LED against the lens, one frame shows some 10 to 30 ms of the signal as
 * bright and dark stripes. Between frames there is a gap in which nothing is seen. The
 * same key press repeated many times falls differently into the frames each time, so the
 * presses together show the whole signal.
 */

/** One camera frame as the brightness (0 to 255) of each sensor row, first-read row first. */
class Strip(val timeUs: Long, val light: IntArray)

/** Cuts a stream of frames into key presses, with some dark frames around each. */
class PressCutter {
    private val recent = ArrayDeque<Strip>()
    private var press: MutableList<Strip>? = null
    private var lastLitUs = 0L

    /** Feeds one frame; returns a press once it has been over for a while. */
    fun add(strip: Strip): List<Strip>? {
        val floor = floorOf(recent)
        val lit = recent.size >= WARM_UP && strip.light.indices.count { strip.light[it] - floor[it] > MIN_LIGHT } >= MIN_ROWS
        recent.addLast(strip)
        if (recent.size > MEMORY) recent.removeFirst()
        if (lit) {
            lastLitUs = strip.timeUs
            if (press == null) press = recent.toList().takeLast(LEAD + 1).dropLast(1).toMutableList()
        }
        val open = press ?: return null
        open += strip
        val over = strip.timeUs - lastLitUs > QUIET_US
        // A light that stays on is a lamp, not a press, and one that goes on for seconds a held key.
        if (!over && strip.timeUs - open.first().timeUs < MAX_US) return null
        press = null
        return open.takeIf { over && !isLamp(it) }
    }

    /** Whether the light filled whole frames, which no signal does: it always flickers. */
    private fun isLamp(strips: List<Strip>): Boolean {
        val floor = floorOf(strips)
        val half = IntArray(floor.size) { r -> (strips.maxOf { it.light[r] } - floor[r]) / 2 }
        val reached = half.indices.filter { half[it] > MIN_LIGHT / 2 }
        return strips.count { s -> reached.count { s.light[it] - floor[it] > half[it] } > reached.size * 0.9 } >= 2
    }

    private fun floorOf(strips: Collection<Strip>): IntArray {
        val floor = strips.firstOrNull()?.light?.copyOf() ?: return IntArray(0)
        for (s in strips) for (i in floor.indices) if (s.light[i] < floor[i]) floor[i] = s.light[i]
        return floor
    }

    private companion object {
        const val WARM_UP = 5
        const val MEMORY = 30
        const val LEAD = 2
        const val MIN_ROWS = 4
        const val QUIET_US = 250_000L
        const val MAX_US = 2_500_000L
    }
}

/** What a set of presses adds up to. */
class Stitched(
    val presses: Int,
    /** Presses that began inside a frame and agree with each other. */
    val used: Int,
    /** Share of the signal seen at least once, 0 to 1. */
    val seen: Float,
    /** How well neighbouring frames match: 1 is perfect, 0 is chance. */
    val match: Float,
    val rowUs: Double,
    /** The signal in alternating on/off microseconds, once all of it has been seen. */
    val pattern: IntArray?,
)

/** Combines presses of one key that sends the same signal every time. */
fun stitch(presses: List<List<Strip>>): Stitched {
    val nothing = Stitched(presses.size, 0, 0f, 0f, 0.0, null)
    val views = presses.mapNotNull(View::of)
    if (views.size < 2) return nothing
    val rows = views[0].rows
    val framePeriod = views.flatMap { it.periods }.sorted().let { it.getOrNull(it.size / 2) } ?: return nothing

    // The time from one row to the next is not reliably reported. A wrong value stretches
    // every frame around its own position, the same way in every press, so presses still
    // agree; but a moment seen near the end of one frame in one press and near the start
    // of the next frame in another only matches at the right value. Reading a frame cannot
    // take longer than the time between frames, which bounds it from above; below half of
    // that, neighbouring frames never overlap and nothing can be worked out.
    val longest = framePeriod.toDouble() / rows
    val tries = generateSequence(longest) { it * 0.9985 }.takeWhile { it > longest / 2 }.toList()
    val matches = tries.map { frameMatch(views, it, 4) }
    val peaks = tries.indices.filter { i -> matches[i] > 0 && matches[i] >= (matches.getOrNull(i - 1) ?: 0.0) && matches[i] >= (matches.getOrNull(i + 1) ?: 0.0) }
        .sortedByDescending { matches[it] }.take(8)
    // Regular signals can match at a wrong value too, so judge the best few in full:
    // drop presses that differ (another signal, or a start hidden between two frames)
    // and see how many are left and how well those match.
    var rowUs = 0.0
    var group = emptyList<View>()
    var best = 0.0
    for (peak in peaks) {
        val agreeing = largestAgreeing(views, tries[peak])
        if (agreeing.size < 2) continue
        val (row, score) = (-10..10).map { tries[peak] * (1 + it * 0.0002) }
            .map { it to frameMatch(agreeing, it, 1) }.maxByOrNull { it.second }!!
        if (score * agreeing.size > best) {
            best = score * agreeing.size
            rowUs = row
            group = agreeing
        }
    }
    if (group.isEmpty()) return nothing
    repeat(2) {
        lineUp(group, rowUs)
        rowUs = (-10..10).map { rowUs * (1 + it * 0.0002) }.maxByOrNull { frameMatch(group, it, 1) }!!
    }

    val sum = FloatArray(BINS)
    val weight = FloatArray(BINS)
    group.forEach { it.addTo(sum, weight, rowUs) }
    val level = FloatArray(BINS) { if (weight[it] == 0f) Float.NaN else sum[it] / weight[it] }
    val lastOn = level.indexOfLast { it > 0.6f }
    val match = frameMatch(group, rowUs, 1).toFloat()
    if (lastOn < 0) return nothing
    // Look a little past the end too, in case more of the signal hides there.
    val end = min(BINS, lastOn + TAIL_BINS)
    val unseen = (0 until end).count { level[it].isNaN() }
    val seen = 1f - unseen.toFloat() / end
    val pattern = if (unseen <= end / 500 && group.size >= 3 && match > CLEAR_MATCH) toPattern(level, lastOn) else null
    return Stitched(presses.size, group.size, if (pattern == null) min(seen, 0.99f) else 1f, match, rowUs, pattern)
}

/** One press with its rows scaled to 0..1 and its start located, if a frame shows it. */
private class View private constructor(private val strips: List<Strip>, private val level: List<FloatArray>, private val range: IntArray, private val startStrip: Int, private val startRow: Double) {
    val rows = strips[0].light.size
    val periods = strips.zipWithNext { a, b -> b.timeUs - a.timeUs }

    /** Correction to the start, which on its own rests on a single noisy edge. */
    var shiftUs = 0.0

    /** Calls [use] with every bin of the signal this press shows, how lit it was, and in which frame and row. */
    inline fun each(rowUs: Double, step: Int, use: (Int, Float, Int, Int) -> Unit) {
        val start = strips[startStrip].timeUs + startRow * rowUs + shiftUs
        for (s in strips.indices) {
            val lit = level[s]
            val offset = strips[s].timeUs - start
            var bin = max(0, (offset / BIN_US).toInt() + 1)
            if (bin % step != 0) bin += step - bin % step
            while (bin < BINS) {
                val row = (bin * BIN_US - offset) / rowUs
                val i = row.toInt()
                if (i >= rows - 1) break
                val a = lit[i]
                val b = lit[i + 1]
                if (!a.isNaN() && !b.isNaN()) use(bin, a + (b - a) * (row - i).toFloat(), s - startStrip, i)
                bin += step
            }
        }
    }

    /** Brightly lit rows count for more: noise matters less there. */
    fun addTo(sum: FloatArray, weight: FloatArray, rowUs: Double) = addTo({ sum }, { weight }, rowUs, 1)

    inline fun addTo(sum: (Int) -> FloatArray, weight: (Int) -> FloatArray, rowUs: Double, step: Int) =
        each(rowUs, step) { bin, v, frame, row -> sum(frame)[bin] += v * range[row]; weight(frame)[bin] += range[row].toFloat() }

    companion object {
        fun of(strips: List<Strip>): View? {
            if (strips.size < 2) return null
            val rows = strips[0].light.size
            if (strips.any { it.light.size != rows }) return null
            val floor = IntArray(rows) { r -> strips.minOf { it.light[r] } }
            val peak = IntArray(rows) { r -> strips.maxOf { it.light[r] } }
            // The LED lights the frame unevenly. A row may have been dark in every frame,
            // so take the brightest of its neighbours as what "lit" looks like there.
            val reach = rows / 14
            val top = IntArray(rows) { r -> (max(0, r - reach)..min(rows - 1, r + reach)).maxOf { peak[it] } }
            val range = IntArray(rows) { top[it] - floor[it] }
            val level = strips.map { s ->
                FloatArray(rows) { r ->
                    if (range[r] < MIN_LIGHT) Float.NaN else ((s.light[r] - floor[r]).toFloat() / range[r]).coerceIn(0f, 1f)
                }
            }
            val s = level.indexOfFirst { l -> l.count { it > 0.5f } >= 3 }
            if (s < 0) return null
            val l = level[s]
            val r = l.indices.firstOrNull { it > 0 && l[it] > 0.5f && l[it - 1] <= 0.5f } ?: return null
            // The start counts only if this frame was watching, and dark, well before it.
            // Otherwise the first pulse, up to 9 ms, may have hidden between two frames,
            // and this is the second, up to 4.5 ms later.
            val before = (LEAD_US * rows / (strips[1].timeUs - strips[0].timeUs)).toInt()
            if (r < before || (r - before until r - 3).any { l[it].isNaN() || l[it] > 0.35f }) return null
            return View(strips, level, range, s, r - 1 + ((0.5f - l[r - 1]) / (l[r] - l[r - 1])).toDouble())
        }
    }
}

/** How well neighbouring frames match where they show the same moment, in different presses. */
private fun frameMatch(views: List<View>, rowUs: Double, step: Int): Double {
    // Only neighbours can overlap, so telling even frames from odd ones is enough.
    val sum = Array(2) { FloatArray(BINS) }
    val weight = Array(2) { FloatArray(BINS) }
    views.forEach { it.addTo({ frame -> sum[frame and 1] }, { frame -> weight[frame and 1] }, rowUs, step) }
    var apart = 0.0
    var all = 0.0
    var allSquare = 0.0
    var total = 0.0
    var totalSquare = 0.0
    for (i in 0 until BINS step step) {
        val wa = weight[0][i]
        val wb = weight[1][i]
        if (wa == 0f || wb == 0f) continue
        val a = (sum[0][i] / wa).toDouble()
        val b = (sum[1][i] / wb).toDouble()
        val w = (wa * wb / (wa + wb)).toDouble()
        apart += w * (a - b) * (a - b)
        all += w
        allSquare += w * w
        total += w * (a + b)
        totalSquare += w * (a * a + b * b)
    }
    if (all == 0.0) return -1.0
    val n = all * all / allSquare
    val spread = totalSquare - total * total / (2 * all)
    if (n < 200 / step || spread < all / n) return -1.0
    // A small overlap can match by luck, so it has to match better.
    return 1 - apart / spread - 2 / sqrt(n)
}

/** Moves each press by up to 0.2 ms to where it matches the others best. */
private fun lineUp(views: List<View>, rowUs: Double) {
    val sum = FloatArray(BINS)
    val weight = FloatArray(BINS)
    views.forEach { it.addTo(sum, weight, rowUs) }
    for (view in views) {
        val ownSum = FloatArray(BINS)
        val ownWeight = FloatArray(BINS)
        view.addTo(ownSum, ownWeight, rowUs)
        val before = view.shiftUs
        view.shiftUs = (-10..10).map { before + it * BIN_US }.minByOrNull { shift ->
            view.shiftUs = shift
            var off = 0.0
            var n = 0
            view.each(rowUs, 1) { bin, v, _, _ ->
                val others = weight[bin] - ownWeight[bin]
                if (others > 1f) {
                    val d = v - (sum[bin] - ownSum[bin]) / others
                    off += d * d
                    n++
                }
            }
            if (n == 0) Double.MAX_VALUE else off / n
        }!!
    }
    // Keep the common start where it was.
    val mean = views.sumOf { it.shiftUs } / views.size
    views.forEach { it.shiftUs -= mean }
}

private fun largestAgreeing(views: List<View>, rowUs: Double): List<View> {
    val lit = views.map { v -> FloatArray(BINS) { Float.NaN }.also { a -> v.each(rowUs, 2) { bin, x, _, _ -> a[bin] = x } } }
    fun agree(a: FloatArray, b: FloatArray): Boolean {
        var both = 0
        var off = 0
        for (i in 0 until BINS step 2) {
            if (a[i].isNaN() || b[i].isNaN()) continue
            if (a[i] < 0.2f && b[i] < 0.2f) continue // shared darkness proves little
            both++
            if (abs(a[i] - b[i]) > 0.6f) off++
        }
        return both == 0 || off < both * 0.15
    }
    return views.indices.map { i -> views.indices.filter { i == it || agree(lit[i], lit[it]) }.map(views::get) }.maxByOrNull { it.size }.orEmpty()
}

private fun toPattern(raw: FloatArray, lastOn: Int): IntArray {
    // Averaging over 0.1 ms, about one exposure, keeps noise from moving the edges.
    val level = FloatArray(BINS) { i ->
        var sum = 0f
        var n = 0
        for (j in max(0, i - 2)..min(BINS - 1, i + 2)) if (!raw[j].isNaN()) { sum += raw[j]; n++ }
        if (n == 0) Float.NaN else sum / n
    }
    val edges = mutableListOf(0)
    var on = true
    for (bin in 1..min(lastOn + 50, BINS - 1)) {
        val v = level[bin]
        if (v.isNaN()) continue
        if (on && v < 0.4f || !on && v > 0.6f) {
            edges += bin
            on = !on
        }
    }
    if (on) edges += lastOn
    return IntArray(edges.size - 1) { ((edges[it + 1] - edges[it]) * BIN_US).toInt() }
}

internal const val MIN_LIGHT = 24

// A third more than 4.5 ms, as reading the rows takes only part of the time between frames.
private const val LEAD_US = 7_000L

// In simulations the right row time matches above 0.9 and wrong ones below 0.76.
private const val CLEAR_MATCH = 0.82
private const val BIN_US = 20.0
private const val BINS = 35_000 // 0.7 s, longer than any AC signal seen so far
private const val TAIL_BINS = 2_000
