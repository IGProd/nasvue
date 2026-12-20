package com.igprod.solaris.feature.storage.editor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.PageMenu
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisTopBar
import com.igprod.solaris.core.designsystem.component.TapTarget
import com.igprod.solaris.core.designsystem.component.innerPage
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.feature.storage.R
import com.igprod.solaris.feature.storage.fileFailureText
import kotlinx.coroutines.launch

/*
 * Nasvue's text editor: a file of the NAS in its language's colours, with line numbers, search and
 * replace, a row of the keys a phone keyboard hides, undo and redo, and the indentation kept on a new
 * line. It saves back where the file was, in its own encoding and line endings. A file too large to
 * edit on a phone opens to read, a line at a time, coloured and searchable.
 */

private val TopBarTop = 15.5.dp
private val EditorShape = RoundedCornerShape(18.dp)
private val KeyShape = RoundedCornerShape(12.dp)
private val TextPadding = 8.dp
private val GutterGap = 10.dp
private const val SIZE_MIN = 10
private const val SIZE_MAX = 22
private const val SIZE_DEFAULT = 14
private const val SIZE_STEP = 2

/** Matches found and highlighted at most; the count shows this many and a plus past it. */
private const val MATCH_MAX = 9_999

/** A question on the screen before something is lost or replaced. */
private sealed interface EditorAsk {
    data object Leave : EditorAsk
    data object GoToLine : EditorAsk
}

