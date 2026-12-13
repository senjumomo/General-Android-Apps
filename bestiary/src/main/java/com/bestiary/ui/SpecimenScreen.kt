package com.bestiary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bestiary.model.Entity
import com.bestiary.model.Reference
import com.bestiary.render.Specimen
import com.bestiary.render.drawSprite

@Composable
fun SpecimenScreen(e: Entity, time: () -> Float, onBack: () -> Unit, onScale: (Entity) -> Unit) {
    Box(Modifier.fillMaxSize().background(Void)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.92f)) {
                Specimen(e, time, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Void)))
                )
            }
            Column(
                Modifier
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CertaintyMeter(e.certainty)
                    Spacer(Modifier.width(10.dp))
                    Text(e.certainty.label.uppercase(), style = Type.overline.copy(color = e.certainty.color))
                    Text("  ·  ${e.kind.uppercase()}", style = Type.overline)
                }
                Text(e.name, style = Type.display, modifier = Modifier.padding(top = 10.dp))
                Text(e.hook, style = Type.italic.copy(color = Ink.copy(alpha = 0.85f)), modifier = Modifier.padding(top = 8.dp))

                Row(
                    Modifier
                        .padding(top = 24.dp)
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(22.dp))
                        .padding(16.dp)
                ) {
                    Stat("SIZE", e.size, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Stat("MASS", e.mass, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Stat("DISTANCE", e.distance, Modifier.weight(1f))
                }

                Section("IN HUMAN TERMS")
                e.humanTerms.forEachIndexed { i, line ->
                    Row(Modifier.padding(bottom = 14.dp)) {
                        Text(
                            "${i + 1}",
                            style = Type.title.copy(color = e.accent, fontStyle = FontStyle.Italic),
                            modifier = Modifier.width(28.dp),
                        )
                        Text(line, style = Type.body.copy(color = Ink.copy(alpha = 0.9f)))
                    }
                }

                Section("IF YOU WERE THERE")
                Text(e.ifYouWereThere, style = Type.italic.copy(fontSize = Type.title.fontSize.times(0.85f)))

                e.compare?.let { ref ->
                    Section("TO SCALE")
                    Comparison(e, ref, time)
                }

                Section("HOW WE KNOW")
                Text(e.howWeKnow, style = Type.body)
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(e.certainty.color, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text("${e.certainty.label}: ${e.certainty.blurb}", style = Type.small)
                }

                if (e.inScale) {
                    Row(
                        Modifier
                            .padding(top = 30.dp)
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(50), 0.07f)
                            .clickable { onScale(e) }
                            .padding(vertical = 16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Text("Find it in the scale dive  →", style = Type.label)
                    }
                }
            }
        }
        BackButton(onBack, Modifier.statusBarsPadding().padding(14.dp))
    }
}

@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp)
            .glass(CircleShape, 0.12f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val s = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Ink, Offset(size.width * 0.7f, 0f), Offset(size.width * 0.2f, size.height / 2), s.width, StrokeCap.Round)
            drawLine(Ink, Offset(size.width * 0.2f, size.height / 2), Offset(size.width * 0.7f, size.height), s.width, StrokeCap.Round)
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = Type.overline, modifier = Modifier.padding(top = 34.dp, bottom = 14.dp))
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = Type.overline)
        Text(value, style = Type.value, modifier = Modifier.padding(top = 6.dp))
    }
}

/** The entity beside something familiar, both drawn at true relative size. */
@Composable
private fun Comparison(e: Entity, ref: Reference, time: () -> Float) {
    val ratio = e.diameterM / ref.diameterM
    val bigger = ratio >= 1
    val refName = if (ref.name.startsWith("The ") || ref.name.startsWith("A ")) {
        ref.name.replaceFirstChar { it.lowercase() }
    } else ref.name
    val caption = when {
        ratio in 0.8..1.25 -> "${e.name} is about the size of $refName."
        bigger -> "${e.name} is about ${formatRatio(ratio)}× wider than $refName."
        else -> "${e.name} is about ${formatRatio(1 / ratio)}× smaller than $refName."
    }
    Column(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp), 0.03f)
            .padding(18.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val maxD = minOf(size.height * 0.92f, size.width * 0.5f)
            val eD = if (bigger) maxD else (maxD * ratio).toFloat()
            val rD = if (bigger) (maxD / ratio).toFloat() else maxD
            val base = size.height * 0.96f
            val gap = 18.dp.toPx()
            val total = eD + rD + gap
            val left = (size.width - total) / 2
            val eC = Offset(left + eD / 2, base - eD / 2)
            val rC = Offset(left + eD + gap + rD / 2, base - rD / 2)
            // The familiar thing: an outline (or a dashed orbit).
            val refR = rD / 2
            if (refR < 1.5f) {
                drawCircle(Ink, radius = 1.5.dp.toPx(), center = Offset(rC.x, base - 1.5.dp.toPx()))
            } else {
                drawCircle(
                    Ink.copy(alpha = 0.7f), radius = refR, center = rC,
                    style = Stroke(
                        1.2.dp.toPx(),
                        pathEffect = if (ref.isOrbit) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null,
                    ),
                )
                if (!ref.isOrbit) drawCircle(Ink.copy(alpha = 0.06f), radius = refR, center = rC)
            }
            val er = eD / 2
            if (er < 1.5f) {
                drawCircle(e.accent, radius = 1.5.dp.toPx(), center = Offset(eC.x, base - 1.5.dp.toPx()))
                drawCircle(e.accent.copy(alpha = 0.6f), radius = 7.dp.toPx(), center = Offset(eC.x, base - 1.5.dp.toPx()), style = Stroke(1.dp.toPx()))
            } else {
                drawSprite(e, eC, er, time())
            }
            drawLine(Ink.copy(alpha = 0.15f), Offset(0f, base + 1), Offset(size.width, base + 1), 1f)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text(e.name, style = Type.small.copy(color = e.accent), modifier = Modifier.weight(1f))
            Text(ref.name, style = Type.small, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        Text(caption, style = Type.body, modifier = Modifier.padding(top = 10.dp))
    }
}
