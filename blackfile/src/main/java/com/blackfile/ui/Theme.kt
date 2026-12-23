package com.blackfile.ui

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

val Condensed = FontFamily(Font(R.font.barlow_condensed_500, FontWeight.Medium), Font(R.font.barlow_condensed_600, FontWeight.SemiBold))
val Barlow = FontFamily(Font(R.font.barlow_400, FontWeight.Normal), Font(R.font.barlow_500, FontWeight.Medium), Font(R.font.barlow_600, FontWeight.SemiBold))
val Serif = FontFamily(
    Font(R.font.plex_serif_400, FontWeight.Normal),
    Font(R.font.plex_serif_400_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.plex_serif_600, FontWeight.SemiBold),
    Font(R.font.plex_serif_600_italic, FontWeight.SemiBold, FontStyle.Italic),
)
val Mono = FontFamily(Font(R.font.plex_mono_400))

/** The interface is ink and paper; the only colour comes from an object's class. */
@Immutable
data class Palette(val dark: Boolean, val ground: Color, val raised: Color, val line: Color, val ink: Color, val dim: Color) {
    fun of(c: ObjectClass): Color = if (dark) when (c) {
        ObjectClass.Safe -> Color(0xFF74C08F)
        ObjectClass.Euclid -> Color(0xFFE8B84A)
        ObjectClass.Keter -> Color(0xFFE5604C)
        ObjectClass.Thaumiel -> Color(0xFF8FBDEB)
        ObjectClass.Apollyon -> Color(0xFFD9558A)
        ObjectClass.Archon -> Color(0xFFA592E6)
        ObjectClass.Esoteric -> Color(0xFF4DB9B4)
        ObjectClass.Pending -> Color(0xFFC79B78)
        ObjectClass.Neutralized -> Color(0xFF94A09A)
        else -> Color(0xFFA9ABA3)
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
}

private val DarkPalette = Palette(true, Color(0xFF0F1211), Color(0xFF1A1E1C), Color(0xFF2C322F), Color(0xFFE9E5DA), Color(0xFF979D96))
private val PaperPalette = Palette(false, Color(0xFFF3F1EA), Color(0xFFE7E4DA), Color(0xFFCFCBBE), Color(0xFF1B1E1C), Color(0xFF62665F))

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val palette: Palette @Composable get() = LocalPalette.current

/** Text over photographs is always light, whichever theme is on. */
val OnPhoto = Color(0xFFF4F1E8)

object Type {
    val number = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.SemiBold, fontSize = 76.sp, lineHeight = 70.sp, letterSpacing = (-0.01).em)
    val screen = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 42.sp)
    val section = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 28.sp)
    val cardNumber = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 30.sp)
    val title = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp)
    val label = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
    val small = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 18.sp)
    val hook = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 19.sp, lineHeight = 27.sp)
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
