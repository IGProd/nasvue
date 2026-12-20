package com.igprod.solaris.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igprod.solaris.core.designsystem.component.FlatGlassButton
import com.igprod.solaris.core.designsystem.component.LiquidButton
import com.igprod.solaris.core.designsystem.component.LocalBarRoom
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import com.igprod.solaris.core.designsystem.R as DesignR

private val TicketCorner = 26.dp
private val TicketNotch = 15.dp
private const val TEAR_MS = 560

private val TicketFill get() = Brush.verticalGradient(listOf(themed(Color(0xFFFFFFFF), Color(0xFF282B30)), themed(Color(0xFFFEF6F0), Color(0xFF23262A))))
private val StubFill get() = Brush.verticalGradient(listOf(themed(Color(0xFFFEF3EA), Color(0xFF25282C)), themed(Color(0xFFFCE9DE), Color(0xFF202327))))
private val TicketShadow get() = Shadow(radius = 24.dp, color = themed(Color(0xFFE2875F), Color.Black), offset = DpOffset(0.dp, 10.dp), alpha = 0.3f)

/**
 * Asks the owner to trust the NAS's certificate: a ticket in the middle of the screen over a warm
 * veil, its buttons right under it. The ticket names the certificate; its stub, past a perforation,
 * holds the fingerprint to compare with DSM's. Trust tears the stub off, then signs in; Cancel and
 * Back close it. The keyboard goes down while it shows.
 */
@Composable
internal fun CertificateTicket(prompt: CertificatePrompt, onTrust: () -> Unit, onCancel: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val appear = remember { Animatable(0f) }
    val tear = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var trusting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        keyboard?.hide()
        focus.clearFocus()
        appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 320f))
    }
    BackHandler(onBack = onCancel)
    val certificate = prompt.certificate
    val accent = if (prompt.changed) ProblemRed else SolarisColors.Ink
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(themed(Color(0x59613222), Color(0x99000000)))
            // The veil takes the touches meant for the page under it.
            .clickable(interactionSource = null, indication = null, onClick = {}),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .bottomClear(LocalBarRoom.current)
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val shown = appear.value
                        translationY = (1f - shown) * 70.dp.toPx()
                        scaleX = 0.94f + 0.06f * shown
                        scaleY = 0.94f + 0.06f * shown
                    },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .dropShadow(TicketTop, TicketShadow)
                        .clip(TicketTop)
                        .background(TicketFill)
                        .border(1.dp, frost(), TicketTop)
                        .padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize()) {
                            val glow = if (prompt.changed) Color(0xFFFF6B5E) else SolarisColors.OrangeGlow
                            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.34f), Color.Transparent)))
                        }
                        Image(
                            painterResource(if (prompt.changed) DesignR.drawable.sol_ic_warning else DesignR.drawable.sol_ic_security),
                            contentDescription = null,
                            modifier = Modifier.size(66.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(if (prompt.changed) R.string.onboarding_cert_changed_title else R.string.onboarding_cert_title),
                        style = Heading,
                        color = accent,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (prompt.changed) R.string.onboarding_cert_changed_body else R.string.onboarding_cert_body),
                        style = Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = SolarisColors.InkMuted,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    TicketLine(stringResource(R.string.onboarding_cert_issued_to), certificate.subject.commonName())
                    TicketLine(stringResource(R.string.onboarding_cert_issued_by), certificate.issuer.commonName())
                    TicketLine(
                        stringResource(R.string.onboarding_cert_valid_until),
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(certificate.validUntil)),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            // Torn from its start corner: it swings down, drops and fades.
                            val t = tear.value
                            transformOrigin = TransformOrigin(0f, 0f)
                            rotationZ = -9f * t
                            translationY = 90.dp.toPx() * t * t
                            translationX = 14.dp.toPx() * t
                            alpha = 1f - t
                        }
                        .dropShadow(TicketStub, TicketShadow)
                        .clip(TicketStub)
                        .background(StubFill)
                        .border(1.dp, frost(), TicketStub),
                ) {
                    Perforation()
                    Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 18.dp)) {
                        Text(stringResource(R.string.onboarding_cert_fingerprint), style = FieldLabel, color = SolarisColors.InkMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            certificate.sha256.fingerprint(),
                            style = Small.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp),
                            color = SolarisColors.Ink,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                LiquidButton(
                    stringResource(R.string.onboarding_trust),
                    onClick = {
                        if (!trusting) {
                            trusting = true
                            scope.launch {
                                tear.animateTo(1f, tween(TEAR_MS, easing = FastOutSlowInEasing))
                                onTrust()
                            }
                        }
                    },
                    textStyle = ButtonText,
                )
                Spacer(Modifier.height(12.dp))
                FlatGlassButton(stringResource(R.string.onboarding_cancel), onCancel, textStyle = ButtonText)
            }
        }
    }
}

@Composable
private fun TicketLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(label, style = FieldLabel, color = SolarisColors.InkMuted)
        Text(value, style = Body.copy(fontSize = 14.sp), color = SolarisColors.Ink)
    }
}

/** The dashed line the stub tears along, between the two notches. */
@Composable
private fun Perforation() {
    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        val notch = TicketNotch.toPx()
        drawLine(
            SolarisColors.Divider,
            Offset(notch + 4.dp.toPx(), size.height / 2f),
            Offset(size.width - notch - 4.dp.toPx(), size.height / 2f),
            strokeWidth = 1.6.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx())),
        )
    }
}

/** The ticket's main part: round top corners, and half a notch bitten out of each bottom corner. */
private object TicketTop : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { TicketCorner.toPx() }
        val n = with(density) { TicketNotch.toPx() }
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, r)
            arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            lineTo(w - r, 0f)
            arcTo(Rect(w - 2 * r, 0f, w, 2 * r), 270f, 90f, false)
            lineTo(w, h - n)
            arcTo(Rect(w - n, h - n, w + n, h + n), 270f, -90f, false)
            lineTo(n, h)
            arcTo(Rect(-n, h - n, n, h + n), 0f, -90f, false)
            close()
        }
        return Outline.Generic(path)
    }
}

/** The stub: the other halves of the notches at its top corners, round bottom corners. */
private object TicketStub : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { TicketCorner.toPx() }
        val n = with(density) { TicketNotch.toPx() }
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(n, 0f)
            lineTo(w - n, 0f)
            arcTo(Rect(w - n, -n, w + n, n), 180f, -90f, false)
            lineTo(w, h - r)
            arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
            lineTo(0f, n)
            arcTo(Rect(-n, -n, n, n), 90f, -90f, false)
            close()
        }
        return Outline.Generic(path)
    }
}