@Composable
internal fun TextEditorScreen(
    viewModel: EditorViewModel,
    contentPadding: PaddingValues,
    onOpenElsewhere: (NasFile) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val file = state.file ?: return
    val context = LocalContext.current
    val look = remember(context) { EditorLook(context) }
    val proGate = rememberProGate()
    val scope = rememberCoroutineScope()
    val colours = if (SolarisColors.Dark) NightColours else DayColours
    val text = viewModel.text
    val body = state.body
    val editing = body == EditorBody.Editing
    val dirty by remember(viewModel, editing) { derivedStateOf { editing && !text.text.contentEquals(viewModel.saved) } }

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var replacing by rememberSaveable { mutableStateOf(false) }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var languagesOpen by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<EditorAsk?>(null) }
    val scroll = rememberScrollState()
    val across = rememberScrollState()
    val list = rememberLazyListState()
    val layout = remember { LayoutHolder() }

    val matches by remember(body) {
        derivedStateOf {
            when {
                !searching || query.isEmpty() -> Matches.None
                body == EditorBody.Editing -> findAll(text.text, query, matchCase)
                body is EditorBody.Reading -> findAll(body.lines.text, query, matchCase)
                else -> Matches.None
            }
        }
    }
    val shown = if (matches.count == 0) -1 else current.coerceIn(0, matches.count - 1)

    val reveal: (Int) -> Unit = { offset ->
        scope.launch {
            when (body) {
                EditorBody.Editing -> layout.result?.invoke()?.let { result ->
                    val line = result.getLineForOffset(offset.coerceIn(0, text.text.length))
                    scroll.animateScrollTo((result.getLineTop(line) - scroll.viewportSize / 3f).toInt().coerceIn(0, scroll.maxValue))
                    if (!look.wrap) {
                        val x = result.getHorizontalPosition(offset.coerceIn(0, text.text.length), usePrimaryDirection = true)
                        across.animateScrollTo((x - across.viewportSize / 3f).toInt().coerceIn(0, across.maxValue))
                    }
                }
                is EditorBody.Reading -> list.animateScrollToItem((body.lines.lineOf(offset) - 2).coerceAtLeast(0))
                else -> Unit
            }
        }
    }
    val showMatch: (Int) -> Unit = { index ->
        if (matches.count > 0) {
            val i = ((index % matches.count) + matches.count) % matches.count
            current = i
            val start = matches.starts[i]
            if (editing) text.edit { selection = TextRange(start, start + matches.length) }
            reveal(start)
        }
    }
    // A new search goes to the first match after the cursor (or the top of the page read).
    LaunchedEffect(query, matchCase, searching) {
        if (matches.count == 0) return@LaunchedEffect
        val from = when (body) {
            EditorBody.Editing -> text.selection.min
            is EditorBody.Reading -> body.lines.start(list.firstVisibleItemIndex.coerceAtMost(body.lines.count - 1))
            else -> 0
        }
        val next = matches.starts.indexOfFirst { it >= from }
        showMatch(if (next < 0) 0 else next)
    }

    val save: () -> Unit = { proGate { viewModel.save() } }
    val leave: () -> Unit = {
        when {
            searching -> searching = false
            dirty -> ask = EditorAsk.Leave
            else -> onClose()
        }
    }
    BackHandler(onBack = leave)

    val menu = buildList {
        if (body is EditorBody.Editing || body is EditorBody.Reading) {
            add(MenuChoice(stringResource(R.string.editor_find)) { searching = true })
            add(MenuChoice(stringResource(R.string.editor_go_to_line)) { ask = EditorAsk.GoToLine })
            add(MenuChoice(stringResource(R.string.editor_colours_menu, state.syntax.name)) { languagesOpen = true })
            if (editing) add(MenuChoice(stringResource(R.string.editor_wrap), selected = look.wrap) { look.wrap(!look.wrap) })
            add(MenuChoice(stringResource(R.string.editor_numbers), selected = look.numbers) { look.numbers(!look.numbers) })
            if (look.size < SIZE_MAX) add(MenuChoice(stringResource(R.string.editor_text_larger)) { look.size(look.size + SIZE_STEP) })
            if (look.size > SIZE_MIN) add(MenuChoice(stringResource(R.string.editor_text_smaller)) { look.size(look.size - SIZE_STEP) })
        }
        add(MenuChoice(stringResource(R.string.editor_reload)) { viewModel.reload() })
        add(MenuChoice(stringResource(R.string.editor_open_elsewhere)) { onOpenElsewhere(file) })
    }

    val bottom = contentPadding.calculateBottomPadding()
    Box(modifier.fillMaxSize().innerPage()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = bottom)
                .consumeWindowInsets(PaddingValues(bottom = bottom))
                .imePadding(),
        ) {
            Spacer(Modifier.height(TopBarTop))
            Box {
                SolarisTopBar(
                    file.name,
                    leave,
                    onSearch = if (editing || body is EditorBody.Reading) ({ searching = !searching }) else null,
                    onMenu = { menuOpen = true },
                )
                if (menuOpen) PageMenu(menu, heading = null, onDismiss = { menuOpen = false })
            }
            StatusLine(
                state = state,
                text = text,
                dirty = dirty,
                onSave = save,
                onLanguages = { languagesOpen = true },
                languagesOpen = languagesOpen,
                onLanguage = { syntax ->
                    languagesOpen = false
                    viewModel.colourAs(syntax)
                },
                onLanguagesDismiss = { languagesOpen = false },
            )
            if (searching && (editing || body is EditorBody.Reading)) {
                SearchBar(
                    query = query,
                    onQuery = { query = it },
                    replacement = replacement,
                    onReplacement = { replacement = it },
                    replacing = replacing && editing,
                    canReplace = editing,
                    onReplacing = { replacing = it },
                    matchCase = matchCase,
                    onMatchCase = { matchCase = it },
                    found = matches.count,
                    shown = shown,
                    onPrevious = { showMatch(shown - 1) },
                    onNext = { showMatch(shown + 1) },
                    onReplace = {
                        if (shown >= 0) {
                            val start = matches.starts[shown]
                            text.edit {
                                replace(start, start + matches.length, replacement)
                                selection = TextRange(start + replacement.length)
                            }
                        }
                    },
                    onReplaceAll = {
                        if (matches.count > 0) {
                            val all = text.text.toString().replace(query, replacement, ignoreCase = !matchCase)
                            text.edit { replace(0, length, all) }
                        }
                    },
                    onClose = { searching = false },
                )
            }
            when (body) {
                EditorBody.Loading -> LoadingRows(stringResource(R.string.editor_loading), Modifier.padding(horizontal = ScreenMargin, vertical = 12.dp))
                is EditorBody.Failed -> MessageCard(
                    stringResource(R.string.editor_failed, fileFailureText(body.failure)),
                    Modifier.padding(horizontal = ScreenMargin, vertical = 12.dp),
                    action = stringResource(R.string.editor_retry),
                    onAction = viewModel::reload,
                )
                EditorBody.NotText -> MessageCard(
                    stringResource(R.string.editor_not_text, file.name),
                    Modifier.padding(horizontal = ScreenMargin, vertical = 12.dp),
                    action = stringResource(R.string.editor_open_elsewhere),
                    onAction = { onOpenElsewhere(file) },
                )
                is EditorBody.TooLarge -> MessageCard(
                    stringResource(R.string.editor_too_large, sizeText(body.size)),
                    Modifier.padding(horizontal = ScreenMargin, vertical = 12.dp),
                    action = stringResource(R.string.editor_open_elsewhere),
                    onAction = { onOpenElsewhere(file) },
                )
                EditorBody.Editing, is EditorBody.Reading -> Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = ScreenMargin)
                        .clip(EditorShape)
                        .background(colours.page)
                        .border(1.dp, frost(0.35f), EditorShape),
                ) {
                    val style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = look.size.sp,
                        lineHeight = (look.size * LINE_HEIGHT).sp,
                        color = colours.text,
                    )
                    if (body is EditorBody.Reading) {
                        Reader(body.lines, style, colours, look.numbers, matches, shown, list)
                    } else {
                        CodeEditor(
                            text = text,
                            syntax = state.syntax,
                            style = style,
                            colours = colours,
                            wrap = look.wrap,
                            numbers = look.numbers,
                            matches = matches,
                            shown = shown,
                            scroll = scroll,
                            across = across,
                            layout = layout,
                            onSave = save,
                            onFind = { searching = true },
                        )
                    }
                }
            }
            if (editing) {
                KeyRow(text, layout)
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
        NoticeBar(
            state.notice?.let { notice ->
                if (notice.failure != null) stringResource(notice.text, fileFailureText(notice.failure)) else stringResource(notice.text)
            },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 64.dp),
        )
    }

    when (ask) {
        EditorAsk.Leave -> ConfirmDialog(
            title = stringResource(R.string.editor_leave_title),
            body = stringResource(R.string.editor_leave_body, file.name),
            confirm = stringResource(R.string.editor_leave),
            dismiss = stringResource(R.string.editor_keep_editing),
            onConfirm = {
                ask = null
                onClose()
            },
            onDismiss = { ask = null },
            danger = true,
        )
        EditorAsk.GoToLine -> GoToLineDialog(
            lines = when (body) {
                is EditorBody.Reading -> body.lines.count
                else -> text.text.count { it == '\n' } + 1
            },
            onGo = { line ->
                ask = null
                val offset = when (body) {
                    is EditorBody.Reading -> body.lines.start(line - 1)
                    else -> lineStart(text.text, line - 1)
                }
                if (editing) text.edit { selection = TextRange(offset) }
                reveal(offset)
            },
            onDismiss = { ask = null },
        )
        null -> Unit
    }
    if (state.conflict) {
        ConfirmDialog(
            title = stringResource(R.string.editor_conflict_title),
            body = stringResource(R.string.editor_conflict_body, file.name),
            confirm = stringResource(R.string.editor_conflict_replace),
            dismiss = stringResource(R.string.editor_cancel),
            onConfirm = { viewModel.save(replace = true) },
            onDismiss = viewModel::dismissConflict,
            danger = true,
        )
    }
}

