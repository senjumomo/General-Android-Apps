package com.blackfile.ui

import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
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
import com.blackfile.data.Kind

private fun icon(name: String, stroke: String, fill: String? = null, width: Float = 1.8f) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        fill?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
        addPath(addPathNodes(stroke), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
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
    val Next = icon("next", "M4,12 H19.5 M13,5.5 L19.5,12 L13,18.5", width = 2.2f)
    val Close = icon("close", "M6,6 L18,18 M18,6 L6,18")
    val Filter = icon("filter", "M4,7 H20 M7,12 H17 M10,17 H14")
    val Share = icon("share", "M12,15 V4 M8,7.5 L12,3.8 L16,7.5 M5,12.5 V18.5 A1.5,1.5 0 0 0 6.5,20 H17.5 A1.5,1.5 0 0 0 19,18.5 V12.5")
    val Web = icon("web", "M14,4.5 H19.5 V10 M19.5,4.5 L11,13 M17,14 V18 A1.5,1.5 0 0 1 15.5,19.5 H6 A1.5,1.5 0 0 1 4.5,18 V8.5 A1.5,1.5 0 0 1 6,7 H10")
    val Down = icon("down", "M6,9.5 L12,15.5 L18,9.5")
    val Download = icon("download", "M12,4 V15 M7.5,11 L12,15.4 L16.5,11 M5,19.5 H19")
    val Check = icon("check", "M5,12.5 L10,17.5 L19.5,7")
    val Lock = icon("lock", "M6,11 H18 A1,1 0 0 1 19,12 V19 A1,1 0 0 1 18,20 H6 A1,1 0 0 1 5,19 V12 A1,1 0 0 1 6,11 Z M8,11 V8 A4,4 0 0 1 16,8 V11 M12,14.5 V16.5")
    val Alert = icon("alert", "M12,4.5 L20.5,19.5 H3.5 Z M12,10 V14 M12,16.8 V16.9")
    val Links = icon("links", "M8.2,10.8 L15.6,6.8 M8.2,13.2 L15.6,17.2 M5.8,9.4 A2.6,2.6 0 1 0 5.8,14.6 A2.6,2.6 0 1 0 5.8,9.4 M18,3.2 A2.5,2.5 0 1 0 18,8.2 A2.5,2.5 0 1 0 18,3.2 M18,15.8 A2.5,2.5 0 1 0 18,20.8 A2.5,2.5 0 1 0 18,15.8")
    val Page = icon("page", "M6,3.5 H14 L18.5,8 V20.5 H6 Z M9,11 H15.5 M9,14 H15.5 M9,17 H13")
    val Text = icon("text", "M3.5,18 L8.5,6 L13.5,18 M5.3,14 H11.7 M15,18 L18,10.5 L21,18 M16.2,15.4 H19.8")
}

/** One plain symbol per kind of thing, drawn large where a file has no picture. Not likenesses of anything in the files. */
fun symbol(kind: Kind): Path = symbols.getValue(kind)

