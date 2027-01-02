package com.acfinder

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val Night = Color(0xFF0E1418)
internal val Panel = Color(0xFF19232A)
internal val Key = Color(0xFF2A3841)
internal val Ink = Color(0xFFE8EEF0)
internal val Dim = Color(0xFFA3B3BB)
internal val Cold = Color(0xFF7FD0E6)
internal val Amber = Color(0xFFF2B01E) // The Daytek remote's power key.
internal val Warn = Color(0xFFFFB4A0)

private val Manrope = FontFamily(
    Font(R.font.manrope_400_normal, FontWeight.Normal),
    Font(R.font.manrope_600_normal, FontWeight.SemiBold),
    Font(R.font.manrope_700_normal, FontWeight.Bold),
)
internal val Title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, color = Ink)
internal val Label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, color = Ink)
internal val Body = TextStyle(fontFamily = Manrope, fontSize = 15.sp, lineHeight = 22.sp, color = Dim)

@Composable
fun AcFinderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = Night, surface = Night, primary = Cold, onPrimary = Night),
        content = content,
    )
}

@Composable
fun AcFinderApp(finder: Finder, reading: Reading, startOnRead: Boolean = false) {
    var onRead by rememberSaveable { mutableStateOf(startOnRead) }
    val busy = finder.running || reading.listeningFor != null
    Column(Modifier.fillMaxSize().background(Night).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp)).background(Panel).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab("Try codes", !onRead, !busy, Modifier.weight(1f)) { onRead = false }
            Tab("Read remote", onRead, !busy, Modifier.weight(1f)) { onRead = true }
        }
        if (onRead) ReadScreen(reading) else FinderScreen(finder)
    }
}

@Composable
private fun Tab(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (selected) Key else Color.Transparent)
            .selectable(selected, enabled = enabled, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Label, color = if (selected) Ink else Dim) }

@Composable
fun FinderScreen(finder: Finder) {
    val scope = rememberCoroutineScope()
    var run by remember { mutableStateOf<Job?>(null) }
    var sending by remember { mutableStateOf<Job?>(null) }
    // One signal at a time: overlapping sends would garble each other.
    fun send(block: suspend () -> Unit) {
        if (sending?.isActive != true && !finder.running) sending = scope.launch { block() }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { run?.cancel() }
    val view = LocalView.current
    DisposableEffect(finder.running) {
        view.keepScreenOn = finder.running
        onDispose { view.keepScreenOn = false }
    }

    Column(Modifier.fillMaxSize()) {
        val found = finder.found
        when {
            !finder.hasBlaster -> Message("This phone can't send IR", "Android reports no infrared blaster on this phone, so it can't control an AC directly.")
            finder.suspects.isNotEmpty() -> Suspects(finder, ::send)
            found != null -> Found(finder, found, ::send)
            else -> Search(
                finder, ::send,
                onRun = { if (sending?.isActive != true) run = scope.launch { finder.run() } },
                onPause = { run?.cancel() },
                onBeep = { run?.cancel(); finder.heardBeep() },
            )
        }
    }
}

@Composable
private fun Search(
    finder: Finder,
    send: (suspend () -> Unit) -> Unit,
    onRun: () -> Unit,
    onPause: () -> Unit,
    onBeep: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val code = finder.current
    val newest = finder.codes.last().round
    val new = newest > 1 && code.round == newest
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(20.dp)) {
        Text(
            "Code ${finder.index + 1} of ${finder.codes.size}" + when {
                code.likely && new -> ", new and likely"
                code.likely -> ", a likely match"
                new -> ", new"
                else -> ""
            },
            style = Body, color = if (code.likely) Cold else Dim,
        )
        Spacer(Modifier.height(4.dp))
        Text(code.name, style = Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Used by ${code.brands.joinToString()}", style = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(18.dp))
        if (finder.running) {
            Text("Listen for a beep. Tap the button below as soon as you hear one.", style = Body, color = Ink, minLines = 2)
        } else {
            SendKeys(finder, code, send)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlainKey("Previous", Modifier.weight(1f), enabled = finder.index > 0) { finder.select(finder.index - 1) }
                PlainKey("Next", Modifier.weight(1f), enabled = finder.index < finder.codes.lastIndex) { finder.select(finder.index + 1) }
            }
            TextButton({ finder.confirm(code) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) {
                Text("This one works", style = Label, color = Cold)
            }
        }
        finder.error?.let { Text(it, style = Body, color = Warn) }
    }

    val list = rememberLazyListState()
    LaunchedEffect(finder.index) { list.animateScrollToItem((finder.index - 1).coerceAtLeast(0)) }
    LazyColumn(Modifier.weight(1f).padding(top = 10.dp), list, contentPadding = PaddingValues(horizontal = 16.dp)) {
        itemsIndexed(finder.codes, key = { _, c -> c.id }) { i, c ->
            val here = i == finder.index
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (here) Panel else Color.Transparent)
                    .clickable(enabled = !finder.running) { finder.select(i) }
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", style = Body, modifier = Modifier.width(36.dp))
                Text(c.name, style = Label, color = if (here) Cold else Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (c.likely || newest > 1 && c.round == newest) Text(if (newest > 1 && c.round == newest) "New" else "Likely", style = Body)
            }
        }
    }

    Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp)) {
        if (finder.running) {
            MainKey("It beeped", Amber, Modifier.fillMaxWidth().height(84.dp), onClick = onBeep)
            TextButton(onPause, Modifier.align(Alignment.CenterHorizontally)) { Text("Pause", style = Label) }
        } else {
            Text(
                if (finder.reachedEnd) "That was the last code. Move closer, check that the AC has power, and run it again."
                else "Point the top edge of the phone at the AC, within about 3 metres.",
                style = Body, modifier = Modifier.padding(bottom = 12.dp),
            )
            MainKey(
                when {
                    finder.reachedEnd -> "Run again from the start"
                    finder.index == 0 -> "Try every code"
                    else -> "Try every code from here"
                },
                Cold, Modifier.fillMaxWidth().height(60.dp), onClick = onRun,
            )
        }
    }
}

