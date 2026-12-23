package com.blackfile.ui

import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.blackfile.R
import com.blackfile.data.Look
import com.blackfile.data.ObjectClass

/** For numbers and headings only: tall, heavy and close-set, like the stencilling on a crate. */
val Display = FontFamily(Font(R.font.big_shoulders_800, FontWeight.ExtraBold))
val Barlow = FontFamily(Font(R.font.barlow_400, FontWeight.Normal), Font(R.font.barlow_500, FontWeight.Medium), Font(R.font.barlow_600, FontWeight.SemiBold))
val Serif = FontFamily(
    Font(R.font.plex_serif_400, FontWeight.Normal),
    Font(R.font.plex_serif_400_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.plex_serif_600, FontWeight.SemiBold),
    Font(R.font.plex_serif_600_italic, FontWeight.SemiBold, FontStyle.Italic),
)
val Mono = FontFamily(Font(R.font.plex_mono_400))

/** The interface is ink on black or white. All colour comes from an object's class, and inside a file it takes over: see [within]. */
@Immutable
data class Palette(val dark: Boolean, val ground: Color, val raised: Color, val line: Color, val ink: Color, val dim: Color) {
    fun of(c: ObjectClass): Color = if (dark) when (c) {
        ObjectClass.Safe -> Color(0xFF4FCF82)
        ObjectClass.Euclid -> Color(0xFFFFB92E)
        ObjectClass.Keter -> Color(0xFFFF5340)
        ObjectClass.Thaumiel -> Color(0xFF6CB0FF)
        ObjectClass.Apollyon -> Color(0xFFF4478F)
        ObjectClass.Archon -> Color(0xFF9C80FF)
        ObjectClass.Esoteric -> Color(0xFF27C9C0)
        ObjectClass.Pending -> Color(0xFFDE9660)
        ObjectClass.Neutralized -> Color(0xFF9BA8A2)
        else -> Color(0xFFB3B6AE)
    } else when (c) {
        ObjectClass.Safe -> Color(0xFF2B7A4B)
        ObjectClass.Euclid -> Color(0xFF8F6400)
        ObjectClass.Keter -> Color(0xFFB93523)
        ObjectClass.Thaumiel -> Color(0xFF2B69A3)
        ObjectClass.Apollyon -> Color(0xFFA62A60)
        ObjectClass.Archon -> Color(0xFF6A53B8)
        ObjectClass.Esoteric -> Color(0xFF14746F)
        ObjectClass.Pending -> Color(0xFF885A36)
        ObjectClass.Neutralized -> Color(0xFF59645E)
        else -> Color(0xFF62645D)
    }

    /** The same palette steeped in a class colour, for everything inside one file. */
    fun within(c: ObjectClass): Palette = of(c).let { k ->
        if (dark) copy(ground = lerp(Color(0xFF090A0A), k, 0.09f), raised = lerp(Color(0xFF101212), k, 0.19f), line = lerp(Color(0xFF1B1E1D), k, 0.27f), dim = lerp(Color(0xFFA3A8A5), k, 0.22f))
        else copy(ground = lerp(Color.White, k, 0.09f), raised = lerp(Color.White, k, 0.19f), line = lerp(Color.White, k, 0.32f), dim = lerp(Color(0xFF50544F), k, 0.25f))
    }
}

val DarkPalette = Palette(true, Color(0xFF0B0C0C), Color(0xFF191B1B), Color(0xFF2B2E2E), Color(0xFFF3F4F2), Color(0xFF9A9F9D))
private val PaperPalette = Palette(false, Color(0xFFF6F7F6), Color(0xFFE7E9E8), Color(0xFFCDD1CF), Color(0xFF131515), Color(0xFF5C615F))

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val palette: Palette @Composable get() = LocalPalette.current

/** Text over photographs is always light, whichever theme is on. */
val OnPhoto = Color(0xFFF7F8F6)

/** Text on a block of solid class colour. */
val OnClass: Color @Composable get() = if (palette.dark) Color(0xFF0B0C0C) else Color.White

object Type {
    val screen = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 46.sp, lineHeight = 46.sp)
    val section = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 29.sp, lineHeight = 31.sp)
    val rowNumber = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 27.sp, lineHeight = 27.sp)
    val title = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp)
    val label = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
    val small = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 18.sp)
    val hook = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 27.sp)
    val body = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 16.5.sp, lineHeight = 27.sp)
}

@Composable
fun BlackfileTheme(look: Look, content: @Composable () -> Unit) {
    val p = if (look == Look.Dark) DarkPalette else PaperPalette
    val scheme = if (p.dark) {
        darkColorScheme(primary = p.ink, onPrimary = p.ground, background = p.ground, surface = p.ground, onSurface = p.ink, onBackground = p.ink, surfaceContainerLow = p.raised, surfaceVariant = p.line, outline = p.dim, secondaryContainer = p.line)
    } else {
        lightColorScheme(primary = p.ink, onPrimary = p.ground, background = p.ground, surface = p.ground, onSurface = p.ink, onBackground = p.ink, surfaceContainerLow = p.raised, surfaceVariant = p.line, outline = p.dim, secondaryContainer = p.line)
    }
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = scheme, content = content) }
}
