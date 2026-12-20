package com.igprod.solaris.feature.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.FlatGlassButton
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LiquidButton
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.SolarisSwitch
import com.igprod.solaris.core.designsystem.component.SolarisTopBar
import com.igprod.solaris.core.designsystem.component.nasPicture
import com.igprod.solaris.core.designsystem.component.sensitiveData
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.InterDisplayFamily
import com.igprod.solaris.core.designsystem.theme.InterFamily
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.FoundNas
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.NasLook
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.rememberProGate

/** Android 17 (API 37): reaching devices on the home network needs this runtime permission. */
private const val LOCAL_NETWORK_SDK = 37
// Asked for only from LOCAL_NETWORK_SDK: older Android versions never see this name.
@SuppressLint("InlinedApi")
private const val LOCAL_NETWORK = Manifest.permission.ACCESS_LOCAL_NETWORK

internal val Title = TextStyle(fontFamily = InterDisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp)
internal val Heading = TextStyle(fontFamily = InterDisplayFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 25.sp)
internal val Body = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp)
internal val Small = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 17.sp)
internal val FieldLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
private val FieldText = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
internal val ButtonText = TextStyle(fontFamily = InterDisplayFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
private val FieldShape = RoundedCornerShape(16.dp)

/** Height the 2-step page's text and code field take under its art. */
private val OtpFormHeight = 200.dp

/** Under this much room, a page's art gives way to its form (the art is at least 84 dp, 110 with its glow). */
private val MinArtRoom = 110.dp
internal val ProblemRed get() = themed(Color(0xFFD0261C), Color(0xFFFF6257))

/** Phone layouts are 360 dp designs: on wider screens the steps keep this width, the scenery fills the rest. */
private val MaxStepWidth = 520.dp

/**
 * Onboarding, shown until a NAS is saved: welcome, NAS finder, sign-in and 2-step code. With
 * [onClose] it also serves the dashboard: [start] [Step.Accounts] lists the saved NAS, [start]
 * [Step.SignIn] signs in again to the saved NAS [editing], its fields filled in.
 */
@Composable
fun OnboardingRoute(
    modifier: Modifier = Modifier,
    start: Step = Step.Welcome,
    editing: String? = null,
    onClose: (() -> Unit)? = null,
    viewModel: OnboardingViewModel = viewModel(
        key = "onboarding-$start",
        factory = OnboardingViewModel.factory(NasRepository.get(LocalContext.current), start, editing),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) pending?.invoke()
        pending = null
    }
    val withLocalNetwork: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK || context.checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pending = action
            launcher.launch(LOCAL_NETWORK)
        }
    }
    val back = { if (!viewModel.back()) onClose?.invoke() }
    // The first NAS is free; a second one, and a switch between them, are Nasvue Pro (docs/PRO.md). The demo NAS never
    // counts, and the Pro it opens stays in it: this gate ignores it, or the demo would add a second NAS for free.
    val proGate = rememberProGate(inDemo = false)
    val real = state.saved.filterNot { it.endpoint.isDemo }
    val another: (() -> Unit) -> Unit = { action -> if (real.isEmpty()) action() else proGate(action) }
    // Every sign-in that would keep a second NAS asks for Pro, whatever led to it: a new NAS, or the demo changed into one.
    val secondNas: (() -> Unit) -> Unit = { action -> if (viewModel.addsSecondNas()) proGate(action) else action() }
    // First onboarding: the saved NAS switches the app to the dashboard. Over the dashboard: close.
    LaunchedEffect(state.done, state.switched) { if (state.done || state.switched) onClose?.invoke() }
    BackHandler(enabled = state.step != start || onClose != null, onBack = back)

    // While the phone signs in, a card says so instead of the form (a successful sign-in leaves the
    // onboarding, so the card stays until then).
    val connecting = (state.busy || state.done) && state.certificate == null
    // The certificate ticket, that card and the question before a NAS is removed stand alone over the
    // scenery: the page under them fades out, so its fields and buttons never show through their glass.
    val alone = state.certificate != null || connecting || state.removing != null
    val pageAlpha by animateFloatAsState(if (alone) 0f else 1f, tween(220), label = "pageUnder")
    val intro = rememberPagerState { IntroSlides.size }
    // Middle of the welcome's hero, where the intro videos put their subject; null until laid out.
    var introCentre by remember { mutableStateOf<Float?>(null) }
    Box(modifier.fillMaxSize()) {
        Backdrop(state.step)
        IntroBackdrop(visible = state.step == Step.Welcome, page = intro.currentPage, centreY = introCentre)
        DriftingLights()
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = MaxStepWidth)
                .fillMaxSize()
                .graphicsLayer { alpha = pageAlpha },
        ) {
            AnimatedContent(
                targetState = state.step,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                label = "onboardingStep",
            ) { step ->
                when (step) {
                    Step.Welcome -> Welcome(
                        permissionDenied = permissionDenied,
                        problem = state.problem,
                        intro = intro,
                        onHeroPlaced = { introCentre = it },
                        onFind = { withLocalNetwork(viewModel::findNas) },
                        onManual = viewModel::enterManually,
                        onDemo = viewModel::tryDemo,
                    )
                    Step.Accounts -> SavedNasPage(
                        state = state,
                        onBack = back,
                        onShow = { nas ->
                            when {
                                nas.id == state.shownId -> onClose?.invoke()
                                // From the demo to the one NAS saved is free, as adding it was.
                                real.size == 1 && !nas.endpoint.isDemo -> viewModel.show(nas)
                                else -> proGate { viewModel.show(nas) }
                            }
                        },
                        onChange = viewModel::change,
                        onRemove = viewModel::askRemove,
                        onFind = { another { withLocalNetwork(viewModel::findNas) } },
                        onManual = { another(viewModel::enterManually) },
                    )
                    Step.Finder -> Finder(
                        state = state,
                        onBack = back,
                        onPick = viewModel::pick,
                        onSearch = { withLocalNetwork(viewModel::findNas) },
                        onManual = viewModel::enterManually,
                    )
                    Step.SignIn -> SignIn(
                        state = state,
                        permissionDenied = permissionDenied,
                        onBack = back,
                        onEdit = viewModel::edit,
                        onHttps = viewModel::setHttps,
                        onSignIn = { secondNas { withLocalNetwork(viewModel::signIn) } },
                    )
                    Step.Otp -> Otp(state = state, onBack = back, onEdit = viewModel::edit, onVerify = { secondNas(viewModel::signIn) })
                }
            }
        }
        AnimatedVisibility(visible = connecting, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            Connecting(state.form, otp = state.step == Step.Otp)
        }
        state.certificate?.let { CertificateTicket(it, onTrust = viewModel::trustCertificate, onCancel = viewModel::dismissCertificate) }
        state.removing?.let { RemoveCard(it, onRemove = viewModel::remove, onKeep = viewModel::keep) }
    }
}

