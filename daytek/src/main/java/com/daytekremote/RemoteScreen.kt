package com.daytekremote

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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

private class Palette(val body: Color, val key: Color, val pressed: Color, val ink: Color, val dim: Color, val onPressed: Color)

// The remote's own white, and a dark twin for the bedroom.
private val Day = Palette(Color(0xFFF1F3F2), Color(0xFFDFE4E2), Color(0xFF2F4047), Color(0xFF222B2F), Color(0xFF56636A), Color.White)
private val Dark = Palette(Color(0xFF111618), Color(0xFF232C30), Color(0xFFC9D6DA), Color(0xFFE6ECEE), Color(0xFF9BA9AF), Color(0xFF111618))
private val LocalPalette = staticCompositionLocalOf { Day }

private val Amber = Color(0xFFF2B01E)
private val OnAmber = Color(0xFF3B2A00)
private val LcdInk = Color(0xFF14211F)

/** The LCD's backlight says what the AC is doing. */
private fun backlight(s: AcState) = if (!s.on) Color(0xFF9DA9A8) else when (s.mode) {
    Mode.Cool -> Color(0xFF9ED6EA)
    Mode.Heat -> Color(0xFFF7B58A)
    Mode.Dry -> Color(0xFFB9D8A6)
    Mode.Fan -> Color(0xFFD3DCDD)
    Mode.Auto -> Color(0xFFC9C3EC)
}

private val Manrope = FontFamily(
    Font(R.font.manrope_400_normal, FontWeight.Normal),
    Font(R.font.manrope_600_normal, FontWeight.SemiBold),
    Font(R.font.manrope_700_normal, FontWeight.Bold),
)
private val KeyText = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp)
private val LcdText = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, color = LcdInk)

@Composable
fun RemoteScreen(remote: Remote, dark: Boolean = isSystemInDarkTheme()) =
    CompositionLocalProvider(LocalPalette provides if (dark) Dark else Day, LocalIndication provides ripple()) {
        LaunchedEffect(remote) { while (true) { remote.tick(); delay(15_000) } }
        var fixOpen by rememberSaveable { mutableStateOf(false) }
        var timerOpen by rememberSaveable { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.body).statusBarsPadding().navigationBarsPadding()) {
            val ring = (maxHeight - 526.dp).coerceIn(216.dp, 290.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 18.dp, vertical = 12.dp),
                Arrangement.SpaceBetween, Alignment.CenterHorizontally,
            ) {
                Lcd(remote)
                Spacer(Modifier.height(12.dp))
                Modes(remote)
                Spacer(Modifier.height(10.dp))
                Ring(remote, ring)
                Spacer(Modifier.height(10.dp))
                Fans(remote)
                Spacer(Modifier.height(10.dp))
                Extras(remote) { timerOpen = true }
                Spacer(Modifier.height(8.dp))
                Row {
                    Push(remote.fix?.let { "°C fix is on (${it.id})" } ?: "AC shows °F? Fix it", true) { fixOpen = true }
                }
            }
        }
        if (fixOpen) FixDialog(remote) { fixOpen = false }
        if (timerOpen) TimerDialog(remote) { timerOpen = false }
    }

@Composable
private fun Lcd(remote: Remote) {
    val s = remote.state
    val light by animateColorAsState(backlight(s), label = "backlight")
    val status = when {
        !remote.hasBlaster -> "This phone has no infrared light"
        remote.error != null -> remote.error!!
        !s.on -> "Off"
        else -> s.mode.label
    }
    Column(
        Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(18.dp)).background(light).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(status, style = LcdText.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp), modifier = Modifier.weight(1f))
            // Lit while the phone is sending.
            Box(Modifier.size(9.dp).clip(CircleShape).background(LcdInk.copy(alpha = if (remote.sending) 1f else 0.12f)))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            val ink = if (s.on) LcdInk else LcdInk.copy(alpha = 0.45f)
            Row(Modifier.clearAndSetSemantics { contentDescription = if (s.mode.hasTemp) "${s.temp} degrees" else "No set temperature" }) {
                LcdNumber(if (s.mode.hasTemp) s.temp else null, ink, Modifier.size(104.dp, 86.dp))
                Text("°C", style = LcdText.copy(fontSize = 20.sp, color = ink), modifier = Modifier.padding(start = 8.dp))
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fan ${s.fan.label.lowercase()}", style = LcdText.copy(color = ink))
                    FanBars(when (s.fan) { FanSpeed.Auto -> 0; FanSpeed.Low -> 1; FanSpeed.Mid -> 2; FanSpeed.High -> 3 }, ink, Modifier.size(22.dp, 18.dp))
                }
                val swing = when {
                    s.swingUpDown && s.swingLeftRight -> "Swing both ways"
                    s.swingUpDown -> "Swing up-down"
                    s.swingLeftRight -> "Swing left-right"
                    else -> "No swing"
                }
                Text(swing, style = LcdText.copy(color = ink))
            }
        }
        val hours = remote.hoursLeft
        val notes = listOfNotNull(
            "Eco".takeIf { s.eco }, "Turbo".takeIf { s.turbo }, "Sleep".takeIf { s.sleep }, "Heater".takeIf { s.heatBoost },
            "${if (s.on) "Off" else "On"} in $hours h".takeIf { hours > 0 },
        )
        Text(
            if (notes.isNotEmpty()) notes.joinToString("   ") else if (s.on) " " else "Changes are sent when you turn it on",
            style = LcdText, maxLines = 1,
        )
    }
}

