package com.tidewater

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Deep = Color(0xF0101A1F)
private val Line = Color(0x26E9EEF0)
private val Foam = Color(0xFFE9EEF0)
private val Mist = Color(0xFFA9B8BE)
private val Amber = Color(0xFFE9BD84)
private val Ground = Color(0xFF0C1418)
private val Body = TextStyle(color = Foam, fontSize = 15.sp, fontFeatureSettings = "tnum")
private val OnPicture = Body.copy(fontSize = 13.sp, shadow = Shadow(Color(0xB0000000), blurRadius = 6f))

@Composable
fun Controls(
    look: Look, stage: Stage, stats: Stats, tilt: Boolean,
    onLook: (Look) -> Unit, onTilt: (Boolean) -> Unit,
    onOrbit: (Float, Float) -> Unit, onZoom: (Float) -> Unit, onHome: () -> Unit, onCover: (Float, Float) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(look)
    BackHandler(look.still || open) { if (look.still) onLook(look.copy(still = false)) else open = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        LaunchedEffect(open, wide, stage) { if (open) onCover(if (wide) -.36f else 0f, if (wide) 0f else .42f) else onCover(0f, 0f) }

        Box(
            Modifier.fillMaxSize()
                .semantics { contentDescription = "A rock arch in the sea with a glass sculpture floating in it. Drag to look around, pinch to zoom, double tap to reset." }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onHome() }, onTap = { if (now.still) onLook(now.copy(still = false)) }) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (!now.still && event.changes.none { it.isConsumed }) {
                                if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                                    val before = event.calculateCentroidSize(useCurrent = false)
                                    val after = event.calculateCentroidSize(useCurrent = true)
                                    if (before > 0 && after > 0) onZoom(before / after)
                                }
                                val pan = event.calculatePan()
                                if (pan.x != 0f || pan.y != 0f) onOrbit(pan.x / density, pan.y / density)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        )

        if (stage is Stage.Running && !look.still) {
            val text = buildList {
                add("${stats.fps} fps"); stats.gpuMs?.let { add("%.1f ms".format(it)) }; add("${stats.width} × ${stats.height}"); if (stats.hot) add("easing off, phone is warm")
            }.joinToString("     ")
            if (stats.width > 0) Text(text, Modifier.align(if (wide) Alignment.TopStart else Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 10.dp), style = OnPicture)
        }

        AnimatedVisibility(stage is Stage.Running && !look.still, Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Sheet(look, tilt, open, { open = it }, onLook, onTilt, if (wide) this@BoxWithConstraints.maxHeight - 90.dp else this@BoxWithConstraints.maxHeight * .5f)
        }

        val veil by animateFloatAsState(if (stage is Stage.Running) 0f else 1f, label = "veil")
        if (veil > 0f) Box(Modifier.fillMaxSize().alpha(veil).background(Brush.verticalGradient(listOf(Color(0xFF16242B), Ground))), Alignment.Center) {
            Text(if (stage is Stage.Failed) "This phone could not start the scene. It needs OpenGL ES 3 and a recent graphics driver." else "Setting the scene", Modifier.padding(32.dp).widthIn(max = 300.dp), style = Body, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Sheet(look: Look, tilt: Boolean, open: Boolean, onOpen: (Boolean) -> Unit, onLook: (Look) -> Unit, onTilt: (Boolean) -> Unit, room: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp).widthIn(max = 420.dp).clip(shape).background(Deep).border(1.dp, Line, shape)
            .pointerInput(Unit) { detectTapGestures { } }, // taps on the sheet stay on the sheet
    ) {
        Row(
            Modifier.fillMaxWidth().pointerInput(Unit) { detectVerticalDragGestures { change, dy -> change.consume(); if (dy < -4) onOpen(true) else if (dy > 4) onOpen(false) } }.padding(6.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Button(if (open) "Hide controls" else "Controls") { onOpen(!open) }
            Button("Take a still") { onOpen(false); onLook(look.copy(still = true)) }
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.heightIn(max = room).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x14E9EEF0)).selectableGroup()) {
                    Tier.entries.forEach { t ->
                        val on = t == look.tier
                        Box(
                            Modifier.weight(1f).height(48.dp).padding(3.dp).clip(RoundedCornerShape(11.dp)).background(if (on) Amber else Color.Transparent)
                                .selectable(on, role = Role.RadioButton) { onLook(look.copy(tier = t, scale = t.scale)) },
                            Alignment.Center,
                        ) { Text(t.label, style = Body, color = if (on) Ground else Foam, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
                Dial("Time of day", Sun.clock(look.sun), look.sun, 0f..1f) { onLook(look.copy(sun = it)) }
                Dial("Waves", percent(look.waves), look.waves, 0f..2f) { onLook(look.copy(waves = it)) }
                Dial("Bloom", percent(look.bloom), look.bloom, 0f..2f) { onLook(look.copy(bloom = it)) }
                Dial("Exposure", "%+.1f EV".format(look.exposure), look.exposure, -2f..2f) { onLook(look.copy(exposure = it)) }
                Dial("Focus", if (look.focusLock) "On sculpture" else "%.1f m".format(look.focusMeters), look.focus, 0f..1f) { onLook(look.copy(focus = it, focusLock = false)) }
                Dial("Resolution", percent(look.scale), look.scale, .5f..1f) { onLook(look.copy(scale = (it * 20).roundToInt() / 20f)) }
                Toggle("Keep focus on the sculpture", look.focusLock) { onLook(look.copy(focusLock = it)) }
                Toggle("Lower resolution when frames run late", look.adaptive) { onLook(look.copy(adaptive = it)) }
                Toggle("Look around by tilting the phone", tilt, onTilt)
            }
        }
    }
}

private fun percent(v: Float) = "${(v * 100).roundToInt()}%"

@Composable
private fun Button(label: String, onClick: () -> Unit) =
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), Alignment.Center) { Text(label, style = Body, fontWeight = FontWeight.Medium) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dial(label: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(label, style = Body); Text(value, style = Body, color = Mist) }
    val colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Color(0x33E9EEF0))
    Slider(
        at, onChange, Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = label; stateDescription = value }, valueRange = range, colors = colors,
        thumb = { Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(Amber)) },
        track = { SliderDefaults.Track(it, Modifier.height(4.dp), colors = colors, drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
    )
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = onChange), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f).padding(end = 12.dp), style = Body)
    Switch(on, null, colors = SwitchDefaults.colors(checkedThumbColor = Ground, checkedTrackColor = Amber, uncheckedThumbColor = Mist, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = Mist))
}