/** The sunrise scene over the whole screen; behind the forms a light veil keeps the text calm. */
@Composable
private fun Backdrop(step: Step) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SolarisColors.PageTop, SolarisColors.PageBottom))))
    Image(
        painter = painterResource(DesignR.drawable.sol_onboarding_backdrop),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.TopCenter,
        modifier = Modifier.fillMaxSize(),
    )
    val veil by animateFloatAsState(if (step == Step.Welcome || step == Step.Accounts || step == Step.Finder) 0f else 0.3f, tween(400), label = "veil")
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(SolarisColors.PageTop.copy(alpha = veil), SolarisColors.PageBottom.copy(alpha = (veil + 0.2f).coerceAtMost(0.8f))),
                ),
            ),
    )
}

@Composable
private fun BrandHeader() {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(DesignR.drawable.sol_logo_mark), contentDescription = null, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.onboarding_brand), style = SolarisType.HeroTitle, color = SolarisColors.Ink)
    }
}

@Composable
internal fun StepHeader(title: String, onBack: () -> Unit) {
    Column {
        Spacer(Modifier.height(15.5.dp))
        SolarisTopBar(title = title, onBack = onBack)
    }
}

/** The first page: an intro of four videos behind the page, its words in the panel, and the ways in. */
@Composable
private fun Welcome(
    permissionDenied: Boolean,
    problem: Problem?,
    intro: PagerState,
    onHeroPlaced: (centreY: Float) -> Unit,
    onFind: () -> Unit,
    onManual: () -> Unit,
    onDemo: () -> Unit,
) {
    val swipes = remember { MutableInteractionSource() }
    ShapedPage(
        header = { BrandHeader() },
        orb = {
            CrestOrb {
                Image(rememberVectorPainter(SolarisIcons.Layers), contentDescription = null, modifier = Modifier.size(27.dp, 29.dp))
            }
        },
        hero = { room -> IntroPager(intro, swipes, room, onHeroPlaced) },
        panel = {
            IntroSwipes(intro, swipes) {
                IntroDots(intro)
                Spacer(Modifier.height(14.dp))
                IntroWords(intro)
            }
            if (permissionDenied) PermissionNote()
            Spacer(Modifier.height(20.dp))
            LiquidButton(stringResource(R.string.onboarding_find), onFind, leading = { SearchGlyph() }, textStyle = ButtonText)
            Spacer(Modifier.height(12.dp))
            FlatGlassButton(
                stringResource(R.string.onboarding_manual),
                onManual,
                leading = { ButtonPicture(DesignR.drawable.sol_ic_ddns) },
                textStyle = ButtonText,
            )
            Text(
                stringResource(R.string.onboarding_demo),
                style = ButtonText,
                color = SolarisColors.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clickable(role = Role.Button, onClick = onDemo)
                    .padding(vertical = 10.dp),
            )
            // Only the demo signs in from here: without this its failure (a Keystore that fails, for one) shows nothing.
            problem?.let { ProblemText(it, Modifier.fillMaxWidth(), TextAlign.Center) }
            Text(
                stringResource(R.string.onboarding_disclaimer),
                style = Small,
                color = SolarisColors.InkFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            )
        },
    )
}

