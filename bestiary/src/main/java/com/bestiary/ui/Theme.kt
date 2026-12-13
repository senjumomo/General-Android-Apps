package com.bestiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bestiary.R

val Fraunces = FontFamily(
    Font(R.font.fraunces_300_normal, FontWeight.Light, FontStyle.Normal),
    Font(R.font.fraunces_300_italic, FontWeight.Light, FontStyle.Italic),
)

val Manrope = FontFamily(
    Font(R.font.manrope_400_normal, FontWeight.Normal),
    Font(R.font.manrope_500_normal, FontWeight.Medium),
    Font(R.font.manrope_600_normal, FontWeight.SemiBold),
    Font(R.font.manrope_700_normal, FontWeight.Bold),
)

val Void = Color(0xFF030308)
val Ink = Color(0xFFEDEAF5)
val Dim = Color(0xFF9A97AE)

object Type {
    val hero = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 58.sp, letterSpacing = (-0.03).em, color = Ink)
    val display = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-0.02).em, color = Ink)
    val title = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 24.sp, lineHeight = 30.sp, color = Ink)
    val italic = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Light, fontStyle = FontStyle.Italic, fontSize = 22.sp, lineHeight = 30.sp, color = Ink)
    val body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 24.sp, color = Ink.copy(alpha = 0.8f))
    val label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink)
    val small = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, color = Dim)
    val value = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp, color = Ink)
    val overline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.18.em, color = Dim)
}

fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), tint: Float = 0.05f): Modifier =
    clip(shape)
        .background(Color.White.copy(alpha = tint))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))), shape)

@Composable
fun BestiaryTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = Void, surface = Void, primary = Ink), content = content)
}
