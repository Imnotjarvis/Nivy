package com.nivy.wallet.ui.theme.modal

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.PillShape
import java.util.UUID

@Composable
fun BoxWithConstraintsScope.ProgressModal(
    title: String,
    description: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    NivyModal(
        modifier = modifier,
        id = remember { UUID.randomUUID() },
        visible = visible,
        dismiss = {},
        primaryAction = {},
        closable = false,
    ) {
        Spacer(Modifier.height(32.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = title,
            // A wait, in the text's color: red means over or below zero.
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.height(24.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = description,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        )

        Spacer(Modifier.height(24.dp))

        WaitBar(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        )

        Spacer(Modifier.height(48.dp))
    }
}

/*
 * A wait with no end known: a third of the track, in the accent, as progress is a state, runs along
 * it again and again. It starts partway along, so it shows from the first frame.
 */
@Composable
private fun WaitBar(modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val bar = Nivy
    // Read while drawing: the run doesn't recompose the bar.
    val phase by rememberInfiniteTransition(label = "wait").animateFloat(
        initialValue = WaitStart,
        targetValue = WaitStart + 1f,
        animationSpec = infiniteRepeatable(tween(WaitMillis, easing = LinearEasing)),
        label = "wait",
    )
    Canvas(
        modifier = modifier
            .height(8.dp)
            .clip(PillShape)
    ) {
        drawRect(track)
        val length = size.width / 3
        // From just before the track's start to just past its end, so it comes in and goes out.
        val x = (phase % 1f) * (size.width + length) - length
        drawRect(bar, topLeft = Offset(x, 0f), size = Size(length, size.height))
    }
}

// Where along its run the bar starts, as a share of it, and how long a run takes.
private const val WaitStart = 0.4f
private const val WaitMillis = 1_400