/** Height of [NasOnPedestal] (with the NAS on it) for each dp of its width, near enough. */
internal const val PEDESTAL_HEIGHT = 0.84f

private val FoundRowHeight = 88.dp

@Composable
private fun Finder(state: OnboardingState, onBack: () -> Unit, onPick: (FoundNas) -> Unit, onSearch: () -> Unit, onManual: () -> Unit) {
    val found = state.found.orEmpty()
    val noneFound = !state.scanning && found.isEmpty()
    ShapedPage(
        header = { StepHeader(stringResource(R.string.onboarding_finder_title), onBack) },
        orb = {
            CrestOrb {
                Icon(SolarisIcons.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(25.dp))
            }
        },
        hero = { room ->
            // The radar takes what the title, the hint and the results leave.
            val results = (FoundRowHeight + 10.dp) * found.size
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val target = minOf(maxWidth * 0.84f, 330.dp, room - 120.dp - results).coerceAtLeast(170.dp)
                val size by animateDpAsState(target, tween(500), label = "radarSize")
                Radar(state.scanning, found.firstOrNull()?.let { NasLook.of(it.model) }, size)
            }
            Spacer(Modifier.height(14.dp))
            val title = when {
                state.scanning -> null
                found.isNotEmpty() -> stringResource(R.string.onboarding_found_count, found.size)
                else -> stringResource(R.string.onboarding_none_title)
            }
            if (title == null) {
                ScanningTitle()
            } else {
                Text(title, style = Heading, color = SolarisColors.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Text(
                stringResource(
                    when {
                        state.scanning && state.viaVpn -> R.string.onboarding_scanning_hint_vpn
                        state.scanning -> R.string.onboarding_scanning_hint
                        found.isNotEmpty() -> R.string.onboarding_found_hint
                        state.viaVpn -> R.string.onboarding_none_body_vpn
                        else -> R.string.onboarding_none_body
                    },
                ),
                style = Body,
                color = SolarisColors.InkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            if (found.isNotEmpty()) Spacer(Modifier.height(16.dp))
            found.forEachIndexed { i, nas ->
                FoundRow(nas, viaVpn = nas.model.isEmpty(), order = i, onClick = { onPick(nas) })
                Spacer(Modifier.height(10.dp))
            }
        },
        panel = {
            val again = stringResource(R.string.onboarding_scan_again)
            val againPicture: @Composable () -> Unit = { ButtonPicture(DesignR.drawable.sol_ic_sync) }
            val manual = stringResource(R.string.onboarding_manual)
            val manualPicture: @Composable () -> Unit = { ButtonPicture(DesignR.drawable.sol_ic_ddns) }
            when {
                // Over a VPN a second search finds no more: the address is the way in.
                noneFound && state.viaVpn -> {
                    LiquidButton(manual, onManual, leading = manualPicture, textStyle = ButtonText)
                    Spacer(Modifier.height(12.dp))
                    FlatGlassButton(again, onSearch, leading = againPicture, textStyle = ButtonText)
                }
                else -> {
                    if (noneFound) {
                        LiquidButton(again, onSearch, leading = againPicture, textStyle = ButtonText)
                    } else {
                        FlatGlassButton(again, onSearch, leading = againPicture, textStyle = ButtonText)
                    }
                    Spacer(Modifier.height(12.dp))
                    FlatGlassButton(manual, onManual, leading = manualPicture, textStyle = ButtonText)
                }
            }
        },
    )
}

/** "Looking for your NAS" with dots that keep counting; hidden dots keep the line from moving. */
@Composable
private fun ScanningTitle() {
    val step by rememberInfiniteTransition(label = "dots").animateFloat(
        0f,
        4f,
        infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "dotStep",
    )
    val shown = step.toInt().coerceIn(0, 3)
    Text(
        buildAnnotatedString {
            append(stringResource(R.string.onboarding_scanning))
            append(".".repeat(shown))
            withStyle(SpanStyle(color = Color.Transparent)) { append(".".repeat(3 - shown)) }
        },
        style = Heading,
        color = SolarisColors.Ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A NAS the finder found. One found over a VPN has no name or model yet: its address says where it is. */
@Composable
private fun FoundRow(nas: FoundNas, viaVpn: Boolean, order: Int, onClick: () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = shown,
        enter = fadeIn(tween(380, delayMillis = 90 * order)) + slideInVertically(tween(380, delayMillis = 90 * order)) { it / 3 },
    ) {
        GlassSurface(
            Modifier
                .fillMaxWidth()
                .height(FoundRowHeight)
                .clickable(onClick = onClick, role = Role.Button),
            fill = GlassDefaults.PaleFill,
        ) {
            Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(nasPicture(NasLook.of(nas.model))), contentDescription = null, modifier = Modifier.size(64.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        nas.name.ifEmpty { nas.model.ifEmpty { stringResource(R.string.onboarding_found_vpn_title) } },
                        style = Heading.copy(fontSize = 18.sp),
                        color = SolarisColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (viaVpn) {
                            stringResource(R.string.onboarding_found_vpn, nas.host, nas.httpPort)
                        } else {
                            stringResource(R.string.onboarding_found_address, nas.model, nas.host, nas.httpPort)
                        },
                        style = Small.copy(fontSize = 13.5.sp),
                        color = SolarisColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RowChevron()
            }
        }
    }
}

/** Centre of sol_pedestal's top disc, where a NAS stands, as a share of the picture's height. */
private const val PEDESTAL_TOP = 0.40f

/** Transparent margin the NAS pictures keep around the object: 24 px of a 640 px long side. */
private const val ART_MARGIN = 24f / 640f

/** Room above the pedestal's top, as a share of its width: the tallest NAS fills it. */
private const val STAND = 0.62f

/** Height of sol_pedestal for each dp of its width. */
@Composable
private fun pedestalRatio(): Float {
    val size = painterResource(DesignR.drawable.sol_pedestal).intrinsicSize
    return if (size.isSpecified && size.width > 0f) size.height / size.width else 0.35f
}

/**
 * The glowing pedestal, [width] wide, with [look]'s NAS standing on it (an empty pedestal when null);
 * a new look fades in over the old one. A NAS is at most [STAND] of the width tall and 74 % of it
 * wide, so rack units lie flat on the top. [glow] dims the warm light around the pedestal.
 */
@Composable
internal fun NasOnPedestal(look: NasLook?, width: Dp, modifier: Modifier = Modifier, glow: Float = 1f) {
    val pedestalHeight = width * pedestalRatio()
    val stand = width * STAND
    Box(modifier.size(width, stand + pedestalHeight * (1f - PEDESTAL_TOP))) {
        Canvas(Modifier.matchParentSize()) {
            val centre = Offset(size.width / 2f, stand.toPx())
            val radius = size.width * 0.75f
            scale(scaleX = 1f, scaleY = 0.55f, pivot = centre) {
                drawCircle(
                    Brush.radialGradient(listOf(PedestalLight.copy(alpha = 0.55f * glow), PedestalLight.copy(alpha = 0f)), center = centre, radius = radius),
                    radius = radius,
                    center = centre,
                )
            }
        }
        Image(
            painterResource(DesignR.drawable.sol_pedestal),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.align(Alignment.BottomCenter).size(width, pedestalHeight),
        )
        Crossfade(targetState = look, animationSpec = tween(700), modifier = Modifier.matchParentSize(), label = "nasOnPedestal") { shown ->
            if (shown != null) {
                val picture = painterResource(nasPicture(shown))
                val art = picture.intrinsicSize.takeIf { it.isSpecified } ?: Size(640f, 640f)
                val margin = ART_MARGIN * maxOf(art.width, art.height)
                // dp per picture pixel: as tall as the room above the pedestal, or narrower for wide units.
                val dpPerPx = minOf(stand.value / (art.height - 2f * margin), width.value * 0.74f / (art.width - 2f * margin))
                Box(Modifier.fillMaxSize()) {
                    Image(
                        picture,
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = stand - ((art.height - margin) * dpPerPx).dp)
                            .size((art.width * dpPerPx).dp, (art.height * dpPerPx).dp),
                    )
                }
            }
        }
    }
}

private val PedestalLight = Color(0xFFFFD58A)

/** White search glyph at the start of the orange button. */
@Composable
internal fun SearchGlyph() {
    Icon(SolarisIcons.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
}

/** One of the app's 3D icons at the start of a glass button. */
@Composable
internal fun ButtonPicture(@DrawableRes picture: Int) {
    Image(painterResource(picture), contentDescription = null, modifier = Modifier.size(26.dp))
}

/** A 3D picture floating in warm light inside the orbits: the hero of the steps without a NAS to show. */
@Composable
internal fun FloatingArt(@DrawableRes picture: Int, room: Dp) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = minOf(150.dp, room * 0.78f).coerceAtLeast(84.dp)
        val bob by rememberInfiniteTransition(label = "float").animateFloat(
            -1f,
            1f,
            infiniteRepeatable(tween(2_600), RepeatMode.Reverse),
            label = "floatBob",
        )
        val orbits = minOf(size * 2f, maxWidth)
        Box(contentAlignment = Alignment.Center) {
            OrbitRings(Modifier.size(orbits, size * 1.1f))
            Canvas(Modifier.size(size * 1.3f)) {
                drawCircle(Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.3f), Color.Transparent)))
            }
            Image(painterResource(picture), contentDescription = null, modifier = Modifier.size(size).offset { IntOffset(0, (5 * bob).dp.roundToPx()) })
        }
    }
}