/** The text field with its line numbers, in the language's colours. */
@Composable
private fun CodeEditor(
    text: TextFieldState,
    syntax: Syntax,
    style: TextStyle,
    colours: EditorColours,
    wrap: Boolean,
    numbers: Boolean,
    matches: Matches,
    shown: Int,
    scroll: ScrollState,
    across: ScrollState,
    layout: LayoutHolder,
    onSave: () -> Unit,
    onFind: () -> Unit,
) {
    val highlighter = remember { Highlighter() }
    SideEffect {
        highlighter.syntax = syntax
        highlighter.colours = colours
        highlighter.matches = matches
        highlighter.shown = shown
    }
    val lineStarts by remember(text) { derivedStateOf { lineStarts(text.text) } }
    val selectionColours = TextSelectionColors(handleColor = SolarisColors.Orange, backgroundColor = SolarisColors.Orange.copy(alpha = 0.3f))
    Row(Modifier.fillMaxSize()) {
        if (numbers) {
            Gutter(
                layout = layout,
                lineStarts = { lineStarts },
                cursor = { text.selection.start },
                scroll = scroll,
                style = style,
                colours = colours,
                lines = lineStarts.size,
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val viewport = maxWidth
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColours) {
                BasicTextField(
                    state = text,
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (wrap) Modifier.fillMaxWidth() else Modifier.horizontalScroll(across))
                        .then(if (wrap) Modifier else Modifier.widthIn(min = viewport))
                        .padding(start = if (numbers) 0.dp else TextPadding, end = TextPadding, top = TextPadding, bottom = TextPadding)
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.S -> onSave()
                                Key.F -> onFind()
                                Key.Y -> text.undoState.redo()
                                Key.Z -> if (event.isShiftPressed) text.undoState.redo() else text.undoState.undo()
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        },
                    inputTransformation = KeepIndent,
                    textStyle = style,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Text),
                    lineLimits = TextFieldLineLimits.MultiLine(),
                    onTextLayout = { result -> layout.result = result },
                    cursorBrush = SolidColor(SolarisColors.Orange),
                    outputTransformation = highlighter,
                    scrollState = scroll,
                )
            }
        }
    }
}