@Composable
private fun Modes(remote: Remote) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Mode.entries.forEach { m ->
        Choice(m == remote.state.mode, { remote.mode(m) }, 62.dp) { ink ->
            ModeIcon(m, ink, Modifier.size(22.dp))
            Spacer(Modifier.height(3.dp))
            Text(m.label, style = KeyText, color = ink)
        }
    }
}

@Composable
private fun Fans(remote: Remote) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text("Fan", style = KeyText, color = LocalPalette.current.dim, modifier = Modifier.width(36.dp))
    FanSpeed.entries.forEach { f ->
        Choice(f == remote.state.fan, { remote.fan(f) }, 48.dp, f in remote.state.mode.fans) { ink -> Text(f.label, style = KeyText, color = ink) }
    }
}

@Composable
private fun RowScope.Choice(chosen: Boolean, onClick: () -> Unit, height: Dp, enabled: Boolean = true, content: @Composable ColumnScope.(Color) -> Unit) {
    val p = LocalPalette.current
    val tap = tap(onClick)
    Column(
        Modifier.weight(1f).height(height).clip(RoundedCornerShape(14.dp)).background(if (chosen) p.pressed else p.key)
            .selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = tap),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) { content((if (chosen) p.onPressed else p.ink).fadedUnless(enabled)) }
}

private const val INNER = 0.5f
private const val HALF = 41f

/** Temperature and swing around the power key, where the real remote has its fan key. */
@Composable
private fun Ring(remote: Remote, size: Dp) = Box(Modifier.size(size)) {
    val s = remote.state
    val warm = s.mode.hasTemp
    val (long, short) = RingKeyShape.extent(INNER, HALF)
    val a = size / 2 * long
    val b = size / 2 * short
    val thick = size / 2 * (1 - INNER)
    RingKey(Side.Up, "Warmer", false, warm && s.temp < AcState.MAX, Modifier.align(Alignment.TopCenter).size(a, b), thick, { remote.temp(1) }) {
        Arrows(listOf(Side.Up), it, Modifier.size(26.dp)); Text("Temp", style = KeyText, color = it)
    }
    RingKey(Side.Down, "Cooler", false, warm && s.temp > AcState.MIN, Modifier.align(Alignment.BottomCenter).size(a, b), thick, { remote.temp(-1) }) {
        Text("Temp", style = KeyText, color = it); Arrows(listOf(Side.Down), it, Modifier.size(26.dp))
    }
    RingKey(Side.Left, "Swing left-right", s.swingLeftRight, true, Modifier.align(Alignment.CenterStart).size(b, a), thick, remote::swingLeftRight) {
        Arrows(listOf(Side.Left, Side.Right), it, Modifier.size(26.dp)); Text("Swing", style = KeyText, color = it)
    }
    RingKey(Side.Right, "Swing up-down", s.swingUpDown, true, Modifier.align(Alignment.CenterEnd).size(b, a), thick, remote::swingUpDown) {
        Arrows(listOf(Side.Up, Side.Down), it, Modifier.size(26.dp)); Text("Swing", style = KeyText, color = it)
    }
    Box(
        Modifier.align(Alignment.Center).size(size * (INNER - 0.06f)).clip(CircleShape).background(Amber)
            .clickable(role = Role.Button, onClick = tap(remote::power))
            .semantics { contentDescription = if (s.on) "Turn off" else "Turn on" },
        contentAlignment = Alignment.Center,
    ) { PowerIcon(OnAmber, Modifier.size(40.dp)) }
}

