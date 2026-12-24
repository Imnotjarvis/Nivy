package com.nivy.insights.a2ui

import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.utils.formatAlways
import kotlin.math.abs

private object BridgeProps {
    val label = A2uiProperty.string("label", required = true, description = "1 or 2 words, or a bucket's name")
    val value = A2uiProperty.string("value", required = true, description = "An amount, one placeholder")
    val tone = A2uiProperty.stringEnum(
        "tone",
        listOf("plain", "picked"),
        defaultValue = "plain",
        description = "picked: the change the answer is about, once at most",
    )
    val from = A2uiProperty.nestedObject("from", listOf(label, value), required = true, isAdditionalPropertiesAllowed = false)
    val to = A2uiProperty.nestedObject("to", listOf(label, value), required = true, isAdditionalPropertiesAllowed = false)
    val changes = A2uiProperty.nestedObjectList(
        "changes",
        listOf(label, value, tone),
        required = true,
        description = "Each what it added, below zero for what it took off; they come to the difference",
        minItems = 2,
        maxItems = 4,
        isAdditionalPropertiesAllowed = false,
    )
}

private class Step(val label: String, val from: Double, val to: Double, val picked: Boolean)

/**
 * What took an amount from what it was to what it is: a step for each change, each starting where the one
 * before it ended, to the whole difference at the end. The steps start at what it was, which it says, so that
 * a change that's small beside the whole can still be told apart.
 */
internal object BridgePart : Part(
    name = "Bridge",
    description = "What took an amount from what it was to what it is: a step for each change, up or down, to the " +
        "whole difference. For why something rose or fell; the changes not named go in one more, so that they add up.",
    properties = listOf(BridgeProps.from, BridgeProps.changes, BridgeProps.to),
) {
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean {
        val from = scene.amount(properties[BridgeProps.from]?.get(BridgeProps.value)) ?: return false
        val to = scene.amount(properties[BridgeProps.to]?.get(BridgeProps.value)) ?: return false
        val changes = properties[BridgeProps.changes].orEmpty().map { scene.amount(it[BridgeProps.value]) ?: return false }
        return addsUp(to - from, changes)
    }

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        if (!holds(properties, scene)) return
        val from = properties[BridgeProps.from] ?: return
        val to = properties[BridgeProps.to] ?: return
        val start = scene.value(from[BridgeProps.value]) ?: return
        val end = scene.amount(to[BridgeProps.value]) ?: return
        var level = 0.0
        val steps = properties[BridgeProps.changes].orEmpty().mapNotNull { change ->
            val value = scene.amount(change[BridgeProps.value]) ?: return@mapNotNull null
            // What didn't change is no step.
            if (addsUp(value, emptyList())) return@mapNotNull null
            Step(
                label = scene.words(change[BridgeProps.label]).orEmpty(),
                from = level,
                to = level + value,
                picked = change[BridgeProps.tone] == "picked",
            ).also { level += value }
        }
        val all = steps + Step(scene.words(to[BridgeProps.label]).orEmpty(), 0.0, end - start.value, picked = false)
        Column(modifier) {
            Steps(all, scene.currency)
            Spacer(Modifier.height(12.dp))
            ContextNote("Steps start at ${scene.words(from[BridgeProps.label])}'s ${start.written}")
        }
    }
}

@Composable
private fun Steps(steps: List<Step>, currency: String) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelSmall
    BoxWithConstraints {
        val slot = constraints.maxWidth / steps.size - with(LocalDensity.current) { 4.dp.roundToPx() }
        val fits = steps.all { step ->
            val written = step.written(currency)
            (step.label.split(' ') + written).all { word ->
                measurer.measure(word, style.copy(fontWeight = FontWeight.ExtraBold)).size.width <= slot
            }
        }
        // Larger text, or longer names: the same steps along rows, so that no name is broken.
        if (!fits) return@BoxWithConstraints StepRows(steps, currency)
        Column {
            Canvas(Modifier.fillMaxWidth().height(StepsHeight)) {
                val top = measurer.measure("0", style).size.height + 4.dp.toPx()
                val high = steps.maxOf { maxOf(it.from, it.to) }.coerceAtLeast(1.0)
                val low = steps.minOf { minOf(it.from, it.to) }.coerceAtMost(0.0)
                val room = size.height - top
                fun y(value: Double) = top + ((high - value) / (high - low)).toFloat() * room
                val slot = size.width / steps.size
                val bar = slot * BarShare
                steps.forEachIndexed { index, step ->
                    val left = index * slot + (slot - bar) / 2
                    val upper = y(maxOf(step.from, step.to))
                    val lower = y(minOf(step.from, step.to))
                    val last = index == steps.lastIndex
                    if (!last) {
                        // On to where the next one starts.
                        drawLine(Gray, Offset(left, y(step.to)), Offset(left + slot, y(step.to)), 1.dp.toPx())
                    }
                    drawRoundRect(
                        color = when {
                            step.picked -> Nivy
                            last -> ink
                            else -> Gray
                        },
                        topLeft = Offset(left, upper),
                        size = Size(bar, (lower - upper).coerceAtLeast(3.dp.toPx())),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                    val words = measurer.measure(
                        step.written(currency),
                        style.copy(color = ink, fontWeight = if (step.picked || last) FontWeight.ExtraBold else FontWeight.Normal),
                    )
                    drawText(words, topLeft = Offset(left + (bar - words.size.width) / 2, upper - words.size.height - 4.dp.toPx()))
                }
                drawLine(Gray, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.dp.toPx())
            }
            Spacer(Modifier.height(8.dp))
            Row {
                steps.forEachIndexed { index, step ->
                    Text(
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                        text = step.label,
                        textAlign = TextAlign.Center,
                        style = style.copy(
                            color = if (step.picked || index == steps.lastIndex) ink else Gray,
                            fontWeight = if (step.picked || index == steps.lastIndex) FontWeight.ExtraBold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }
    }
}

private fun Step.written(currency: String): String =
    (if (to >= from) "+" else "-") + abs(to - from).formatAlways(currency)

@Composable
private fun StepRows(steps: List<Step>, currency: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.bodyMedium.copy(color = ink)
    val high = steps.maxOf { maxOf(it.from, it.to) }.coerceAtLeast(1.0)
    val low = steps.minOf { minOf(it.from, it.to) }.coerceAtMost(0.0)
    Column(Modifier.padding(horizontal = 8.dp)) {
        steps.forEachIndexed { index, step ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            EndsLine(
                start = { Text(step.label, style = style.copy(fontWeight = FontWeight.Bold)) },
                end = { Text(step.written(currency), style = style) },
            )
            Spacer(Modifier.height(4.dp))
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                fun x(value: Double) = ((value - low) / (high - low)).toFloat() * size.width
                val wide = (x(maxOf(step.from, step.to)) - x(minOf(step.from, step.to))).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = when {
                        step.picked -> Nivy
                        index == steps.lastIndex -> ink
                        else -> Gray
                    },
                    topLeft = Offset(x(minOf(step.from, step.to)).coerceAtMost(size.width - wide), 0f),
                    size = Size(wide, size.height),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
    }
}

private val StepsHeight = 176.dp
private const val BarShare = 0.72f
