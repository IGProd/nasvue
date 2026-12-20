package com.igprod.solaris.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.designsystem.theme.InterFamily
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed
import kotlinx.coroutines.delay

/** Red of actions that remove or stop something. */
val DangerRed = Color(0xFFE5483B)

private val Veil get() = themed(Color(0x66482A1E), Color(0x99000000))

/** Lighter veil of an [ActionSheet]: the screen stays readable around the small card. */
private val SheetVeil get() = themed(Color(0x38482A1E), Color(0x73000000))
private val SheetShape = RoundedCornerShape(26.dp)
private val SheetMaxWidth = 480.dp
private val DialogShape = RoundedCornerShape(26.dp)
private val FieldShape = RoundedCornerShape(16.dp)
private val ActionText = SolarisType.Button.copy(fontSize = 17.sp)
private val FieldText = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
private val FieldLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

/**
 * One action of an [ActionSheet]. [danger] draws it red: it removes or stops something. [pro] adds the
 * crown of Nasvue Pro: on the free plan the action opens the Pro page.
 */
data class SheetAction(val label: String, val danger: Boolean = false, val pro: Boolean = false, val onClick: () -> Unit)

/**
 * A window over the screen, with the app's own veil instead of the platform's dim. [onDismiss] runs
 * on Back and on a tap outside the content.
 */
@Composable
private fun Overlay(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.setDimAmount(0f) }
        content()
    }
}

/**
 * The actions on one item, on a small glass card floating over the bottom of the screen: [title] and
 * [subtitle] (with [leading] art) over the [actions], which scroll when they pass 60 % of the screen.
 * A choice, Back or a tap on the light veil closes it. A choice of values on a row is a [DropMenu].
 */
