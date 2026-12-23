package com.blackfile.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun icon(name: String, stroke: String, fill: String? = null) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        fill?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
        addPath(addPathNodes(stroke), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

object Icons {
    val Files = icon("files", "M4,7 V18 A1.5,1.5 0 0 0 5.5,19.5 H18.5 A1.5,1.5 0 0 0 20,18 V9 A1.5,1.5 0 0 0 18.5,7.5 H12 L10,5 H5.5 A1.5,1.5 0 0 0 4,6.5 Z")
    val Search = icon("search", "M10.5,4.5 A6,6 0 1 0 10.5,16.5 A6,6 0 1 0 10.5,4.5 M15,15 L20,20")
    val Random = icon("random", "M3.5,7 H6 C11,7 12,17 17,17 H20 M3.5,17 H6 C8,17 9.4,15.4 10.5,13.5 M13,9.5 C14.1,8 15.3,7 17,7 H20 M17.5,4.5 L20,7 L17.5,9.5 M17.5,14.5 L20,17 L17.5,19.5")
    private const val MARK = "M7,4.5 H17 A1,1 0 0 1 18,5.5 V20 L12,15.8 L6,20 V5.5 A1,1 0 0 1 7,4.5 Z"
    val Save = icon("save", MARK)
    val Saved = icon("saved", MARK, fill = MARK)
    val Settings = icon("settings", "M4,8 H11 M17,8 H20 M4,16 H7 M13,16 H20 M14,5.4 A2.6,2.6 0 1 0 14,10.6 A2.6,2.6 0 1 0 14,5.4 M10,13.4 A2.6,2.6 0 1 0 10,18.6 A2.6,2.6 0 1 0 10,13.4")
    val Back = icon("back", "M20,12 H4.5 M11,5.5 L4.5,12 L11,18.5")
    val Close = icon("close", "M6,6 L18,18 M18,6 L6,18")
    val Filter = icon("filter", "M4,7 H20 M7,12 H17 M10,17 H14")
    val Share = icon("share", "M12,15 V4 M8,7.5 L12,3.8 L16,7.5 M5,12.5 V18.5 A1.5,1.5 0 0 0 6.5,20 H17.5 A1.5,1.5 0 0 0 19,18.5 V12.5")
    val Web = icon("web", "M14,4.5 H19.5 V10 M19.5,4.5 L11,13 M17,14 V18 A1.5,1.5 0 0 1 15.5,19.5 H6 A1.5,1.5 0 0 1 4.5,18 V8.5 A1.5,1.5 0 0 1 6,7 H10")
    val Down = icon("down", "M6,9.5 L12,15.5 L18,9.5")
    val Download = icon("download", "M12,4 V15 M7.5,11 L12,15.4 L16.5,11 M5,19.5 H19")
    val Check = icon("check", "M5,12.5 L10,17.5 L19.5,7")
    val Text = icon("text", "M3.5,18 L8.5,6 L13.5,18 M5.3,14 H11.7 M15,18 L18,10.5 L21,18 M16.2,15.4 H19.8")
}

@Composable
fun Glyph(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, label: String? = null) =
    Image(icon, label, modifier.size(size), colorFilter = ColorFilter.tint(tint))

@Composable
fun GlyphButton(icon: ImageVector, label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(
        modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Glyph(icon, tint, label = label) }
