package com.lumen.sky.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lumen.sky.R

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

private val softShadow = Shadow(Color(0x40000000), Offset(0f, 2f), 18f)

object Type {
    val clock = TextStyle(
        fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 96.sp,
        letterSpacing = (-0.03).em, color = Color.White, shadow = softShadow,
    )
    val phase = TextStyle(
        fontFamily = Fraunces, fontWeight = FontWeight.Light, fontStyle = FontStyle.Italic,
        fontSize = 30.sp, color = Color.White, shadow = softShadow,
    )
    val display = TextStyle(
        fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 40.sp,
        letterSpacing = (-0.02).em, color = Color.White,
    )
    val title = TextStyle(
        fontFamily = Fraunces, fontWeight = FontWeight.Light, fontSize = 22.sp, color = Color.White,
    )
    val body = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp,
        color = Color.White.copy(alpha = 0.82f), shadow = softShadow,
    )
    val value = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White,
    )
    val overline = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 10.5.sp,
        letterSpacing = 0.16.em, color = Color.White.copy(alpha = 0.6f),
    )
    val label = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
        letterSpacing = 0.02.em, color = Color.White,
    )
}

@Composable
fun LumenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFFD29A),
            background = Color(0xFF070A1C),
            surface = Color(0xFF0D1230),
        ),
        content = content,
    )
}
