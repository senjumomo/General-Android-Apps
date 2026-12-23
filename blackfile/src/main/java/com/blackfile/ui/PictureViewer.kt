package com.blackfile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.blackfile.data.Block

/** Full-screen pictures: swipe between them, pinch or double-tap to zoom. */
@Composable
fun PictureViewer(pictures: List<Block.Image>, startUrl: String, close: () -> Unit) {
    // A cover can be missing from the article body; show it on its own first.
    val all = remember(pictures, startUrl) { if (pictures.any { it.url == startUrl }) pictures else listOf(Block.Image(startUrl, "")) + pictures }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(all.indexOfFirst { it.url == startUrl }.coerceAtLeast(0)) { all.size }
        var zoomed by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Color(0xFF050606))) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                Zoomable(all[page], pager.currentPage == page) { zoomed = it }
            }
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp)) {
                GlyphButton(Icons.Close, "Close", OnPhoto, onClick = close)
                if (all.size > 1) Text("${pager.currentPage + 1} of ${all.size}", Modifier.align(Alignment.Center), color = OnPhoto, style = Type.small)
            }
            val caption = all[pager.currentPage].caption
            if (caption.isNotEmpty() && !zoomed) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3050606)).navigationBarsPadding().padding(20.dp)) {
                Text(caption, color = OnPhoto, style = Type.label)
            }
        }
    }
}

@Composable
private fun Zoomable(image: Block.Image, current: Boolean, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(current) { if (!current) { scale = 1f; offset = Offset.Zero } }
    LaunchedEffect(scale > 1.01f, current) { if (current) onZoomed(scale > 1.01f) }

    fun PointerInputScope.zoomBy(factor: Float, about: Offset, pan: Offset) {
        val next = (scale * factor).coerceIn(1f, 6f)
        val centre = Offset(size.width / 2f, size.height / 2f)
        val moved = (offset - (about - centre)) * (next / scale) + (about - centre) + pan
        val maxX = size.width * (next - 1) / 2; val maxY = size.height * (next - 1) / 2
        scale = next
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
    }

    var ratio by remember { mutableStateOf<Float?>(null) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // One finger at rest scale belongs to the pager.
                        if (fingers > 1 || scale > 1.01f) {
                            val at = event.changes.filter { it.pressed }.takeIf { it.isNotEmpty() }
                                ?.let { l -> l.fold(Offset.Zero) { a, c -> a + c.position } / l.size.toFloat() }
                            if (at != null) zoomBy(event.calculateZoom(), at, event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { at -> if (scale > 1.01f) { scale = 1f; offset = Offset.Zero } else zoomBy(2.5f, at, Offset.Zero) }) }
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
        Alignment.Center,
    ) {
        AsyncImage(
            image.url, image.caption.ifEmpty { "Picture from the file" },
            ratio?.let { Modifier.aspectRatio(it).background(OnPhoto) } ?: Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit, onSuccess = { ratio = ratioOf(it) },
        )
    }
}