/** The line numbers beside the text field, drawn where the field's lines are as it scrolls. */
@Composable
private fun Gutter(
    layout: LayoutHolder,
    lineStarts: () -> IntArray,
    cursor: () -> Int,
    scroll: ScrollState,
    style: TextStyle,
    colours: EditorColours,
    lines: Int,
) {
    val measurer = rememberTextMeasurer()
    val numberStyle = style.copy(color = colours.lineNumber, textAlign = TextAlign.End)
    val digits = lines.toString().length.coerceAtLeast(2)
    val width = remember(digits, style.fontSize) { measurer.measure("0".repeat(digits), numberStyle).size.width }
    val gap = GutterGap
    Canvas(
        Modifier
            .fillMaxHeight()
            .width(with(LocalDensity.current) { width.toDp() } + gap + TextPadding)
            .background(colours.gutter),
    ) {
        val result = layout.result?.invoke() ?: return@Canvas
        val starts = lineStarts()
        val top = TextPadding.toPx()
        val offsetY = scroll.value.toFloat()
        val viewHeight = size.height - 2 * top
        if (result.lineCount == 0 || viewHeight <= 0f) return@Canvas
        val first = result.getLineForVerticalPosition(offsetY)
        val last = result.getLineForVerticalPosition(offsetY + viewHeight)
        val cursorLine = lineOf(starts, cursor())
        clipRect(top = top, bottom = size.height - top) {
            for (visual in first..last) {
                val index = starts.binarySearch(result.getLineStart(visual))
                if (index < 0) continue
                val measured = measurer.measure(
                    (index + 1).toString(),
                    numberStyle.copy(color = if (index == cursorLine) colours.currentLineNumber else colours.lineNumber),
                )
                val y = top + result.getLineBaseline(visual) - offsetY - measured.firstBaseline
                drawText(measured, topLeft = Offset(size.width - gap.toPx() - measured.size.width, y))
            }
        }
    }
}