/** Symbols are drawn on a square this many units across. */
const val SYMBOL = 24f
val symbolStroke = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private val symbols: Map<Kind, Path> by lazy {
    fun s(kind: Kind, path: String) = kind to PathParser().parsePathString(path).toPath()
    mapOf(
        s(Kind.Humanoid, "M12,3 A3.6,4.1 0 1 0 12,11.2 A3.6,4.1 0 1 0 12,3 M4.5,21 V19 C4.5,15.6 7.6,14 12,14 C16.4,14 19.5,15.6 19.5,19 V21"),
        s(Kind.Creature, "M12,12.2 C9.2,12.2 6.4,15.6 6.4,18 C6.4,19.7 7.7,20.6 9.2,20.6 C10.4,20.6 11,20 12,20 C13,20 13.6,20.6 14.8,20.6 C16.3,20.6 17.6,19.7 17.6,18 C17.6,15.6 14.8,12.2 12,12.2 Z M4.6,9.6 A1.7,2.2 0 1 0 4.6,14 A1.7,2.2 0 1 0 4.6,9.6 M9,3.8 A1.8,2.6 0 1 0 9,9 A1.8,2.6 0 1 0 9,3.8 M15,3.8 A1.8,2.6 0 1 0 15,9 A1.8,2.6 0 1 0 15,3.8 M19.4,9.6 A1.7,2.2 0 1 0 19.4,14 A1.7,2.2 0 1 0 19.4,9.6"),
        s(Kind.Plant, "M12,21 V11 M12,14 C12,9.5 8.8,7 4,7 C4,11.6 7.2,14 12,14 M12,11 C12,6.4 15,3.5 20,3.5 C20,8.4 17,11 12,11"),
        s(Kind.Place, "M5.5,21 V10 A6.5,6.5 0 0 1 18.5,10 V21 M2.5,21 H21.5 M8.8,21 V10.4 A3.2,3.2 0 0 1 15.2,10.4 V21 M13,15.4 V15.5"),
        s(Kind.Machine, "M12,8.6 A3.4,3.4 0 1 0 12,15.4 A3.4,3.4 0 1 0 12,8.6 M10.31,5.10 L10.38,2.54 L13.62,2.54 L13.69,5.10 L15.68,5.93 L17.54,4.16 L19.84,6.46 L18.07,8.32 L18.90,10.31 L21.46,10.38 L21.46,13.62 L18.90,13.69 L18.07,15.68 L19.84,17.54 L17.54,19.84 L15.68,18.07 L13.69,18.90 L13.62,21.46 L10.38,21.46 L10.31,18.90 L8.32,18.07 L6.46,19.84 L4.16,17.54 L5.93,15.68 L5.10,13.69 L2.54,13.62 L2.54,10.38 L5.10,10.31 L5.93,8.32 L4.16,6.46 L6.46,4.16 L8.32,5.93 Z"),
        s(Kind.Object, "M12,3 L20,7.4 V16.6 L12,21 L4,16.6 V7.4 Z M4,7.4 L12,11.8 L20,7.4 M12,11.8 V21"),
        s(Kind.Document, "M5.5,3 H14.5 L18.5,7 V21 H5.5 Z M14.5,3 V7 H18.5 M8.5,11 H15.5 M8.5,14 H15.5 M8.5,17 H12.5"),
        s(Kind.Recording, "M4,5 H20 A1,1 0 0 1 21,6 V17 A1,1 0 0 1 20,18 H4 A1,1 0 0 1 3,17 V6 A1,1 0 0 1 4,5 Z M10,8.6 L15,11.5 L10,14.4 Z M8,21 H16"),
        s(Kind.Substance, "M12,3 C15.4,7.4 18,10.8 18,14.4 A6,6 0 0 1 6,14.4 C6,10.8 8.6,7.4 12,3 Z M9,14.6 A3,3 0 0 0 11.6,17.4"),
        s(Kind.Phenomenon, "M12,12 C12,10.9 13.6,10.9 13.9,12.2 C14.3,14.2 12.1,15.4 10.4,14.7 C8,13.7 7.8,10.6 9.5,9 C11.9,6.7 15.8,7.6 17.1,10.6 C18.7,14.4 16,18.4 12.1,18.9 C7,19.6 3.4,15 4,10.3 C4.6,5.9 8.4,3 12.7,3.1"),
        s(Kind.Idea, "M2.5,12 C5,7.6 8.3,5.4 12,5.4 C15.7,5.4 19,7.6 21.5,12 C19,16.4 15.7,18.6 12,18.6 C8.3,18.6 5,16.4 2.5,12 Z M12,8.8 A3.2,3.2 0 1 0 12,15.2 A3.2,3.2 0 1 0 12,8.8"),
        s(Kind.Unknown, "M8,8.6 A4,4 0 1 1 13.6,12.2 C12.4,12.8 12,13.6 12,15.2 M12,19 V19.1"),
    )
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
