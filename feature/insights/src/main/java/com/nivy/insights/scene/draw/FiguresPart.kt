package com.nivy.insights.scene.draw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.wallet.ui.component.widestWord

/**
 * One figure, big, or two or three side by side, each with its label over it and a grey note under it; one under
 * the other where a figure or a word doesn't fit its column, as neither is ever broken.
 */
@Composable
internal fun FiguresPart(figures: Figures, currency: String) {
    val type = MaterialTheme.typography
    val style = if (figures.items.size == 1) type.headlineMedium else type.titleLarge
    val label = type.labelMedium.copy(color = Gray)
    val note = label.copy(fontWeight = FontWeight.Normal)
    val gap = with(LocalDensity.current) { Apart.roundToPx() }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.padding(horizontal = 8.dp)) {
        val columns = figures.items.size
        val column = (constraints.maxWidth - gap * (columns - 1)) / columns
        val beside = remember(figures, currency, column, style, label) {
            columns > 1 && figures.items.all { item ->
                maxOf(
                    // An amount's code is kept on its line, as if the two were a word.
                    measurer.widestWord(item.value.inFull(currency), style),
                    measurer.widestWord(item.label, label),
                    measurer.widestWord(item.note.orEmpty(), note),
                ) <= column
            }
        }
        if (beside) {
            // The labels as many lines as the longest of them, so that the figures are level.
            val lines = remember(figures, column, label) {
                val room = Constraints(maxWidth = column)
                figures.items.maxOf { measurer.measure(it.label, label, constraints = room).lineCount }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Apart)) {
                figures.items.forEach { FigureColumn(it, style, Modifier.weight(1f), labelLines = lines) }
            }
        } else {
            val fitting = fittingStyle(figures.items.map { it.value.inFull(currency) }, constraints.maxWidth, style)
            Column(verticalArrangement = Arrangement.spacedBy(Apart)) {
                figures.items.forEach { FigureColumn(it, fitting) }
            }
        }
    }
}

// Read as one: its label, the figure and its note.
@Composable
private fun FigureColumn(
    item: Figures.Item,
    style: TextStyle,
    modifier: Modifier = Modifier,
    labelLines: Int = 1,
) {
    val label = MaterialTheme.typography.labelMedium.copy(color = Gray)
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(item.label, minLines = labelLines, style = label)
        BigFigure(item.value.written, style)
        item.note?.let { Text(it, style = label.copy(fontWeight = FontWeight.Normal)) }
    }
}

// How far figures are from each other, beside or under.
private val Apart = 16.dp
