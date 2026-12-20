package com.igprod.solaris.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igprod.solaris.core.designsystem.component.FlatGlassButton
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LiquidButton
import com.igprod.solaris.core.designsystem.component.LocalBarRoom
import com.igprod.solaris.core.designsystem.component.nasPicture
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.DsmEndpoint
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.model.NasLook
import com.igprod.solaris.core.designsystem.R as DesignR

/** Height of a saved NAS's row: its picture, name and address, and its two actions. */
private val SavedRowHeight = 88.dp

/**
 * The NAS saved on this phone. The one the app shows stands on the pedestal; each has a row, where
 * a tap shows it in the app, the pencil signs in to it again (to change its address, account or
 * password) and the bin removes it from the phone. The panel adds another: found on the network,
 * or by its address.
 */
@Composable
internal fun SavedNasPage(
    state: OnboardingState,
    onBack: () -> Unit,
    onShow: (SavedNas) -> Unit,
    onChange: (SavedNas) -> Unit,
    onRemove: (SavedNas) -> Unit,
    onFind: () -> Unit,
    onManual: () -> Unit,
) {
    val saved = state.saved
    val shown = saved.firstOrNull { it.id == state.shownId }
    ShapedPage(
        header = { StepHeader(stringResource(R.string.onboarding_saved_title), onBack) },
        orb = {
            // The orb adds a NAS by its address; the finder is the button below.
            CrestOrb(onClick = onManual) {
                Icon(
                    SolarisIcons.Plus,
                    contentDescription = stringResource(R.string.onboarding_saved_add),
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
        },
        hero = { room ->
            if (shown == null) {
                FloatingArt(DesignR.drawable.sol_ic_ddns, room)
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.onboarding_saved_none_title),
                    style = Heading,
                    color = SolarisColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.onboarding_saved_none_body),
                    style = Body,
                    color = SolarisColors.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            } else {
                // The pedestal takes what the hint and the rows leave.
                val rows = (SavedRowHeight + 10.dp) * saved.size
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val width = minOf(200.dp, maxWidth * 0.55f, (room - rows - 70.dp) / PEDESTAL_HEIGHT).coerceAtLeast(100.dp)
                    val orbits = minOf(width * 1.5f, maxWidth)
                    Box(contentAlignment = Alignment.Center) {
                        OrbitRings(Modifier.size(orbits, width * 0.9f))
                        NasOnPedestal(NasLook.of(shown.model, shown.bays), width)
                    }
                }
                Text(
                    stringResource(R.string.onboarding_saved_hint),
                    style = Body,
                    color = SolarisColors.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                )
                saved.forEachIndexed { i, nas ->
                    SavedRow(
                        nas = nas,
                        shown = nas.id == shown.id,
                        order = i,
                        onShow = { onShow(nas) },
                        onChange = { onChange(nas) },
                        onRemove = { onRemove(nas) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        },
        panel = {
            LiquidButton(stringResource(R.string.onboarding_saved_find), onFind, leading = { SearchGlyph() }, textStyle = ButtonText)
        },
    )
}

/** The name DSM gives the NAS, else its model, else its address. */
private val SavedNas.title: String get() = name.ifBlank { model.ifBlank { endpoint.host } }

/** The host, with the port when it is not DSM's usual one (5001 for HTTPS, 5000 for HTTP). */
private val SavedNas.address: String
    get() {
        val usual = if (endpoint.https) DsmEndpoint.DEFAULT_HTTPS_PORT else DsmEndpoint.DEFAULT_HTTP_PORT
        return if (endpoint.port == usual) endpoint.host else "${endpoint.host}:${endpoint.port}"
    }

@Composable
private fun SavedRow(nas: SavedNas, shown: Boolean, order: Int, onShow: () -> Unit, onChange: () -> Unit, onRemove: () -> Unit) {
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = appear,
        enter = fadeIn(tween(380, delayMillis = 90 * order)) + slideInVertically(tween(380, delayMillis = 90 * order)) { it / 3 },
    ) {
        GlassSurface(
            Modifier
                .fillMaxWidth()
                .height(SavedRowHeight)
                .clickable(
                    onClickLabel = stringResource(R.string.onboarding_saved_show, nas.title),
                    role = Role.Button,
                    onClick = onShow,
                ),
            fill = if (shown) GlassDefaults.InnerFill else GlassDefaults.PaleFill,
        ) {
            Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    if (shown) {
                        Canvas(Modifier.matchParentSize()) {
                            drawCircle(Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.32f), Color.Transparent)))
                        }
                    }
                    Image(
                        painterResource(nasPicture(NasLook.of(nas.model, nas.bays))),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            nas.title,
                            style = Heading.copy(fontSize = 17.sp),
                            color = SolarisColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (shown) {
                            Spacer(Modifier.width(6.dp))
                            ActivePill()
                        }
                    }
                    Text(
                        if (nas.model.isBlank()) nas.account else stringResource(R.string.onboarding_saved_line, nas.model, nas.account),
                        style = Small.copy(fontSize = 13.sp),
                        color = SolarisColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        nas.address,
                        style = Small.copy(fontSize = 12.sp),
                        color = SolarisColors.InkFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RowAction(SolarisIcons.Pencil, stringResource(R.string.onboarding_saved_change, nas.title), onChange)
                RowAction(SolarisIcons.Trash, stringResource(R.string.onboarding_saved_remove, nas.title), onRemove)
            }
        }
    }
}

