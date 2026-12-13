package com.bestiary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.bestiary.model.Bestiary
import com.bestiary.model.Certainty

sealed interface Screen {
    data object Home : Screen
    data class Specimen(val id: String) : Screen
    data class Scale(val focusId: String?) : Screen
}

/**
 * @param animated runs the shared animation clock; screenshot tests switch it off and
 * pin [startTime] so every frame is reproducible.
 */
@Composable
fun BestiaryApp(start: List<Screen> = listOf(Screen.Home), animated: Boolean = true, startTime: Float = 12f) {
    var stack by remember { mutableStateOf(start) }
    var filter by remember { mutableStateOf<Certainty?>(null) }
    val clock = remember { mutableFloatStateOf(startTime) }
    val grid = rememberLazyGridState()

    if (animated) {
        LaunchedEffect(Unit) {
            val t0 = withFrameNanos { it }
            while (true) withFrameNanos { clock.floatValue = startTime + (it - t0) / 1e9f }
        }
    }
    val time = { clock.floatValue }
    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }

    BackHandler(enabled = stack.size > 1) { pop() }

    AnimatedContent(
        targetState = stack,
        transitionSpec = {
            val forward = targetState.size >= initialState.size
            (fadeIn(tween(420, delayMillis = 60)) + scaleIn(tween(520, easing = FastOutSlowInEasing), initialScale = if (forward) 0.94f else 1.04f))
                .togetherWith(fadeOut(tween(260)) + scaleOut(tween(420), targetScale = if (forward) 1.04f else 0.94f))
        },
        contentKey = { it.last() },
        label = "nav",
    ) { s ->
        when (val top = s.last()) {
            Screen.Home -> HomeScreen(
                filter = filter,
                onFilter = { filter = it },
                onOpen = { push(Screen.Specimen(it.id)) },
                onScale = { push(Screen.Scale(null)) },
                time = time,
                gridState = grid,
            )
            is Screen.Specimen -> SpecimenScreen(
                e = Bestiary.byId(top.id),
                time = time,
                onBack = ::pop,
                onScale = { push(Screen.Scale(it.id)) },
            )
            is Screen.Scale -> ScaleScreen(
                focus = top.focusId?.let(Bestiary::byId),
                time = time,
                onBack = ::pop,
                onOpen = { push(Screen.Specimen(it.id)) },
            )
        }
    }
}