/** A file too large to edit: its lines, coloured one by one as they come into view. */
@Composable
private fun Reader(
    lines: TextLines,
    style: TextStyle,
    colours: EditorColours,
    numbers: Boolean,
    matches: Matches,
    shown: Int,
    list: LazyListState,
) {
    val measurer = rememberTextMeasurer()
    val numberStyle = style.copy(color = colours.lineNumber, textAlign = TextAlign.End)
    val digits = lines.count.toString().length.coerceAtLeast(2)
    val width = remember(digits, style.fontSize) { measurer.measure("0".repeat(digits), numberStyle).size.width }
    val density = LocalDensity.current
    SelectionContainer {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = TextPadding)) {
            items(lines.count) { index ->
                val line = remember(lines, index, colours, matches, shown) { colourLine(lines, index, colours, matches, shown) }
                Row {
                    if (numbers) {
                        Text(
                            (index + 1).toString(),
                            style = numberStyle,
                            modifier = Modifier
                                .background(colours.gutter)
                                .width(with(density) { width.toDp() } + GutterGap)
                                .padding(end = GutterGap),
                        )
                    }
                    Text(line, style = style, modifier = Modifier.padding(start = TextPadding, end = TextPadding))
                }
            }
        }
    }
}

/** Search (and replace) above the text: what to find, how many there are, the one shown. */
@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    replacement: String,
    onReplacement: (String) -> Unit,
    replacing: Boolean,
    canReplace: Boolean,
    onReplacing: (Boolean) -> Unit,
    matchCase: Boolean,
    onMatchCase: (Boolean) -> Unit,
    found: Int,
    shown: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin).padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SolarisField(
                value = query,
                onValueChange = onQuery,
                label = stringResource(R.string.editor_find_label),
                modifier = Modifier.weight(1f),
                keyboard = KeyboardOptions(autoCorrectEnabled = false),
                onDone = onNext,
            )
            IconKey(SolarisIcons.ArrowUp, stringResource(R.string.editor_previous), enabled = found > 0, onClick = onPrevious)
            IconKey(SolarisIcons.ArrowDown, stringResource(R.string.editor_next), enabled = found > 0, onClick = onNext)
            IconKey(SolarisIcons.Close, stringResource(R.string.editor_close_search), enabled = true, onClick = onClose)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                when {
                    query.isEmpty() -> ""
                    found == 0 -> stringResource(R.string.editor_no_match)
                    found >= MATCH_MAX -> stringResource(R.string.editor_match_many, shown + 1, MATCH_MAX)
                    else -> stringResource(R.string.editor_match_count, shown + 1, found)
                },
                style = SolarisType.RowMeta,
                color = SolarisColors.InkSecondary,
                modifier = Modifier.weight(1f),
            )
            EditorKey("Aa", description = stringResource(R.string.editor_match_case), active = matchCase, onClick = { onMatchCase(!matchCase) })
            if (canReplace) EditorKey(stringResource(R.string.editor_replace), active = replacing, onClick = { onReplacing(!replacing) })
        }
        if (replacing) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SolarisField(
                    value = replacement,
                    onValueChange = onReplacement,
                    label = stringResource(R.string.editor_replace_label),
                    modifier = Modifier.weight(1f),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false),
                )
                EditorKey(stringResource(R.string.editor_replace_one), enabled = found > 0, onClick = onReplace)
                EditorKey(stringResource(R.string.editor_replace_all), enabled = found > 0, onClick = onReplaceAll)
            }
        }
    }
}