@Composable
private fun RingKey(side: Side, name: String, lit: Boolean, enabled: Boolean, modifier: Modifier, thick: Dp, onClick: () -> Unit, content: @Composable ColumnScope.(Color) -> Unit) {
    val p = LocalPalette.current
    val swing = side == Side.Left || side == Side.Right
    val tap = tap(onClick)
    Box(
        modifier.clip(remember(side) { RingKeyShape(side, INNER, HALF) }).background(if (lit) p.pressed else p.key).then(
            if (swing) Modifier.toggleable(lit, enabled = enabled, role = Role.Switch) { tap() }
            else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = tap),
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
            content((if (lit) p.onPressed else p.ink).fadedUnless(enabled))
        }
    }
}

@Composable
private fun Extras(remote: Remote, onTimer: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val s = remote.state
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle("Eco", s.eco, s.mode.hasBoost, remote::eco)
        Toggle("Turbo", s.turbo, s.mode.hasBoost, remote::turbo)
        Toggle("Sleep", s.sleep, true, remote::sleep)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle("Timer", remote.hoursLeft > 0, true, onTimer)
        Push("Display", s.on, remote::display)
        Toggle("Heater", s.heatBoost, s.mode == Mode.Heat, remote::heatBoost)
    }
}

@Composable
private fun RowScope.Toggle(label: String, lit: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tap = tap(onClick)
    KeyBox(label, if (lit) p.pressed else p.key, (if (lit) p.onPressed else p.ink).fadedUnless(enabled)) {
        Modifier.toggleable(lit, enabled = enabled, role = Role.Switch) { tap() }
    }
}

@Composable
private fun RowScope.Push(label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tap = tap(onClick)
    KeyBox(label, p.key, p.ink.fadedUnless(enabled)) { Modifier.clickable(enabled = enabled, role = Role.Button, onClick = tap) }
}

@Composable
private fun RowScope.KeyBox(label: String, color: Color, ink: Color, action: () -> Modifier) = Box(
    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(color).then(action()),
    contentAlignment = Alignment.Center,
) { Text(label, style = KeyText, color = ink) }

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
            if (running > 0) Push("Cancel timer", true) { remote.timer(0); close() } else Push("Close", true, close)
            Primary("Set timer") { remote.timer(hours); close() }
        }
    }
}

/** Tries one bit after another until the user sees °C. */
@Composable
private fun FixDialog(remote: Remote, close: () -> Unit) = Dialog(close) {
    val p = LocalPalette.current
    // -1 explains, ALL.size means nothing worked.
    var step by rememberSaveable { mutableIntStateOf(-1) }
    fun go(to: Int) { step = to; Fix.ALL.getOrNull(to)?.let(remote::tryFix) }
    val body = KeyText.copy(fontWeight = FontWeight.Normal, lineHeight = 21.sp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.body).padding(22.dp), Arrangement.spacedBy(14.dp)) {
        val trial = Fix.ALL.getOrNull(step)
        Text(
            if (step < 0) "Get °C back" else if (trial == null) "None of them worked" else "Try ${step + 1} of ${Fix.ALL.size}",
            style = KeyText.copy(fontSize = 20.sp, lineHeight = 26.sp), color = p.ink,
        )
        Text(
            when {
                step < 0 -> "The app turns the AC on ${Fix.ALL.size} times, a little differently each time. Point the phone at the AC and watch its display. Stop when it shows °C."
                trial == null -> "The display should still work as before. Close this and tell Claude that all ${Fix.ALL.size} failed."
                else -> "What does the AC's display show now? It may not beep every time."
            },
            style = body, color = p.ink,
        )
        if (step < 0) {
            Row { Primary("Start") { go(0) } }
            if (remote.fix != null) Row { Push("Remove the fix", true) { remote.keepFix(null); close() } }
        } else if (trial != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Push("Still °F", true) { go(step + 1) }
                Primary("°C now") { remote.keepFix(trial); close() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Push("Back", step > 0) { go(step - 1) }
                Push("Send again", true) { go(step) }
            }
        }
        Row { Push("Close", true, close) }
    }
}

@Composable
private fun RowScope.Primary(label: String, onClick: () -> Unit) {
    val tap = tap(onClick)
    KeyBox(label, Amber, OnAmber) { Modifier.clickable(role = Role.Button, onClick = tap) }
}

@Composable
private fun RowScope.TimerStep(sign: String, name: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(p.key)
            .clickable(enabled = enabled, role = Role.Button, onClick = tap(onClick)).semantics { contentDescription = name },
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
