package com.daytekremote

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

/** [lit] and [onLit] colour the keys that are in use. They follow the mode while the AC is on. */
private class Palette(val dark: Boolean, val body: Color, val keyTop: Color, val key: Color, val lit: Color, val ink: Color, val dim: Color, val onLit: Color) {
    fun with(lit: Color, onLit: Color, tint: Color, much: Float) = Palette(dark, lerp(body, tint, much), keyTop, lerp(key, tint, much * 0.6f), lit, ink, dim, onLit)
}

// The remote's own white, and a dark twin for the bedroom.
private val Day = Palette(false, Color(0xFFE9EEED), Color.White, Color(0xFFF4F7F6), Color(0xFF2F4047), Color(0xFF1D272B), Color(0xFF4C5A61), Color.White)
private val Dark = Palette(true, Color(0xFF0D1214), Color(0xFF283237), Color(0xFF1E272B), Color(0xFFC9D6DA), Color(0xFFE6ECEE), Color(0xFF9BA9AF), Color(0xFF111618))
private val LocalPalette = compositionLocalOf { Day }

private val Amber = Color(0xFFF2B01E)
private val AmberTop = Color(0xFFFFCB4D)
private val OnAmber = Color(0xFF3B2A00)

/** The colour of a mode's own icon, on a key that is not lit. */
private fun hue(m: Mode, dark: Boolean) = when (m) {
    Mode.Cool -> if (dark) Color(0xFF7DB8FF) else Color(0xFF1F63CF)
    Mode.Heat -> if (dark) Color(0xFFFF9A70) else Color(0xFFC9421A)
    Mode.Dry -> if (dark) Color(0xFF74D3AE) else Color(0xFF1A7C5E)
    Mode.Fan -> if (dark) Color(0xFFA9C6D4) else Color(0xFF4A7082)
    Mode.Auto -> if (dark) Color(0xFFE0A0E4) else Color(0xFF8A3F8F)
}

private val Manrope = FontFamily(
    Font(R.font.manrope_400_normal, FontWeight.Normal),
    Font(R.font.manrope_600_normal, FontWeight.SemiBold),
    Font(R.font.manrope_700_normal, FontWeight.Bold),
)
private val KeyText = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp)
private val SkyText = KeyText.copy(lineHeight = 20.sp, color = Color.White)