/** The file's language, encoding, line endings and size, the cursor's place, and Save while something is not saved. */
@Composable
private fun StatusLine(
    state: EditorUiState,
    text: TextFieldState,
    dirty: Boolean,
    onSave: () -> Unit,
    onLanguages: () -> Unit,
    languagesOpen: Boolean,
    onLanguage: (Syntax) -> Unit,
    onLanguagesDismiss: () -> Unit,
) {
    val body = state.body
    if (body != EditorBody.Editing && body !is EditorBody.Reading) return
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(start = ScreenMargin + 4.dp, end = ScreenMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            TapTarget(onLanguages, stringResource(R.string.editor_colours_choose)) {
                Text(
                    "${state.syntax.name} ▾",
                    style = SolarisType.Chip,
                    color = SolarisColors.Orange,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            if (languagesOpen) {
                DropMenu(
                    Languages.choices.map { (name, syntax) ->
                        MenuChoice(name, selected = name == state.syntax.name || (name == "Text" && state.syntax === PlainSyntax)) { onLanguage(syntax()) }
                    },
                    onDismiss = onLanguagesDismiss,
                    heading = stringResource(R.string.editor_colours_heading),
                )
            }
        }
        val place = if (body == EditorBody.Editing) {
            val cursor = text.selection.start
            val before = text.text.subSequence(0, cursor.coerceIn(0, text.text.length))
            val line = before.count { it == '\n' } + 1
            val column = cursor - (before.lastIndexOf('\n') + 1) + 1
            stringResource(R.string.editor_place, line, column)
        } else {
            stringResource(R.string.editor_read_only)
        }
        Text(
            "${state.encoding.label} · ${state.lineEnding.label} · $place",
            style = SolarisType.RowMeta,
            color = SolarisColors.InkMuted,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = 6.dp),
        )
        if (body == EditorBody.Editing && (dirty || state.saving)) {
            ActionPill(
                stringResource(if (state.saving) R.string.editor_saving else R.string.editor_save),
                onClick = { if (!state.saving) onSave() },
                modifier = Modifier.alpha(if (state.saving) 0.6f else 1f),
            )
        }
    }
}

/** Tab, the arrows, the signs a phone keyboard hides, undo and redo, above the keyboard. */
@Composable
private fun KeyRow(text: TextFieldState, layout: LayoutHolder) {
    val indent = remember(text) { indentOf(text.text) }
    fun type(sign: String) {
        text.edit {
            val start = selection.min
            replace(start, selection.max, sign)
            selection = TextRange(start + sign.length)
        }
    }
    fun move(to: Int) {
        text.edit { selection = TextRange(to.coerceIn(0, length)) }
    }
    fun vertical(delta: Int) {
        val result = layout.result?.invoke() ?: return
        val offset = text.selection.end.coerceIn(0, text.text.length)
        val line = result.getLineForOffset(offset)
        val target = line + delta
        if (target < 0 || target >= result.lineCount) return
        val x = result.getHorizontalPosition(offset, usePrimaryDirection = true)
        move(result.getOffsetForPosition(Offset(x, (result.getLineTop(target) + result.getLineBottom(target)) / 2)))
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenMargin, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EditorKey("↶", description = stringResource(R.string.editor_undo), enabled = text.undoState.canUndo, onClick = { text.undoState.undo() })
        EditorKey("↷", description = stringResource(R.string.editor_redo), enabled = text.undoState.canRedo, onClick = { text.undoState.redo() })
        EditorKey("Tab", onClick = { type(indent) })
        EditorKey("←", description = stringResource(R.string.editor_key_left), onClick = {
            val selection = text.selection
            move(if (selection.collapsed) selection.start - 1 else selection.min)
        })
        EditorKey("↓", description = stringResource(R.string.editor_key_down), onClick = { vertical(1) })
        EditorKey("↑", description = stringResource(R.string.editor_key_up), onClick = { vertical(-1) })
        EditorKey("→", description = stringResource(R.string.editor_key_right), onClick = {
            val selection = text.selection
            move(if (selection.collapsed) selection.end + 1 else selection.max)
        })
        EditorKey("Home", onClick = { move(lineStartOf(text.text, text.selection.start)) })
        EditorKey("End", onClick = { move(lineEndOf(text.text, text.selection.end)) })
        Signs.forEach { sign -> EditorKey(sign, onClick = { type(sign) }) }
    }
}

private val Signs = listOf("{", "}", "[", "]", "(", ")", "<", ">", "/", "\\", "|", ";", ":", "=", "\"", "'", "#", "$", "-", "_", "*", "&", "!", "~", "`")

