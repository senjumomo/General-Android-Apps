package com.blackfile.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blackfile.data.Entry
import com.blackfile.data.Facts
import com.blackfile.data.Run

/** The file in brief: what it is, how it is held, and the short values from its header. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FactsCard(entry: Entry, facts: Facts, open: Set<String>, reader: Reader, toggle: (String) -> Unit) {
    val p = palette
    val fields = remember(facts) {
        // The class is already in the header, unless the article words it differently.
        facts.fields.filterNot { (k, v) -> k.endsWith("class", true) && v.equals(entry.objectClass.label, true) } + ("Length" to "${facts.minutes} min read")
    }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 18.dp).fillMaxWidth().clip(CardShape).background(p.raised)) {
        FlowRow(Modifier.padding(18.dp), Arrangement.spacedBy(26.dp), Arrangement.spacedBy(12.dp)) {
            fields.forEach { (k, v) ->
                Column {
                    Text(k, color = p.dim, style = Type.small)
                    Text(v, color = p.ink, style = Type.label)
                }
            }
        }
        if (facts.description.isNotEmpty()) Brief("Description", facts.description, BRIEF_DESCRIPTION in open, reader) { toggle(BRIEF_DESCRIPTION) }
        if (facts.containment.isNotEmpty()) Brief("Containment", facts.containment, BRIEF_CONTAINMENT in open, reader) { toggle(BRIEF_CONTAINMENT) }
    }
}

private const val BRIEF_DESCRIPTION = "brief-description"
private const val BRIEF_CONTAINMENT = "brief-containment"

@Composable
private fun Brief(title: String, runs: List<Run>, open: Boolean, reader: Reader, toggle: () -> Unit) {
    val p = palette
    var cut by remember(runs, reader.scale) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    Column(Modifier.animateContentSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp)) {
        Text(title, Modifier.padding(bottom = 6.dp), color = p.ink, style = Type.section)
        // Closed, the paragraphs run together, so that the cut never lands on an empty line.
        val shown = remember(runs, open) { if (open) runs else runs.map { r -> r.copy(text = r.text.replace(Regex("\\s*\n\\s*"), " ")) } }
        RichText(shown, reader, maxLines = if (open) Int.MAX_VALUE else 5, onCut = { if (!open) cut = it })
        if (cut || open) {
            Row(
                Modifier.heightIn(min = 48.dp).clip(CardShape).clickable(role = Role.Button, onClick = toggle),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(if (open) "Show less" else "Show all", Modifier.padding(end = 16.dp), color = p.dim, style = Type.label) }
        } else Box(Modifier.height(12.dp))
    }
}
