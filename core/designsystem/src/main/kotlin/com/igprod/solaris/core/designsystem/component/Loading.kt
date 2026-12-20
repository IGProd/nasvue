package com.igprod.solaris.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors

/**
 * What a page shows while its very first answer is on the way (pages open at once, no "Reading…"
 * message): quiet cards in the shape of its rows. Pages show the phone's copy instead whenever it has one.
 * [description] is what TalkBack reads.
 */
@Composable
fun LoadingRows(description: String, modifier: Modifier = Modifier, rows: Int = 4) {
    val alpha by rememberSkeletonPulse()
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(rows) { index ->
            GlassCard(Modifier.graphicsLayer { this.alpha = alpha }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Bar(if (index % 2 == 0) 0.55f else 0.42f, 12)
                    Bar(if (index % 2 == 0) 0.82f else 0.7f, 10)
                }
            }
        }
    }
}

/**
 * Work on its way whose length nobody knows (an action on an item, a file being written, a step of an install): a
 * quiet bar pulsing like the skeletons of [LoadingRows], where a moving bar was (every call shows a
 * skeleton). A button whose action waits for DSM shows [SkeletonButton] instead.
 */
@Composable
fun SkeletonLine(modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val alpha by rememberSkeletonPulse()
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(height / 2))
            .background(SolarisColors.InkMuted.copy(alpha = 0.22f)),
    )
}

/** A button whose action waits for DSM's answer (a save, say): the button's own pill, pulsing as the skeletons do. */
@Composable
fun SkeletonButton(modifier: Modifier = Modifier) {
    val alpha by rememberSkeletonPulse()
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(SolarisColors.Orange.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Bar(0.32f, 12)
    }
}

/** The beat every skeleton of the app pulses to: its opacity, from 0.45 to 0.9 and back. */
@Composable
private fun rememberSkeletonPulse(): State<Float> =
    rememberInfiniteTransition(label = "skeleton").animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse), label = "alpha")

@Composable
private fun Bar(width: Float, height: Int) {
    Box(
        Modifier
            .fillMaxWidth(width)
            .height(height.dp)
            .clip(RoundedCornerShape((height / 2).dp))
            .background(SolarisColors.InkMuted.copy(alpha = 0.22f)),
    )
}

private const val PULSE_MS = 900