@Composable
private fun SignIn(
    state: OnboardingState,
    permissionDenied: Boolean,
    onBack: () -> Unit,
    onEdit: ((SignInForm) -> SignInForm) -> Unit,
    onHttps: (Boolean) -> Unit,
    onSignIn: () -> Unit,
) {
    val form = state.form
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val known = form.nasName.isNotEmpty() || form.model.isNotEmpty()
    ShapedPage(
        header = { StepHeader(stringResource(R.string.onboarding_sign_in_title), onBack) },
        orb = {
            CrestOrb {
                Icon(SolarisIcons.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp, 24.dp))
            }
        },
        hero = { room ->
            if (known) {
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val width = minOf(200.dp, maxWidth * 0.55f, (room - 56.dp) / PEDESTAL_HEIGHT).coerceAtLeast(110.dp)
                    val orbits = minOf(width * 1.5f, maxWidth)
                    Box(contentAlignment = Alignment.Center) {
                        OrbitRings(Modifier.size(orbits, width * 0.9f))
                        NasOnPedestal(NasLook.of(form.model), width)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(form.nasName.ifEmpty { form.model }, style = Heading, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (form.model.isNotEmpty() && form.nasName.isNotEmpty()) Text(form.model, style = Body, color = SolarisColors.InkMuted)
            } else {
                FloatingArt(DesignR.drawable.sol_ic_ddns, room)
            }
        },
        panel = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassField(
                        label = stringResource(R.string.onboarding_address),
                        value = form.host,
                        onValueChange = { v -> onEdit { it.copy(host = v) } },
                        clean = String::trim,
                        placeholder = stringResource(R.string.onboarding_address_hint),
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                        modifier = Modifier.weight(1f),
                    )
                    GlassField(
                        label = stringResource(R.string.onboarding_port),
                        value = form.port,
                        onValueChange = { v -> onEdit { it.copy(port = v) } },
                        clean = { v -> v.filter(Char::isDigit).take(5) },
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        modifier = Modifier.width(92.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.onboarding_https), style = FieldText.copy(fontSize = 15.sp), color = SolarisColors.Ink, modifier = Modifier.weight(1f))
                    SolarisSwitch(checked = form.https, onCheckedChange = onHttps)
                }
                if (!form.https) Text(stringResource(R.string.onboarding_http_warning), style = Small, color = SolarisColors.Timer)
                GlassField(
                    label = stringResource(R.string.onboarding_account),
                    value = form.account,
                    onValueChange = { v -> onEdit { it.copy(account = v) } },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                )
                GlassField(
                    label = stringResource(R.string.onboarding_password),
                    value = form.password,
                    onValueChange = { v -> onEdit { it.copy(password = v) } },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    onDone = onSignIn,
                    password = true,
                    reveal = showPassword,
                    trailing = {
                        Text(
                            stringResource(if (showPassword) R.string.onboarding_hide_password else R.string.onboarding_show_password),
                            style = Small.copy(fontWeight = FontWeight.Bold),
                            color = SolarisColors.Orange,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { showPassword = !showPassword }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    },
                )
            }
            state.problem?.let { ProblemText(it) }
            if (permissionDenied) PermissionNote()
            Spacer(Modifier.height(20.dp))
            LiquidButton(
                stringResource(if (state.busy) R.string.onboarding_signing_in else R.string.onboarding_sign_in),
                { if (!state.busy) onSignIn() },
                textStyle = ButtonText,
            )
            Text(
                stringResource(R.string.onboarding_admin_note),
                style = Small,
                color = SolarisColors.InkFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        },
    )
}

