package com.igprod.solaris.feature.onboarding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.model.NasLook

/**
 * Shown while the phone signs in, after Sign in, Trust or Verify: the page fades out and a glass card
 * says what is happening, instead of the form coming back under a busy button.
 */
@Composable
internal fun Connecting(form: SignInForm, otp: Boolean) {
    Box(
        Modifier
            .fillMaxSize()
            // Taps wait for the answer.
            .clickable(interactionSource = null, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 380.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 26.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                NasOnPedestal(form.model.takeIf { it.isNotBlank() }?.let { NasLook.of(it) }, width = 150.dp)
                Spacer(Modifier.height(18.dp))
                Spinner()
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(if (otp) R.string.onboarding_checking_code else R.string.onboarding_signing_in),
                    style = Heading,
                    color = SolarisColors.Ink,
                    textAlign = TextAlign.Center,
                )
                // The demo fills no form: its card names no address rather than a lone ":5001".
                val host = form.host.trim()
                val name = form.nasName.ifBlank { if (host.isEmpty()) "" else "$host:${form.port}" }
                if (name.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(name, style = Body, color = SolarisColors.InkMuted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** An orange arc turning once a second. */
@Composable
private fun Spinner(modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1_000, easing = LinearEasing)),
        label = "spinnerTurn",
    )
    Canvas(modifier.size(34.dp)) {
        val stroke = 3.5.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawCircle(SolarisColors.Orange.copy(alpha = 0.14f), radius = size.minDimension / 2 - inset, style = Stroke(stroke))
        rotate(turn) {
            drawArc(
                brush = Brush.sweepGradient(listOf(Color.Transparent, SolarisColors.Orange)),
                startAngle = 0f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}