@Composable
fun RemoteScreen(
    remotes: List<Remote>,
    start: Int = 0,
    dark: Boolean = isSystemInDarkTheme(),
    onPick: (Remote) -> Unit = {},
    onReport: (Remote) -> Unit = {},
) {
    var picked by rememberSaveable { mutableIntStateOf(start) }
    val remote = remotes[picked]
    val s = remote.state
    val base = if (dark) Dark else Day
    val (top, bottom) = sky(s, dark)
    // While the AC is on, the whole remote takes on the colour of the air.
    val skyTop by animateColorAsState(top, tween(500), label = "sky top")
    val skyBottom by animateColorAsState(bottom, tween(500), label = "sky bottom")
    val lit by animateColorAsState(if (s.on) sky(s, false).second else base.lit, tween(500), label = "lit")
    val onLit by animateColorAsState(if (s.on) Color.White else base.onLit, tween(500), label = "on lit")
    val much by animateFloatAsState(if (s.on) 0.10f else 0f, tween(500), label = "tint")
    CompositionLocalProvider(LocalPalette provides base.with(lit, onLit, lit, much)) {
        val p = LocalPalette.current
        LaunchedEffect(remotes) { while (true) { remotes.forEach(Remote::tick); delay(15_000) } }
        var timerOpen by rememberSaveable { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxSize().background(p.body).navigationBarsPadding()) {
            val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val ring = (maxHeight - bar - 540.dp).coerceIn(
                // Room for the words on the keys, also in a large text size.
                (236 * LocalDensity.current.fontScale.coerceIn(1f, 1.35f)).dp.coerceAtMost(maxWidth - 36.dp), minOf(318.dp, maxWidth - 36.dp),
            )
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                Arrangement.SpaceBetween, Alignment.CenterHorizontally,
            ) {
                Display(remote, remotes, skyTop, skyBottom, dark) { picked = it; onPick(remotes[it]) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(12.dp))
                    Modes(remote)
                    Spacer(Modifier.height(8.dp))
                    Ring(remote, ring)
                    // The dial is open at the bottom, so this looks wider than it is.
                    Spacer(Modifier.height(2.dp))
                    Fans(remote)
                    Spacer(Modifier.height(8.dp))
                    Extras(remote) { timerOpen = true }
                }
                Text(
                    "Share what was sent", style = KeyText, color = p.dim,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { onReport(remote) }.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
        if (timerOpen) TimerDialog(remote) { timerOpen = false }
    }
}

/** What the AC is doing, in front of the air it is making. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Display(remote: Remote, remotes: List<Remote>, top: Color, bottom: Color, dark: Boolean, onPick: (Int) -> Unit) {
    val s = remote.state
    val air = rememberAir(remote)
    val (offTop, offBottom) = sky(AcState(), dark)
    val status = when {
        !remote.hasBlaster -> "This phone has no infrared light"
        remote.error != null -> remote.error!!
        !s.on -> "Off"
        else -> s.mode.label
    }
    val round = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    Box(Modifier.fillMaxWidth().shadow(10.dp, round, ambientColor = bottom, spotColor = bottom).clip(round)) {
        Sky(s, air, top, bottom, offTop, offBottom, Modifier.matchParentSize())
        Column(Modifier.statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.22f))) {
                remotes.forEachIndexed { i, r ->
                    val chosen = r === remote
                    val back by animateFloatAsState(if (chosen) 1f else 0f, tween(260), label = "picked")
                    Box(
                        Modifier.weight(1f).height(48.dp).padding(4.dp).clip(CircleShape).background(Color.White.copy(alpha = back))
                            .selectable(chosen, role = Role.RadioButton, onClick = tap { onPick(i) }),
                        contentAlignment = Alignment.Center,
                    ) { Text(r.ac.label, style = KeyText, color = lerp(Color.White, top, back)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().heightIn(min = 152.dp).padding(horizontal = 4.dp), Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(status, style = SkyText.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp), modifier = Modifier.weight(1f))
                    val waves = animateFloatAsState(if (remote.sending) 1f else 0f, tween(if (remote.sending) 160 else 500), label = "sending")
                    SendingIcon({ waves.value }, Color.White, Modifier.size(22.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                    val ink = Color.White.copy(alpha = if (s.on) 1f else 0.72f)
                    Row(Modifier.clearAndSetSemantics { contentDescription = if (s.mode.hasTemp) "${s.temp} degrees" else "No set temperature" }) {
                        Digits(if (s.mode.hasTemp) s.temp else null, ink, Modifier.size(112.dp, 90.dp))
                        if (s.mode.hasTemp) Text("°C", style = SkyText.copy(fontSize = 20.sp, color = ink), modifier = Modifier.padding(start = 8.dp))
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fan = remote.ac.fanNow(s)
                            // Turns as fast as the air moves.
                            ModeIcon(Mode.Fan, ink, Modifier.size(18.dp).graphicsLayer { rotationZ = (air.travel * 200 % 360).toFloat() })
                            Text("Fan ${fan.label.lowercase()}", style = SkyText.copy(color = ink))
                            FanBars(when (fan) { FanSpeed.Auto -> 0; FanSpeed.Low -> 1; FanSpeed.Mid -> 2; FanSpeed.High -> 3 }, ink, Modifier.size(22.dp, 18.dp))
                        }
                        val swing = when {
                            s.swingUpDown && s.swingLeftRight -> "Swing both ways"
                            s.swingUpDown -> "Swing up-down"
                            s.swingLeftRight -> "Swing left-right"
                            else -> "No swing"
                        }
                        Text(swing, style = SkyText.copy(color = ink))
                    }
                }
                val hours = remote.hoursLeft
                val notes = listOfNotNull(
                    (Glyph.Eco to "Eco").takeIf { s.eco }, (Glyph.Turbo to "Turbo").takeIf { s.turbo }, (Glyph.Sleep to "Sleep").takeIf { s.sleep },
                    (Glyph.Heater to "Heater").takeIf { s.heatBoost }, (Glyph.Health to "Health").takeIf { s.health },
                    (Glyph.Timer to "${if (s.on) "Off" else "On"} in $hours h").takeIf { hours > 0 },
                )
                Spacer(Modifier.height(8.dp))
                if (notes.isEmpty()) Text(if (s.on) " " else "Changes are sent when you turn it on", style = SkyText)
                // Two lines on narrow phones when nearly everything is on.
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    notes.forEach { (glyph, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            GlyphIcon(glyph, Color.White, Modifier.size(15.dp))
                            Text(label, style = SkyText, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modes(remote: Remote) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Mode.entries.forEach { m ->
        val chosen = m == remote.state.mode
        Choice(chosen, { remote.mode(m) }, 62.dp) { ink ->
            ModeIcon(m, if (chosen) ink else hue(m, LocalPalette.current.dark), Modifier.size(24.dp))
            Spacer(Modifier.height(3.dp))
            Text(m.label, style = KeyText, color = ink)
        }
    }
}

@Composable
private fun Fans(remote: Remote) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text("Fan", style = KeyText, color = LocalPalette.current.dim, modifier = Modifier.width(36.dp))
    FanSpeed.entries.forEach { f ->
        Choice(f == remote.ac.fanNow(remote.state), { remote.fan(f) }, 48.dp, f in remote.ac.fans(remote.state.mode)) { ink -> Text(f.label, style = KeyText, color = ink) }
    }
}

/** A raised key that gives a little under the finger. */
@Composable
private fun Modifier.key(shape: Shape, top: Color, bottom: Color, touch: MutableInteractionSource, raised: Boolean = true): Modifier {
    val down by touch.collectIsPressedAsState()
    val give by animateFloatAsState(if (down) 0.95f else 1f, if (down) tween(60) else spring(0.5f, 500f), label = "give")
    return graphicsLayer { scaleX = give; scaleY = give }
        .shadow(if (raised) 3.dp else 0.dp, shape, ambientColor = Color(0x66203038), spotColor = Color(0x99203038))
        .clip(shape).background(Brush.verticalGradient(listOf(top, bottom)))
}

@Composable
private fun Modifier.key(shape: Shape, lit: Boolean, enabled: Boolean, touch: MutableInteractionSource): Modifier {
    val p = LocalPalette.current
    val on by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "key")
    return key(shape, lerp(p.keyTop, lerp(p.lit, Color.White, 0.08f), on), lerp(p.key, p.lit, on), touch, enabled || lit)
}

