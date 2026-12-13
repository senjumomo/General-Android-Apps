package com.lumen.sky.sky

import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.pow

/** Perceptual colour mixing in Oklab, so gradients never pass through muddy greys. */
object Oklab {
    private fun toLinear(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun toSrgb(v: Double): Float {
        val c = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055
        return c.coerceIn(0.0, 1.0).toFloat()
    }

    private fun toLab(c: Color): DoubleArray {
        val r = toLinear(c.red)
        val g = toLinear(c.green)
        val b = toLinear(c.blue)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    private fun fromLab(lab: DoubleArray, alpha: Float): Color {
        val l = (lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2]).pow(3)
        val m = (lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2]).pow(3)
        val s = (lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2]).pow(3)
        return Color(
            toSrgb(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
            toSrgb(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
            toSrgb(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s),
            alpha,
        )
    }

    fun mix(a: Color, b: Color, t: Float): Color {
        val tt = t.coerceIn(0f, 1f).toDouble()
        val la = toLab(a)
        val lb = toLab(b)
        return fromLab(
            doubleArrayOf(
                la[0] + (lb[0] - la[0]) * tt,
                la[1] + (lb[1] - la[1]) * tt,
                la[2] + (lb[2] - la[2]) * tt,
            ),
            a.alpha + (b.alpha - a.alpha) * tt.toFloat(),
        )
    }
}

/** Everything the painter needs to know about the light right now. */
data class SkyColors(
    val zenith: Color,
    val mid: Color,
    val horizon: Color,
    /** Colour of the halo that surrounds the sun. */
    val glow: Color,
    /** Colour of the sun's disc itself. */
    val sunCore: Color,
    /** 0 by day, 1 in full night. */
    val starAlpha: Float,
    /** Silhouette colours, farthest ridge first. */
    val ridges: List<Color>,
    /** Accent tint for UI chrome. */
    val accent: Color,
    val cloud: Color,
)

object SkyPalette {
    private class Key(
        val alt: Float,
        val zenith: Long,
        val mid: Long,
        val horizon: Long,
        val glow: Long,
        val accent: Long,
    )

    // Hand-tuned stops, keyed by the sun's altitude in degrees.
    private val keys = listOf(
        Key(-90f, 0xFF03040B, 0xFF070A1C, 0xFF0D1330, 0xFF1B2250, 0xFF8EA2FF),
        Key(-18f, 0xFF04060F, 0xFF090D24, 0xFF121A3D, 0xFF1F2858, 0xFF8EA2FF),
        Key(-12f, 0xFF060A22, 0xFF111A46, 0xFF2A2F66, 0xFF3A3577, 0xFF9AA8FF),
        Key(-7f, 0xFF0B1442, 0xFF22327A, 0xFF5A5A9E, 0xFF7C5E9E, 0xFFA9B4FF),
        Key(-4f, 0xFF142060, 0xFF3A4A97, 0xFFB07AA0, 0xFFD58A8C, 0xFFFFB7A8),
        Key(-1.5f, 0xFF1D2D78, 0xFF5E5FA8, 0xFFF0907A, 0xFFFF9A6A, 0xFFFFC4A0),
        Key(1f, 0xFF27458F, 0xFF8378AE, 0xFFFFA86E, 0xFFFFB067, 0xFFFFD29A),
        Key(4f, 0xFF3260A8, 0xFFA59CC0, 0xFFFFC587, 0xFFFFC47E, 0xFFFFDDA8),
        Key(9f, 0xFF3A78C6, 0xFF8FB4E0, 0xFFF4D8BA, 0xFFFFE2B0, 0xFFFFF0D6),
        Key(20f, 0xFF2E74D2, 0xFF6EAAE8, 0xFFCFE4F5, 0xFFFFF6E0, 0xFFFFFFFF),
        Key(45f, 0xFF1C69D6, 0xFF5AA2EE, 0xFFC0DEF8, 0xFFFFFAEE, 0xFFFFFFFF),
        Key(90f, 0xFF1764D4, 0xFF529CEC, 0xFFB8DAF8, 0xFFFFFCF4, 0xFFFFFFFF),
    )

    private val deepNight = Color(0xFF05060E)

    fun forAltitude(altDeg: Double): SkyColors {
        val a = altDeg.toFloat().coerceIn(-90f, 90f)
        val i = keys.indexOfLast { it.alt <= a }.coerceIn(0, keys.size - 2)
        val k0 = keys[i]
        val k1 = keys[i + 1]
        val t = ((a - k0.alt) / (k1.alt - k0.alt)).coerceIn(0f, 1f)
        fun lerp(x: Long, y: Long) = Oklab.mix(Color(x), Color(y), t)

        val zenith = lerp(k0.zenith, k1.zenith)
        val mid = lerp(k0.mid, k1.mid)
        val horizon = lerp(k0.horizon, k1.horizon)
        val glow = lerp(k0.glow, k1.glow)

        // Stars fade in between -4° and -14°.
        val starAlpha = ((-4f - a) / 10f).coerceIn(0f, 1f)

        // Silhouettes borrow the horizon colour and sink into shadow as they approach.
        val dayness = ((a + 6f) / 20f).coerceIn(0f, 1f)
        val shadow = Oklab.mix(deepNight, Color(0xFF1E2C48), dayness)
        val haze = Oklab.mix(horizon, mid, 0.35f)
        val ridges = listOf(0.42f, 0.60f, 0.76f, 0.90f).map { depth ->
            Oklab.mix(haze, shadow, depth)
        }
        val sunCore = Oklab.mix(Color(0xFFFFB46B), Color(0xFFFFFDF6), ((a - 0f) / 14f).coerceIn(0f, 1f))

        // Clouds catch the low sun from beneath, are pearly by day, and smoky by night.
        val cloud = when {
            a > 12f -> Oklab.mix(Color(0xFFFFFFFF), mid, 0.18f)
            a > -8f -> {
                val warm = Oklab.mix(glow, Color(0xFFFFE6F0), 0.25f)
                val day = Oklab.mix(Color(0xFFFFFFFF), mid, 0.18f)
                val dusk = Oklab.mix(horizon, zenith, 0.35f)
                when {
                    a > 4f -> Oklab.mix(warm, day, (a - 4f) / 8f)
                    a > -2f -> warm
                    else -> Oklab.mix(dusk, warm, (a + 8f) / 6f)
                }
            }
            else -> Oklab.mix(zenith, Color(0xFF8C96C8), 0.22f)
        }

        return SkyColors(
            cloud = cloud,
            zenith = zenith,
            mid = mid,
            horizon = horizon,
            glow = glow,
            sunCore = sunCore,
            starAlpha = starAlpha,
            ridges = ridges,
            accent = lerp(k0.accent, k1.accent),
        )
    }
}
