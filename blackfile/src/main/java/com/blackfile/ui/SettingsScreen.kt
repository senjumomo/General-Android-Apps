package com.blackfile.ui

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blackfile.data.Catalog
import com.blackfile.data.Library
import com.blackfile.data.Look
import com.blackfile.data.Pack
import com.blackfile.data.Sync
import kotlinx.coroutines.launch

@Composable
fun LookPicker(library: Library) = Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
    Look.entries.forEach { l -> Chip(l.name, library.look == l) { library.choose(l) } }
}

@Composable
fun TextScalePicker(library: Library) {
    val p = palette
    Text("Text size", color = p.ink, style = Type.label)
    Slider(
        library.textScale, library::chooseTextScale, valueRange = 0.85f..1.45f, steps = 5,
        colors = SliderDefaults.colors(thumbColor = p.ink, activeTrackColor = p.ink, inactiveTrackColor = p.line, activeTickColor = p.ground, inactiveTickColor = p.dim),
    )
    Text(
        "The door was logged as closed at 04:10. It was logged again, still closed, from the other side.",
        color = p.ink, style = Type.body.copy(fontSize = Type.body.fontSize * library.textScale, lineHeight = Type.body.lineHeight * library.textScale),
    )
}

@Composable
fun SettingsScreen(library: Library, catalog: Catalog, back: () -> Unit) {
    val p = palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bytes by remember { mutableLongStateOf(0) }
    LaunchedEffect(library.packs.values.count { it == Pack.Ready }) { bytes = library.offlineBytes() }
    fun web(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Icons.Back, "Back", p.ink, onClick = back)
            Text("Settings", Modifier.padding(start = 6.dp), color = p.ink, style = Type.section)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    LookPicker(library)
                    TextScalePicker(library)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 20.dp).toggleable(library.showMature, role = Role.Switch, onValueChange = library::chooseMature),
                        Arrangement.SpaceBetween, Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 16.dp)) {
                            Text("Show adult files", color = p.ink, style = Type.label)
                            Text("Lists files the wiki tags as adult", color = p.dim, style = Type.small)
                        }
                        Switch(library.showMature, null)
                    }
                }
            }
            item { Section("Catalogue") }
            item {
                Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
                    val s = library.sync
                    Text(
                        when (s) {
                            is Sync.Running -> if (s.count > 0) "Updating, ${s.count.grouped()} files read" else "Updating"
                            is Sync.Failed -> "The last update failed. ${s.message}"
                            Sync.Idle -> "${files(catalog.entries.size)}. Updated: " + if (library.updatedAt == 0L) "not yet" else DateUtils.getRelativeTimeSpanString(library.updatedAt).toString()
                        },
                        color = p.dim, style = Type.label,
                    )
                    if (s !is Sync.Running) ActionButton("Update now", quiet = true) { library.refresh() }
                }
            }
            item { Section("Offline") }
            item {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
                    Text("Files you open are kept for offline reading. You can also download the text of a whole set, about 3 to 8 MB each. Pictures still need a connection.", color = p.dim, style = Type.label)
                    if (bytes > 0) ActionButton("Clear ${Formatter.formatShortFileSize(context, bytes)}", quiet = true) { scope.launch { library.clearOffline(); bytes = library.offlineBytes() } }
                }
            }
            items(catalog.packs, key = { it.first }) { (file, count) -> PackRow(library, file, count) }
            item { Section("About") }
            item {
                Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Blackfile is an unofficial reader. It is not made or endorsed by the SCP Wiki. Articles belong to their authors and are shared under CC BY-SA 3.0. The catalogue comes from the SCP Data API. The short summaries on 1,000 of the cards were written for this app; the others open with the article's own words.",
                        color = p.dim, style = Type.label,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("SCP Wiki", quiet = true) { web("https://scp-wiki.wikidot.com/") }
                        ActionButton("Data API", quiet = true) { web("https://scp-data.tedivm.com/") }
                        ActionButton("Licence", quiet = true) { web(LICENCE) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackRow(library: Library, file: String, count: Int) {
    val p = palette
    val state = library.packs[file]
    val idle = state == null || state is Pack.Failed
    Row(
        Modifier.fillMaxWidth().clickable(enabled = idle, role = Role.Button, onClickLabel = "Download") { library.downloadPack(file) }.padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(Catalog.packLabel(file), color = p.ink, style = Type.label)
            Text(
                when (state) {
                    is Pack.Loading -> "${state.done} of $count"
                    is Pack.Failed -> "Failed. ${state.message}"
                    Pack.Ready -> "Downloaded"
                    null -> files(count)
                },
                color = p.dim, style = Type.small,
            )
        }
        Box(Modifier.size(28.dp), Alignment.Center) {
            when (state) {
                is Pack.Loading -> CircularProgressIndicator({ state.done / count.coerceAtLeast(1).toFloat() }, Modifier.size(22.dp), color = p.ink, strokeWidth = 2.dp, trackColor = p.line)
                Pack.Ready -> Glyph(Icons.Check, p.dim)
                else -> Glyph(Icons.Download, p.ink)
            }
        }
    }
}