@Composable
private fun RowScope.Choice(chosen: Boolean, onClick: () -> Unit, height: Dp, enabled: Boolean = true, content: @Composable ColumnScope.(Color) -> Unit) {
    val p = LocalPalette.current
    val touch = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).height(height).key(KEY, chosen, enabled, touch)
            .selectable(chosen, touch, ripple(), enabled, Role.RadioButton, tap(onClick)),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) { content((if (chosen) p.onLit else p.ink).fadedUnless(enabled)) }
}

private val KEY = RoundedCornerShape(16.dp)
private const val INNER = 0.5f
private const val HALF = 41f

/** Temperature and swing around the power key, where the real remote has its fan key. */
@Composable
private fun Ring(remote: Remote, outer: Dp) = Box(Modifier.size(outer), Alignment.Center) {
    val s = remote.state
    val warm = s.mode.hasTemp
    val strength by animateFloatAsState(if (s.on) 1f else 0.45f, tween(500), label = "dial strength")
    Dial(remote.ac.temps, s.temp.takeIf { warm }, strength, LocalPalette.current.dim.copy(alpha = 0.28f).compositeOver(LocalPalette.current.body), Modifier.matchParentSize())
    RingKeys(remote, outer - 36.dp)
}

@Composable
private fun RingKeys(remote: Remote, size: Dp) = Box(Modifier.size(size)) {
    val s = remote.state
    val warm = s.mode.hasTemp
    val (long, short) = RingKeyShape.extent(INNER, HALF)
    val a = size / 2 * long
    val b = size / 2 * short
    val thick = size / 2 * (1 - INNER)
    RingKey(Side.Up, "Warmer", false, warm && s.temp < remote.ac.temps.last, Modifier.align(Alignment.TopCenter).size(a, b), thick, { remote.temp(1) }) {
        Arrows(listOf(Side.Up), it, Modifier.size(26.dp)); Text("Temp", style = KeyText, color = it)
    }
    RingKey(Side.Down, "Cooler", false, warm && s.temp > remote.ac.temps.first, Modifier.align(Alignment.BottomCenter).size(a, b), thick, { remote.temp(-1) }) {
        Text("Temp", style = KeyText, color = it); Arrows(listOf(Side.Down), it, Modifier.size(26.dp))
    }
    RingKey(Side.Left, "Swing left-right", s.swingLeftRight, true, Modifier.align(Alignment.CenterStart).size(b, a), thick, remote::swingLeftRight) {
        Arrows(listOf(Side.Left, Side.Right), it, Modifier.size(26.dp)); Text("Swing", style = KeyText, color = it, maxLines = 1, softWrap = false)
    }
    RingKey(Side.Right, "Swing up-down", s.swingUpDown, true, Modifier.align(Alignment.CenterEnd).size(b, a), thick, remote::swingUpDown) {
        Arrows(listOf(Side.Up, Side.Down), it, Modifier.size(26.dp)); Text("Swing", style = KeyText, color = it, maxLines = 1, softWrap = false)
    }
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.align(Alignment.Center).size(size * (INNER - 0.06f)).key(CircleShape, AmberTop, Amber, touch)
            .clickable(touch, ripple(), role = Role.Button, onClick = tap(remote::power))
            .semantics { contentDescription = if (s.on) "Turn off" else "Turn on" },
        contentAlignment = Alignment.Center,
    ) { PowerIcon(OnAmber, Modifier.size(40.dp)) }
}

