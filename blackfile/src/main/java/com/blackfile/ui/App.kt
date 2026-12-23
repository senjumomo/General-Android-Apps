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
import androidx.compose.runtime.CompositionLocalProvider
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
    /** A card in the deck it was opened from. [seed] fixes the order of shuffled decks. */
    data class File(val link: String, val deck: Deck = Deck.Number, val seed: Long = 0) : Screen
    data class Detail(val link: String, val part: Part) : Screen
    data class Links(val link: String) : Screen
}

/** Screens reached by following something, rather than by a tab. */
private val Screen.deep get() = this is Screen.File || this is Screen.Links || this is Screen.Detail

private fun encode(s: Screen) = when (s) {
    Screen.Home -> "home"; Screen.Browse -> "browse"; Screen.Saved -> "saved"; Screen.Settings -> "settings"
    is Screen.File -> "file/${s.deck}/${s.seed}/${s.link}"
    is Screen.Detail -> "part/${s.part}/${s.link}"
    is Screen.Links -> "links/${s.link}"
}

private fun decode(s: String): Screen = when (s) {
    "home" -> Screen.Home; "browse" -> Screen.Browse; "saved" -> Screen.Saved; "settings" -> Screen.Settings
    else -> {
        val f = s.split('/', limit = 4)
        when (f[0]) {
            "links" -> Screen.Links(s.removePrefix("links/"))
            "part" -> Screen.Detail(s.split('/', limit = 3)[2], Part.valueOf(f[1]))
            else -> Screen.File(f[3], Deck.valueOf(f[1]), f[2].toLong())
        }
    }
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

    fun open(link: String, deck: Deck = Deck.Number, seed: Long = 0) { stack = stack + Screen.File(link, deck, seed) }
    fun near(link: String) = open(link)
    fun tab(s: Screen) { stack = if (s == Screen.Home) listOf(Screen.Home) else listOf(Screen.Home, s) }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun browse(q: Query, focus: Boolean = false) { query = q; focusSearch = focus; tab(Screen.Browse) }

    val catalog = library.catalog
    if (catalog == null) {
        Box(Modifier.fillMaxSize().background(p.ground)) { if (!library.loading) SetupScreen(library) }
        return
    }

    BackHandler(stack.size > 1) { back() }

    CompositionLocalProvider(LocalKind provides library::kind) { Column(Modifier.fillMaxSize().background(p.ground)) {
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
                    Screen.Home -> HomeScreen(library, catalog, { link, deck, seed -> open(link, deck, seed) }, ::browse) { stack = stack + Screen.Settings }
                    Screen.Browse -> BrowseScreen(library, catalog, query, { query = it }, focusSearch, { focusSearch = false }) { open(it, Deck.Found) }
                    Screen.Saved -> SavedScreen(library, catalog) { open(it, Deck.Saved) }
                    Screen.Settings -> SettingsScreen(library, catalog, ::back)
                    is Screen.Links -> ConnectionsScreen(library, catalog, screen.link, ::back, ::near) { stack = stack + Screen.Links(it) }
                    is Screen.File -> CardScreen(
                        library, catalog, screen.link, { screen.deck.cards(screen.seed, library, catalog, query) }, ::back,
                        { link, part -> stack = stack + Screen.Detail(link, part) }, { stack = stack + Screen.Links(it) },
                    )
                    is Screen.Detail -> DetailScreen(library, catalog, screen.link, screen.part, ::back, ::near, { stack = stack + Screen.Detail(screen.link, Part.Article) }) {
                        browse(Query(tag = it, sort = Sort.Rating))
                    }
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
                    val seed = System.nanoTime()
                    catalog.shuffled(seed, library.showMature).firstOrNull()?.let { open(it.link, Deck.Random, seed) }
                }
                Tab("Saved", if (current == Screen.Saved) Icons.Saved else Icons.Save, current == Screen.Saved) { tab(Screen.Saved) }
            }
        }
    } }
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