@Composable
fun ActionSheet(
    title: String,
    actions: List<SheetAction>,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Overlay(onDismiss) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(SheetVeil)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .systemBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val tallest = maxHeight * 0.6f
            AnimatedVisibility(shown, enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 3 } + fadeIn()) {
                GlassSurface(
                    Modifier
                        .widthIn(max = SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = tallest)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                    shape = SheetShape,
                    fill = GlassDefaults.PaleFill,
                    shadowRadius = 16.dp,
                    shadowOffset = 6.dp,
                    shadowAlpha = 0.26f,
                ) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (leading != null) {
                                leading()
                                Spacer(Modifier.width(14.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(title, style = SolarisType.CardHeading, color = SolarisColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (subtitle != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(subtitle, style = SolarisType.CardLine, color = SolarisColors.InkSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        RowDivider()
                        // A long list of actions scrolls inside the card.
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                            actions.forEachIndexed { index, action ->
                                if (index > 0) RowDivider()
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(role = Role.Button) {
                                            onDismiss()
                                            action.onClick()
                                        }
                                        .padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        action.label,
                                        style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (action.danger) DangerRed else SolarisColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (action.pro) {
                                        Spacer(Modifier.width(8.dp))
                                        ArtIcon(R.drawable.sol_ic_crown, 18.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A question on a glass card over a veil: [title] and [body], an optional form ([content]), then the [confirm]
 * button and the [dismiss] one; a null [dismiss] leaves [confirm] alone (a message to read). [danger] when
 * confirming removes or stops something. [busy] greys the buttons while the answer is on its way.
 *
 * Every dialog's form is built from the same parts, which this lays out 12 dp apart under the text:
 * [SolarisField], [DialogCard] (rows: [ToggleRow], [ValueRow], [NumberRow], [StepperRow]), [DialogSection]
 * to name a group, and [DialogNote] for a hint or what is wrong.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String?,
    confirm: String,
    dismiss: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    busy: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Overlay(onDismiss = { if (!busy) onDismiss() }) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Veil)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!busy) onDismiss() }
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val tall = maxHeight
            GlassSurface(
                Modifier
                    .padding(horizontal = 22.dp)
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .heightIn(max = tall - 48.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                shape = DialogShape,
                fill = GlassDefaults.PaleFill,
            ) {
                Column(Modifier.padding(vertical = 22.dp)) {
                    Text(title, style = SolarisType.CardHeading, color = SolarisColors.Ink, modifier = Modifier.padding(horizontal = 22.dp))
                    // A long form scrolls between the title and the buttons, which stay in view.
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                        if (body != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(body, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary)
                        }
                        if (content != null) {
                            Spacer(Modifier.height(16.dp))
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (dismiss != null) {
                            DialogButton(dismiss, filled = false, danger = false, enabled = !busy, onClick = onDismiss, modifier = Modifier.weight(1f))
                        }
                        DialogButton(confirm, filled = true, danger = danger, enabled = !busy, onClick = onConfirm, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * A card of rows in a dialog's form, a [RowDivider] between them: the dialog's full width (a [GlassCard] keeps
 * the screen's margins, which leaves it narrow there) and a softer shadow. A [DialogSection] names it.
 */
@Composable
fun DialogCard(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    GlassSurface(modifier.fillMaxWidth(), shadowRadius = 10.dp, shadowOffset = 3.dp, shadowAlpha = 0.18f, content = content)
}

/**
 * A named part of a dialog's form: the [label], drawn like a [SolarisField]'s, over its cards and fields, which keep
 * the form's spacing.
 */
@Composable
fun DialogSection(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(label, style = FieldLabel, color = SolarisColors.InkMuted, modifier = Modifier.padding(bottom = 6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** A short line in a dialog's form: what a choice does, or, with [error], what keeps the form from being sent. */
@Composable
fun DialogNote(text: String, modifier: Modifier = Modifier, error: Boolean = false) {
    Text(
        text,
        style = SolarisType.CardLine,
        color = if (error) SolarisColors.BadgeRed else SolarisColors.InkSecondary,
        modifier = modifier,
    )
}

@Composable
private fun DialogButton(label: String, filled: Boolean, danger: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fill = when {
        !filled -> Brush.verticalGradient(listOf(frost(0.85f), frost(0.6f)))
        danger -> Brush.verticalGradient(listOf(Color(0xFFF26A5B), DangerRed))
        else -> Brush.verticalGradient(listOf(SolarisColors.FabTop, SolarisColors.FabBottom))
    }
    Box(
        modifier
            .height(50.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, if (filled) Color.White.copy(alpha = 0.5f) else frost(0.9f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = ActionText,
            color = (if (filled) Color.White else SolarisColors.Ink).copy(alpha = if (enabled) 1f else 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/**
 * For a field that holds a password, [text] being what is typed in it. Compose gives accessibility services the
 * text of a secure field, where Android's own password fields give dots. Here they get one dot per character, on
 * every Android version, unless the password is shown ([masked] false). The field is also marked sensitive, so from
 * Android 14 only accessibility tools, such as TalkBack, see it at all. Autofill reads the field's input text, which
 * stays whole, so saving the password still works.
 */
fun Modifier.sensitiveData(text: CharSequence, masked: Boolean = true): Modifier = semantics {
    isSensitiveData = true
    if (masked) editableText = AnnotatedString(PasswordDot.toString().repeat(text.length))
}

private const val PasswordDot = '\u2022'

/**
 * A one-line input in the app's style: a white glass field under its [label]. [password] hides what
 * is typed. [onDone] runs on the keyboard's action key.
 */
@Composable
fun SolarisField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: (() -> Unit)? = null,
    /** More than 1: a field of that many lines that grows with its text (a script, a note). */
    lines: Int = 1,
) {
    val field = rememberSyncedState(value, onValueChange)
    val action = onDone?.let { done -> KeyboardActionHandler { done() } }
    val style = FieldText.copy(color = SolarisColors.Ink)
    val decorator = TextFieldDecorator { inner ->
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (lines > 1) Modifier.heightIn(min = 52.dp) else Modifier.height(52.dp))
                .clip(FieldShape)
                .background(frost(0.78f))
                .border(1.dp, SolarisColors.Divider, FieldShape)
                .padding(horizontal = 14.dp, vertical = if (lines > 1) 12.dp else 0.dp),
            contentAlignment = if (lines > 1) Alignment.TopStart else Alignment.CenterStart,
        ) {
            if (field.text.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, style = FieldText.copy(fontSize = 14.sp), color = SolarisColors.InkFaint, maxLines = 1)
            }
            inner()
        }
    }
    Column(modifier) {
        Text(label, style = FieldLabel, color = SolarisColors.InkMuted)
        Spacer(Modifier.height(6.dp))
        if (password) {
            BasicSecureTextField(
                state = field,
                modifier = Modifier.sensitiveData(field.text),
                textStyle = style,
                keyboardOptions = keyboard,
                onKeyboardAction = action,
                cursorBrush = SolidColor(SolarisColors.Orange),
                decorator = decorator,
                textObfuscationMode = TextObfuscationMode.RevealLastTyped,
            )
        } else {
            BasicTextField(
                state = field,
                textStyle = style,
                keyboardOptions = keyboard,
                onKeyboardAction = action,
                lineLimits = if (lines > 1) TextFieldLineLimits.MultiLine(lines, lines * 3) else TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(SolarisColors.Orange),
                decorator = decorator,
            )
        }
    }
}

/** A field's own text, kept in step with [value]: typing reports through [onValueChange], a new [value] replaces it. */
@Composable
private fun rememberSyncedState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val field = rememberTextFieldState(value)
    val current by rememberUpdatedState(value)
    val edit by rememberUpdatedState(onValueChange)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { if (it != current) edit(it) }
    }
    LaunchedEffect(value) {
        if (field.text.toString() != value) field.setTextAndPlaceCursorAtEnd(value)
    }
    return field
}

private val NumberShape = RoundedCornerShape(12.dp)

/** Turns away a key or a paste that would put anything but digits, or more than [max] of them, in a [NumberBox]. */
private class DigitsOnly(private val max: Int) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (length > max || !asCharSequence().all(Char::isDigit)) revertAllChanges()
    }
}

/**
 * The small number field at the end of a [NumberRow]: it takes digits only, at most [digits] of them, so its text and
 * [value] never differ. [label] names it for screen readers.
 */
@Composable
internal fun NumberBox(value: String, onValueChange: (String) -> Unit, label: String, digits: Int) {
    val field = rememberSyncedState(value, onValueChange)
    BasicTextField(
        state = field,
        modifier = Modifier.semantics { contentDescription = label },
        textStyle = FieldText.copy(color = SolarisColors.Ink, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        inputTransformation = remember(digits) { DigitsOnly(digits) },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(SolarisColors.Orange),
        decorator = TextFieldDecorator { inner ->
            Box(
                Modifier
                    .width(76.dp)
                    .height(42.dp)
                    .clip(NumberShape)
                    .background(frost(0.78f))
                    .border(1.dp, SolarisColors.Divider, NumberShape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { inner() }
        },
    )
}

/**
 * A thin orange line of progress: [fraction] from 0 to 1. Work of unknown length (null) shows a [SkeletonLine] instead
 * of a moving bar (every call shows a skeleton).
 */
@Composable
fun ProgressLine(fraction: Float?, modifier: Modifier = Modifier) {
    if (fraction == null) {
        SkeletonLine(modifier, height = 5.dp)
    } else {
        FractionLine(fraction, modifier)
    }
}

@Composable
private fun FractionLine(fraction: Float, modifier: Modifier) {
    val shown by animateFloatAsState(fraction, tween(400), label = "progress")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(SolarisColors.Orange.copy(alpha = 0.14f)),
    ) {
        val bar = Brush.horizontalGradient(listOf(SolarisColors.FabTop, SolarisColors.Orange))
        Box(Modifier.fillMaxHeight().width(maxWidth * shown.coerceIn(0f, 1f)).clip(CircleShape).background(bar))
    }
}

/**
 * A short message floating at the bottom of the screen, over [bottomInset], for [millis]; then
 * [onShown] clears it. A new [message] replaces the one shown.
 */
@Composable
fun NoticeBar(message: String?, onShown: () -> Unit, modifier: Modifier = Modifier, millis: Long = 3_500) {
    val visible = remember { MutableTransitionState(false) }
    val last = remember { arrayOf("") }
    if (message != null) last[0] = message
    visible.targetState = message != null
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message != null) {
            delay(millis)
            shown()
        }
    }
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
    ) {
        GlassSurface(Modifier.padding(horizontal = 18.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp), fill = GlassDefaults.PaleFill) {
            Text(
                last[0],
                style = SolarisType.NoticeBody.copy(fontWeight = FontWeight.SemiBold),
                color = SolarisColors.Ink,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            )
        }
    }
}