@Composable
private fun EditorKey(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    description: String? = null,
) {
    Box(
        Modifier
            .height(40.dp)
            .widthIn(min = 44.dp)
            .clip(KeyShape)
            .background(if (active) SolarisColors.Orange else SolarisColors.ChipFill)
            .border(1.dp, frost(0.6f), KeyShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = SolarisType.Chip,
            color = when {
                active -> Color.White
                enabled -> SolarisColors.Ink
                else -> SolarisColors.InkFaint
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun IconKey(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    TapTarget(onClick = { if (enabled) onClick() }, label = description) {
        Icon(icon, contentDescription = null, tint = if (enabled) SolarisColors.Ink else SolarisColors.InkFaint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GoToLineDialog(lines: Int, onGo: (Int) -> Unit, onDismiss: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val line = typed.toIntOrNull()?.takeIf { it in 1..lines }
    ConfirmDialog(
        title = stringResource(R.string.editor_go_to_line),
        body = stringResource(R.string.editor_go_to_line_body, lines),
        confirm = stringResource(R.string.editor_go),
        dismiss = stringResource(R.string.editor_cancel),
        onConfirm = { line?.let(onGo) },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            value = typed,
            onValueChange = { value -> typed = value.filter { it.isDigit() }.take(9) },
            label = stringResource(R.string.editor_line_label),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            onDone = { line?.let(onGo) },
        )
    }
}

/** The owner's way to see files, kept between them: lines wrapped, line numbers, text size. */
private class EditorLook(context: Context) {
    private val prefs = context.getSharedPreferences("editor", Context.MODE_PRIVATE)

    var wrap by mutableStateOf(prefs.getBoolean(WRAP, true))
        private set
    var numbers by mutableStateOf(prefs.getBoolean(NUMBERS, true))
        private set
    var size by mutableIntStateOf(prefs.getInt(SIZE, SIZE_DEFAULT).coerceIn(SIZE_MIN, SIZE_MAX))
        private set

    fun wrap(on: Boolean) {
        wrap = on
        prefs.edit { putBoolean(WRAP, on) }
    }

    fun numbers(on: Boolean) {
        numbers = on
        prefs.edit { putBoolean(NUMBERS, on) }
    }

    fun size(sp: Int) {
        size = sp.coerceIn(SIZE_MIN, SIZE_MAX)
        prefs.edit { putInt(SIZE, size) }
    }

    private companion object {
        const val WRAP = "wrap"
        const val NUMBERS = "numbers"
        const val SIZE = "size"
    }
}

/** The text field's layout, as it gives it: read where it is used, so that place follows each new layout. */
private class LayoutHolder {
    var result: (() -> TextLayoutResult?)? = null
}

/** Where a search finds its text: the starts, in order, at most [MATCH_MAX]. */
private class Matches(val starts: IntArray, val length: Int) {
    val count: Int get() = starts.size

    companion object {
        val None = Matches(IntArray(0), 0)
    }
}

private fun findAll(text: CharSequence, query: String, matchCase: Boolean): Matches {
    if (query.isEmpty()) return Matches.None
    var found = IntArray(16)
    var count = 0
    var at = text.indexOf(query, 0, ignoreCase = !matchCase)
    while (at >= 0 && count < MATCH_MAX) {
        if (count == found.size) found = found.copyOf(found.size * 2)
        found[count++] = at
        at = text.indexOf(query, at + query.length, ignoreCase = !matchCase)
    }
    return Matches(found.copyOf(count), query.length)
}

/** Colours the text field's text as it is drawn, and marks what a search found. */
private class Highlighter : OutputTransformation {
    var syntax: Syntax by mutableStateOf(PlainSyntax)
    var colours: EditorColours by mutableStateOf(DayColours)
    var matches: Matches by mutableStateOf(Matches.None)
    var shown: Int by mutableIntStateOf(-1)
    private val spans = Spans()

    override fun TextFieldBuffer.transformOutput() {
        val syntax = syntax
        val colours = colours
        if (syntax !== PlainSyntax && length <= COLOUR_MAX) {
            spans.clear()
            syntax.colour(asCharSequence(), spans)
            for (i in 0 until spans.size) addStyle(colours[spans.token(i)], spans.start(i), spans.end(i))
        }
        val found = matches
        val match = SpanStyle(background = colours.match)
        val current = SpanStyle(background = colours.currentMatch)
        for (i in 0 until found.count) {
            val start = found.starts[i]
            if (start + found.length <= length) addStyle(if (i == shown) current else match, start, start + found.length)
        }
    }
}

/** A new line starts with the indentation of the line before it. */
private object KeepIndent : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (changes.changeCount != 1) return
        val range = changes.getRange(0)
        if (range.length != 1 || charAt(range.start) != '\n') return
        var lineStart = range.start
        while (lineStart > 0 && charAt(lineStart - 1) != '\n') lineStart--
        var indentEnd = lineStart
        while (indentEnd < range.start && (charAt(indentEnd) == ' ' || charAt(indentEnd) == '\t')) indentEnd++
        if (indentEnd == lineStart) return
        val indent = asCharSequence().subSequence(lineStart, indentEnd).toString()
        insert(range.end, indent)
        selection = TextRange(range.end + indent.length)
    }
}

/** A line of a file read, in its colours, with what a search found on it. */
private fun colourLine(lines: TextLines, index: Int, colours: EditorColours, matches: Matches, shown: Int): AnnotatedString {
    val start = lines.start(index)
    val end = lines.end(index)
    val spans = Spans()
    if (lines.syntax !== PlainSyntax) lines.syntax.line(lines.text, start, end, lines.state(index), spans)
    return buildAnnotatedString {
        append(lines.text, start, end)
        for (i in 0 until spans.size) addStyle(colours[spans.token(i)], spans.start(i) - start, spans.end(i) - start)
        if (matches.count > 0) {
            var i = matches.starts.binarySearch(start).let { if (it >= 0) it else -it - 1 }
            while (i < matches.count && matches.starts[i] < end) {
                val from = matches.starts[i] - start
                addStyle(SpanStyle(background = if (i == shown) colours.currentMatch else colours.match), from, minOf(from + matches.length, end - start))
                i++
            }
        }
    }
}

/** Where each line of [text] starts. */
private fun lineStarts(text: CharSequence): IntArray {
    var count = 1
    for (i in text.indices) if (text[i] == '\n') count++
    val starts = IntArray(count)
    var line = 1
    for (i in text.indices) if (text[i] == '\n') starts[line++] = i + 1
    return starts
}

/** The line (from 0) holding [offset], by the line starts. */
private fun lineOf(starts: IntArray, offset: Int): Int {
    val found = starts.binarySearch(offset)
    return if (found >= 0) found else -found - 2
}

/** Where line [index] (from 0) of [text] starts. */
private fun lineStart(text: CharSequence, index: Int): Int {
    var line = 0
    for (i in text.indices) {
        if (line == index) return i
        if (text[i] == '\n') line++
    }
    return if (line == index) text.length else text.length
}

private fun lineStartOf(text: CharSequence, offset: Int): Int {
    var i = offset.coerceIn(0, text.length)
    while (i > 0 && text[i - 1] != '\n') i--
    return i
}

private fun lineEndOf(text: CharSequence, offset: Int): Int {
    var i = offset.coerceIn(0, text.length)
    while (i < text.length && text[i] != '\n') i++
    return i
}

/** What Tab types: a tab in files indented with tabs, else as many spaces as the file's smallest indentation. */
private fun indentOf(text: CharSequence): String {
    var tabs = 0
    var spaces = 0
    var smallest = Int.MAX_VALUE
    var lineStart = true
    var run = 0
    for (c in text) {
        when {
            lineStart && c == '\t' -> {
                tabs++
                lineStart = false
            }
            lineStart && c == ' ' -> run++
            c == '\n' -> {
                lineStart = true
                run = 0
            }
            else -> {
                if (lineStart && run > 0) {
                    spaces++
                    smallest = minOf(smallest, run)
                }
                lineStart = false
                run = 0
            }
        }
    }
    return when {
        tabs > spaces -> "\t"
        smallest in 2..8 -> " ".repeat(smallest)
        else -> "    "
    }
}

private const val LINE_HEIGHT = 1.45f