@Composable
private fun Otp(state: OnboardingState, onBack: () -> Unit, onEdit: ((SignInForm) -> SignInForm) -> Unit, onVerify: () -> Unit) {
    ShapedPage(
        header = { StepHeader(stringResource(R.string.onboarding_otp_title), onBack) },
        orb = {
            CrestOrb {
                Icon(SolarisIcons.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp, 25.dp))
            }
        },
        // The code field sits in the middle of the page and the button at the bottom; the art gives way
        // to them when the keyboard leaves too little room.
        hero = { room ->
            val artRoom = room - OtpFormHeight
            AnimatedVisibility(visible = artRoom >= MinArtRoom) {
                FloatingArt(DesignR.drawable.sol_ic_security, artRoom)
            }
            Text(
                stringResource(R.string.onboarding_otp_body),
                style = Body,
                color = SolarisColors.InkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Spacer(Modifier.height(18.dp))
            GlassField(
                label = stringResource(R.string.onboarding_otp_code),
                value = state.form.otp,
                onValueChange = { v -> onEdit { it.copy(otp = v) } },
                clean = { v -> v.filter(Char::isDigit).take(8) },
                // Number, not NumberPassword: a one-time code needs no hiding, and some phones (OnePlus,
                // Oppo) answer a password field with their own full-screen secure keyboard.
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                onDone = onVerify,
                textStyle = FieldText.copy(fontSize = 26.sp, letterSpacing = 8.sp, textAlign = TextAlign.Center),
                height = 64.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            state.problem?.let { ProblemText(it) }
        },
        panel = {
            LiquidButton(
                stringResource(if (state.busy) R.string.onboarding_signing_in else R.string.onboarding_verify),
                { if (!state.busy) onVerify() },
                textStyle = ButtonText,
            )
        },
    )
}

/**
 * A labelled single-line field. Typed text goes through [clean] (digits only, no spaces…) before the
 * field shows it, then to [onValueChange]; a [value] set from outside, such as the address of a NAS
 * picked in the finder, is written back into the field. A [password] field hides its text unless
 * [reveal].
 */
@Composable
private fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    clean: (String) -> String = { it },
    placeholder: String = "",
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: (() -> Unit)? = null,
    password: Boolean = false,
    reveal: Boolean = false,
    textStyle: TextStyle = FieldText,
    height: Dp = 52.dp,
    trailing: (@Composable () -> Unit)? = null,
) {
    val field = rememberTextFieldState(value)
    val current by rememberUpdatedState(value)
    val edit by rememberUpdatedState(onValueChange)
    val cleaning by rememberUpdatedState(clean)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { if (it != current) edit(it) }
    }
    LaunchedEffect(value) {
        if (field.text.toString() != value) field.setTextAndPlaceCursorAtEnd(value)
    }
    val input = remember {
        InputTransformation {
            val typed = asCharSequence().toString()
            val kept = cleaning(typed)
            if (kept != typed) replace(0, length, kept)
        }
    }
    val keyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } }
    val style = textStyle.copy(color = SolarisColors.Ink)
    val cursor = SolidColor(SolarisColors.Orange)
    val decorator = TextFieldDecorator { inner ->
        Row(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(FieldShape)
                .background(frost(0.78f))
                .border(1.dp, SolarisColors.Divider, FieldShape)
                .padding(start = 14.dp, end = if (trailing != null) 6.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (field.text.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        placeholder,
                        style = textStyle.copy(fontSize = 14.sp),
                        color = SolarisColors.InkFaint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
            trailing?.invoke()
        }
    }
    Column(modifier) {
        Text(label, style = FieldLabel, color = SolarisColors.InkMuted)
        Spacer(Modifier.height(6.dp))
        if (password) {
            BasicSecureTextField(
                state = field,
                modifier = Modifier.sensitiveData(field.text, masked = !reveal),
                inputTransformation = input,
                textStyle = style,
                keyboardOptions = keyboard,
                onKeyboardAction = keyboardAction,
                cursorBrush = cursor,
                decorator = decorator,
                textObfuscationMode = if (reveal) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            )
        } else {
            BasicTextField(
                state = field,
                inputTransformation = input,
                textStyle = style,
                keyboardOptions = keyboard,
                onKeyboardAction = keyboardAction,
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = cursor,
                decorator = decorator,
            )
        }
    }
}

@Composable
private fun ProblemText(problem: Problem, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(
        stringResource(problem.message()),
        style = Body.copy(fontSize = 14.sp),
        color = ProblemRed,
        textAlign = textAlign,
        modifier = modifier.padding(top = 14.dp),
    )
}

@Composable
private fun PermissionNote() {
    Text(stringResource(R.string.onboarding_permission_needed), style = Small, color = SolarisColors.Timer, modifier = Modifier.padding(top = 10.dp))
}

private fun Problem.message(): Int = when (this) {
    Problem.Unreachable -> R.string.onboarding_problem_unreachable
    Problem.NotDsm -> R.string.onboarding_problem_not_dsm
    Problem.WrongCredentials -> R.string.onboarding_problem_wrong_credentials
    Problem.AccountDisabled -> R.string.onboarding_problem_account_disabled
    Problem.NotAdmin -> R.string.onboarding_problem_not_admin
    Problem.OtpWrong -> R.string.onboarding_problem_otp_wrong
    Problem.OtpSetupRequired -> R.string.onboarding_problem_otp_setup
    Problem.IpBlocked -> R.string.onboarding_problem_ip_blocked
    Problem.PasswordExpired -> R.string.onboarding_problem_password_expired
    Problem.MissingFields -> R.string.onboarding_problem_missing
    Problem.Other -> R.string.onboarding_problem_other
}

/** "CN=MyNAS Local Services,O=Home,C=US" gives "MyNAS Local Services". */
internal fun String.commonName(): String =
    split(',').map(String::trim).firstOrNull { it.startsWith("CN=") }?.removePrefix("CN=") ?: this

/** "ab12cd…" in colon-separated upper-case pairs, two lines of 16 pairs. */
internal fun String.fingerprint(): String =
    uppercase().chunked(2).chunked(16).joinToString("\n") { it.joinToString(":") }