@Composable
private fun RingKey(side: Side, name: String, lit: Boolean, enabled: Boolean, modifier: Modifier, thick: Dp, onClick: () -> Unit, content: @Composable ColumnScope.(Color) -> Unit) {
    val p = LocalPalette.current
    val swing = side == Side.Left || side == Side.Right
    val tap = tap(onClick)
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier.key(remember(side) { RingKeyShape(side, INNER, HALF) }, lit, enabled, touch).then(
            if (swing) Modifier.toggleable(lit, touch, ripple(), enabled, Role.Switch) { tap() }
            else Modifier.clickable(touch, ripple(), enabled, role = Role.Button, onClick = tap),
        ).semantics { contentDescription = name },
    ) {
        // The label sits in the middle of the band, not of the box, which also covers the curve.
        val band = when (side) {
            Side.Up -> Modifier.align(Alignment.TopCenter).height(thick)
            Side.Down -> Modifier.align(Alignment.BottomCenter).height(thick)
            Side.Left -> Modifier.align(Alignment.CenterStart).width(thick)
            Side.Right -> Modifier.align(Alignment.CenterEnd).width(thick)
        }
        Column(band.clearAndSetSemantics {}, Arrangement.Center, Alignment.CenterHorizontally) {
            content((if (lit) p.onLit else p.ink).fadedUnless(enabled))
        }
    }
}

