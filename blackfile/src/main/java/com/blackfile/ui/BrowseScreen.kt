package com.blackfile.ui

import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.blackfile.data.Catalog
import com.blackfile.data.Library
import com.blackfile.data.ObjectClass
import com.blackfile.data.Query
import com.blackfile.data.Sort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun BrowseScreen(
    library: Library, catalog: Catalog, query: Query, change: (Query) -> Unit,
    focus: Boolean, focused: () -> Unit, open: (String) -> Unit,
) {
    val p = palette
    val requester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val list = rememberLazyListState()
    var filters by remember { mutableStateOf(false) }
    val mature = library.showMature

    val found by produceState(initialValue = remember { query to catalog.search(query, mature) }, query, catalog, mature) {
        if (value.first != query || value.second.isEmpty()) value = query to withContext(Dispatchers.Default) { catalog.search(query, mature) }
    }
    val results = found.second

    LaunchedEffect(focus) { if (focus) { requester.requestFocus(); focused() } }
    var shownFor by rememberSaveable { mutableStateOf(query.toString()) }
    LaunchedEffect(found) {
        if (shownFor != found.first.toString()) { shownFor = found.first.toString(); list.scrollToItem(0) }
    }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (it) focusManager.clearFocus() } }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(CardShape).background(p.raised).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Search, p.dim, size = 20.dp)
                Box(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 14.dp)) {
                    if (query.text.isEmpty()) Text("Number, name, tag or author", color = p.dim, style = Type.label, maxLines = 1)
                    BasicTextField(
                        query.text, { change(query.copy(text = it)) }, Modifier.fillMaxWidth().focusRequester(requester),
                        textStyle = Type.label.copy(color = p.ink), cursorBrush = SolidColor(p.ink), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    )
                }
                if (query.text.isNotEmpty()) GlyphButton(Icons.Close, "Clear search", p.dim) { change(query.copy(text = "")) }
            }
            GlyphButton(Icons.Filter, "Filters", p.ink, Modifier.padding(start = 4.dp)) { focusManager.clearFocus(); filters = true }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
            Chip("With pictures", query.withImages) { change(query.copy(withImages = !query.withImages)) }
            query.series?.let { s -> Chip("${Catalog.seriesLabel(s)}  ×", true) { change(query.copy(series = null)) } }
            query.tag?.let { t -> Chip("${tagLabel(t)}  ×", true) { change(query.copy(tag = null)) } }
            for (c in ObjectClass.browsable) Chip(c.label, c in query.classes, color = p.of(c)) { change(query.toggle(c)) }
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "count") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.SpaceBetween) {
                    Text(files(results.size), color = p.dim, style = Type.small)
                    Text(query.sort.label, color = p.dim, style = Type.small)
                }
            }
            if (results.isEmpty()) item(key = "none") {
                Message("No files match", if (query.filterCount > 0) "Try fewer filters or a different search." else "Try a number like 2000, or a word from the name.") {
                    if (query.filterCount > 0) ActionButton("Clear filters", quiet = true) { change(Query(text = query.text, sort = query.sort)) }
                }
            }
            items(results, key = { it.link }) { e -> FileRow(e, read = e.link in library.read) { open(e.link) } }
        }
    }
    if (filters) Filters(catalog, query, results.size, change) { filters = false }
}

fun tagLabel(t: String) = t.replace('-', ' ').replaceFirstChar { it.uppercase() }

private fun Query.toggle(c: ObjectClass) = copy(classes = if (c in classes) classes - c else classes + c)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Filters(catalog: Catalog, query: Query, count: Int, change: (Query) -> Unit, close: () -> Unit) {
    val p = palette
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.raised) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            @Composable
            fun group(title: String, chips: @Composable () -> Unit) {
                Text(title, Modifier.padding(top = 18.dp, bottom = 10.dp), color = p.ink, style = Type.section)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            }
            group("Sort by") { for (s in Sort.entries) Chip(s.label, query.sort == s) { change(query.copy(sort = s)) } }
            group("Class") { for (c in ObjectClass.browsable) Chip(c.label, c in query.classes, color = p.of(c)) { change(query.toggle(c)) } }
            group("Series") {
                for (s in catalog.series) Chip(s.label, query.series == s.key) { change(query.copy(series = if (query.series == s.key) null else s.key)) }
            }
            Row(Modifier.padding(vertical = 26.dp), Arrangement.spacedBy(10.dp)) {
                ActionButton("Clear", quiet = true) { change(Query(text = query.text)) }
                ActionButton("Show ${files(count)}", Modifier.weight(1f), onClick = close)
            }
        }
    }
}

@Composable
fun SavedScreen(library: Library, catalog: Catalog, browse: () -> Unit, random: () -> Unit, open: (String) -> Unit) {
    val saved = library.saved.mapNotNull(catalog::byLink)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Text("Saved", Modifier.padding(horizontal = 20.dp, vertical = 14.dp), color = palette.ink, style = Type.screen) }
        if (saved.isEmpty()) item {
            val p = palette
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Emblem(Icons.Save, p.ink, p.ground)
                Text("Nothing saved yet", Modifier.padding(top = 24.dp), color = p.ink, style = Type.section)
                Text("Tap the bookmark on any file to keep it here.", Modifier.padding(top = 8.dp, bottom = 32.dp), color = p.dim, style = Type.label, textAlign = TextAlign.Center)
                ActionButton("Browse files", Modifier.fillMaxWidth(), onClick = browse)
                ActionButton("Open a random one", Modifier.fillMaxWidth().padding(top = 8.dp), quiet = true, onClick = random)
            }
        }
        items(saved, key = { it.link }) { e -> FileRow(e, read = e.link in library.read) { open(e.link) } }
    }
}
