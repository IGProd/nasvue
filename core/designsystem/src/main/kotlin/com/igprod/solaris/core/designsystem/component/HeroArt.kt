package com.igprod.solaris.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Width the hero pictures are painted for: the 360 dp phone screen of the references. */
private val DesignWidth = 360.dp

/**
 * A hero picture of an inner screen (Storage, Network, Tasks...): drawn [height] tall and 360 dp
 * wide from the start of the screen, so the object keeps its place next to the text the screen draws
 * over it on any width. Its edges melt into the page: top and bottom always, the end side when the
 * screen is wider than the picture.
 */
@Composable
fun HeroArt(
    @DrawableRes id: Int,
    height: Dp,
    modifier: Modifier = Modifier,
    top: Dp = 0.dp,
    fadeTop: Float = 0.14f,
    fadeBottom: Float = 0.2f,
) {
    Box(modifier.fillMaxWidth().height(height + top)) {
        Image(
            painter = painterResource(id),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .offset(y = top)
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(DesignWidth)
                .height(height)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            fadeTop to Color.Black,
                            1f - fadeBottom to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(
                        Brush.horizontalGradient(0.9f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
        )
    }
}