@Composable
private fun Suspects(finder: Finder, send: (suspend () -> Unit) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Which one was it?", style = Title, modifier = Modifier.padding(top = 8.dp))
        Text("These were the last codes sent. Try each again, and pick the one the AC answers.", style = Body)
        finder.suspects.forEach { code ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp)) {
                Text(code.name, style = Label)
                Spacer(Modifier.height(10.dp))
                SendKeys(finder, code, send)
                TextButton({ finder.confirm(code) }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text("This one works", style = Label, color = Cold)
                }
            }
        }
        finder.error?.let { Text(it, style = Body, color = Warn) }
        PlainKey("None of these, keep looking", Modifier.fillMaxWidth()) { finder.noneOfThese() }
    }

@Composable
private fun Found(finder: Finder, code: IrCode, send: (suspend () -> Unit) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val context = LocalContext.current
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(20.dp)) {
            Text("Your AC answers to", style = Body, color = Cold)
            Text(code.name, style = Title)
            Text("Code ${code.id}", style = Body)
            Spacer(Modifier.height(18.dp))
            SendKeys(finder, code, send)
            finder.error?.let { Text(it, style = Body, color = Warn, modifier = Modifier.padding(top = 10.dp)) }
        }
        Text("Check that the AC really cools at 24°C and turns off. Then share this code name so the full remote can be built for it.", style = Body)
        PlainKey("Share the code name", Modifier.fillMaxWidth()) {
            context.shareText("AC Finder match: ${code.name} (${code.id})")
        }
        PlainKey("It's wrong, keep looking", Modifier.fillMaxWidth()) { finder.forget() }
    }

@Composable
internal fun Message(title: String, body: String) = Column(Modifier.padding(20.dp)) {
    Text(title, style = Title)
    Spacer(Modifier.height(8.dp))
    Text(body, style = Body)
}

@Composable
private fun SendKeys(finder: Finder, code: IrCode, send: (suspend () -> Unit) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MainKey("Cool 24°C", Cold, Modifier.weight(1.6f).height(60.dp)) { send { finder.sendOn(code) } }
        MainKey("Off", Amber, Modifier.weight(1f).height(60.dp)) { send { finder.sendOff(code) } }
    }

@Composable
internal fun MainKey(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) =
    Button(onClick, modifier, contentPadding = PaddingValues(horizontal = 12.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(color, Night)) {
        Text(text, style = Label, color = Night, fontSize = 18.sp)
    }

@Composable
internal fun PlainKey(text: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(Key, Ink, disabledContainerColor = Key.copy(alpha = 0.4f), disabledContentColor = Dim.copy(alpha = 0.5f)),
    ) { Box { Text(text, style = Label, color = if (enabled) Ink else Dim.copy(alpha = 0.6f)) } }

internal fun Context.shareText(text: String) =
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
