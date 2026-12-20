package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.igprod.solaris.core.designsystem.theme.SolarisColors

/** The blush-to-peach page behind every Solaris screen; at night, graphite with an ember glow at the top. */
@Composable
fun SolarisBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(SolarisColors.PageTop, SolarisColors.PageMiddle, SolarisColors.PageBottom),
                ),
            )
            .then(if (SolarisColors.Dark) Modifier.drawBehind { drawEmber() } else Modifier),
        content = content,
    )
}

/** The brand's orange, a faint glow from the top end of the page, so the night ground stays warm. */
internal fun DrawScope.drawEmber() {
    val centre = Offset(size.width * 0.85f, 0f)
    drawRect(
        Brush.radialGradient(
            0f to Color(0xFFFF6B1A).copy(alpha = 0.10f),
            1f to Color.Transparent,
            center = centre,
            radius = size.width * 0.95f,
        ),
    )
}