/** "Active" with a green dot: the NAS the app shows. */
@Composable
private fun ActivePill() {
    Row(
        Modifier
            .clip(CircleShape)
            .background(SolarisColors.Healthy.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(SolarisColors.HealthyDotDark))
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(R.string.onboarding_saved_active),
            style = Small.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
            color = SolarisColors.Healthy,
            maxLines = 1,
        )
    }
}

/** One of a row's actions: a glyph in a 44 dp round target. */
@Composable
private fun RowAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = SolarisColors.InkMuted, modifier = Modifier.size(19.dp))
    }
}

/**
 * Asks before the phone forgets a saved NAS: a card in the middle of the screen over a warm veil,
 * saying what goes and that the NAS itself keeps everything. A tap on the veil, Back or Cancel
 * keeps it. The keyboard goes down while it shows.
 */
@Composable
internal fun RemoveCard(nas: SavedNas, onRemove: () -> Unit, onKeep: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        keyboard?.hide()
        focus.clearFocus()
        appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 320f))
    }
    BackHandler(onBack = onKeep)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(themed(Color(0x59613222), Color(0x99000000)))
            .clickable(interactionSource = null, indication = null, onClick = onKeep),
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
            GlassSurface(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val shownPart = appear.value
                        translationY = (1f - shownPart) * 60.dp.toPx()
                        scaleX = 0.94f + 0.06f * shownPart
                        scaleY = 0.94f + 0.06f * shownPart
                    }
                    // Taps on the card stay on it.
                    .clickable(interactionSource = null, indication = null, onClick = {}),
                fill = GlassDefaults.PaleFill,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize()) {
                            drawCircle(Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.3f), Color.Transparent)))
                        }
                        Image(
                            painterResource(nasPicture(NasLook.of(nas.model, nas.bays))),
                            contentDescription = null,
                            modifier = Modifier.size(78.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.onboarding_remove_title, nas.title),
                        style = Heading,
                        color = SolarisColors.Ink,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(R.string.onboarding_remove_body),
                        style = Body,
                        color = SolarisColors.InkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Spacer(Modifier.height(20.dp))
                    LiquidButton(stringResource(R.string.onboarding_remove), onRemove, textStyle = ButtonText)
                    Spacer(Modifier.height(12.dp))
                    FlatGlassButton(stringResource(R.string.onboarding_cancel), onKeep, textStyle = ButtonText)
                }
            }
        }
    }
}
