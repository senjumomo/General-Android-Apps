package com.blackfile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blackfile.data.Library
import com.blackfile.data.ObjectClass
import com.blackfile.data.Query
import com.blackfile.data.Sort

sealed interface Screen {
    data object Home : Screen
    data object Browse : Screen
    data object Saved : Screen
    data object Settings : Screen
    data class File(val link: String) : Screen
    data class Links(val link: String) : Screen
}

/** Screens reached by following something, rather than by a tab. */
private val Screen.deep get() = this is Screen.File || this is Screen.Links

private fun encode(s: Screen) = when (s) {
    Screen.Home -> "home"; Screen.Browse -> "browse"; Screen.Saved -> "saved"; Screen.Settings -> "settings"
    is Screen.File -> "file/${s.link}"
    is Screen.Links -> "links/${s.link}"
}

private fun decode(s: String): Screen = when (s) {
    "home" -> Screen.Home; "browse" -> Screen.Browse; "saved" -> Screen.Saved; "settings" -> Screen.Settings
    else -> if (s.startsWith("links/")) Screen.Links(s.removePrefix("links/")) else Screen.File(s.removePrefix("file/"))
}

private val stackSaver = listSaver<List<Screen>, String>({ it.map(::encode) }, { it.map(::decode) })

private val querySaver = Saver<Query, List<String>>(
    { q -> listOf(q.text, q.classes.joinToString(",") { it.name }, q.series.orEmpty(), q.tag.orEmpty(), q.withImages.toString(), q.sort.name) },
    { s ->
        Query(s[0], s[1].split(',').filter { it.isNotEmpty() }.map { ObjectClass.valueOf(it) }.toSet(), s[2].ifEmpty { null }, s[3].ifEmpty { null }, s[4].toBoolean(), Sort.valueOf(s[5]))
    },
)

@Composable
fun BlackfileUi(library: Library, start: List<Screen> = listOf(Screen.Home), startQuery: Query = Query()) {
    var stack by rememberSaveable(stateSaver = stackSaver) { mutableStateOf(start) }
    var query by rememberSaveable(stateSaver = querySaver) { mutableStateOf(startQuery) }
    var focusSearch by rememberSaveable { mutableStateOf(false) }
    val states = rememberSaveableStateHolder()
    val p = palette

    fun open(link: String) { stack = stack + Screen.File(link) }
    fun tab(s: Screen) { stack = if (s == Screen.Home) listOf(Screen.Home) else listOf(Screen.Home, s) }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun browse(q: Query, focus: Boolean = false) { query = q; focusSearch = focus; tab(Screen.Browse) }

    val catalog = library.catalog
    if (catalog == null) {
        Box(Modifier.fillMaxSize().background(p.ground)) { if (!library.loading) SetupScreen(library) }
        return
    }

    BackHandler(stack.size > 1) { back() }

    Column(Modifier.fillMaxSize().background(p.ground)) {
        AnimatedContent(
            stack,
            Modifier.weight(1f),
            transitionSpec = {
                val deeper = targetState.last().deep && targetState.size > initialState.size
                val shallower = initialState.last().deep && targetState.size < initialState.size
                when {
                    deeper -> (slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                    shallower -> fadeIn(tween(220)) togetherWith (slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(160)))
                    else -> fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                }
            },
            contentKey = { it.size to it.last() },
            label = "screen",
        ) { shown ->
            val screen = shown.last()
            states.SaveableStateProvider("${shown.size}/${encode(screen)}") {
                when (screen) {
                    Screen.Home -> HomeScreen(library, catalog, ::open, ::browse) { stack = stack + Screen.Settings }
                    Screen.Browse -> BrowseScreen(library, catalog, query, { query = it }, focusSearch, { focusSearch = false }, ::open)
                    Screen.Saved -> SavedScreen(library, catalog, ::open)
                    Screen.Settings -> SettingsScreen(library, catalog, ::back)
                    is Screen.Links -> ConnectionsScreen(library, catalog, screen.link, ::back, ::open) { stack = stack + Screen.Links(it) }
                    is Screen.File -> FileScreen(library, catalog, screen.link, ::back, ::open, { stack = stack + Screen.Links(screen.link) }) { browse(Query(tag = it, sort = Sort.Rating)) }
                }
            }
        }
        val current = stack.last()
        if (!current.deep && current != Screen.Settings) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
            Row(Modifier.fillMaxWidth().background(p.ground).navigationBarsPadding(), Arrangement.SpaceEvenly) {
                Tab("Files", Icons.Files, current == Screen.Home) { tab(Screen.Home) }
                Tab("Browse", Icons.Search, current == Screen.Browse) { tab(Screen.Browse) }
                Tab("Random", Icons.Random, false) {
                    catalog.entries.filter { library.showMature || !it.mature }.randomOrNull()?.let { open(it.link) }
                }
                Tab("Saved", if (current == Screen.Saved) Icons.Saved else Icons.Save, current == Screen.Saved) { tab(Screen.Saved) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(label: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val c = if (on) palette.ink else palette.dim
    Column(
        Modifier.weight(1f).selectable(on, role = Role.Tab, onClick = onClick).padding(top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(icon, c)
        Text(label, Modifier.padding(top = 3.dp), color = c, style = Type.small)
    }
}