@Composable
private fun Extras(remote: Remote, onTimer: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val s = remote.state
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle(Glyph.Eco, "Eco", s.eco, s.mode.hasBoost, remote::eco)
        Toggle(Glyph.Turbo, "Turbo", s.turbo, s.mode.hasBoost, remote::turbo)
        Toggle(Glyph.Sleep, "Sleep", s.sleep, true, remote::sleep)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle(Glyph.Timer, "Timer", remote.hoursLeft > 0, true, onTimer)
        Push("Display", s.on, Glyph.Display, remote::display)
        if (remote.ac == Ac.Daytek) Toggle(Glyph.Heater, "Heater", s.heatBoost, s.mode == Mode.Heat, remote::heatBoost)
        else Toggle(Glyph.Health, "Health", s.health, true, remote::health)
    }
}

@Composable
private fun RowScope.Toggle(glyph: Glyph, label: String, lit: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tap = tap(onClick)
    val touch = remember { MutableInteractionSource() }
    KeyBox(
        label, (if (lit) p.onLit else p.ink).fadedUnless(enabled), glyph,
        Modifier.key(KEY, lit, enabled, touch).toggleable(lit, touch, ripple(), enabled, Role.Switch) { tap() },
    )
}

@Composable
private fun RowScope.Push(label: String, enabled: Boolean, glyph: Glyph? = null, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    KeyBox(
        label, LocalPalette.current.ink.fadedUnless(enabled), glyph,
        Modifier.key(KEY, false, enabled, touch).clickable(touch, ripple(), enabled, role = Role.Button, onClick = tap(onClick)),
    )
}

@Composable
private fun RowScope.KeyBox(label: String, ink: Color, glyph: Glyph?, modifier: Modifier) = Row(
    Modifier.weight(1f).height(48.dp).then(modifier), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    if (glyph != null) GlyphIcon(glyph, ink, Modifier.size(18.dp))
    Text(label, style = KeyText, color = ink, maxLines = 1)
}

@Composable
private fun TimerDialog(remote: Remote, close: () -> Unit) = Dialog(close) {
    val p = LocalPalette.current
    val running = remote.hoursLeft
    var hours by rememberSaveable { mutableIntStateOf(if (running > 0) running else 1) }
    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(p.body).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (remote.state.on) "Turn off in" else "Turn on in", style = KeyText.copy(fontSize = 20.sp, lineHeight = 26.sp), color = p.ink)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            TimerStep("−", "One hour less", hours > 1) { hours-- }
            Text(
                "$hours ${if (hours == 1) "hour" else "hours"}", Modifier.weight(1.6f),
                style = KeyText.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold), color = p.ink, textAlign = TextAlign.Center,
            )
            TimerStep("+", "One hour more", hours < Remote.MAX_HOURS) { hours++ }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            if (running > 0) Push("Cancel timer", true) { remote.timer(0); close() } else Push("Close", true, onClick = close)
            val touch = remember { MutableInteractionSource() }
            KeyBox("Set timer", OnAmber, null, Modifier.key(KEY, AmberTop, Amber, touch).clickable(touch, ripple(), role = Role.Button, onClick = tap { remote.timer(hours); close() }))
        }
    }
}

@Composable
private fun RowScope.TimerStep(sign: String, name: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.weight(1f).height(56.dp).key(KEY, false, enabled, touch)
            .clickable(touch, ripple(), enabled, role = Role.Button, onClick = tap(onClick)).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = KeyText.copy(fontSize = 26.sp, lineHeight = 30.sp), color = p.ink.fadedUnless(enabled), modifier = Modifier.clearAndSetSemantics {}) }
}

/** Keys answer with a tick, so the remote can be used without looking. */
@Composable
private fun tap(action: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return { haptics.performHapticFeedback(HapticFeedbackType.LongPress); action() }
}

private fun Color.fadedUnless(enabled: Boolean) = if (enabled) this else copy(alpha = 0.35f)
