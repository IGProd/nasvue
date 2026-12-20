package com.igprod.solaris.feature.storage.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.fileInfo
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.feature.storage.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Up to this size a file is edited in one text field. */
internal const val EDIT_MAX = 256L * 1_024

/** Up to this size the editor colours the text while the owner types. */
internal const val COLOUR_MAX = 128 * 1_024

/** Up to this size a larger file is shown to read, a line at a time; past it, the phone's apps open it. */
internal const val READ_MAX = 8L * 1_024 * 1_024

/** What the editor shows of its file. */
internal sealed interface EditorBody {
    data object Loading : EditorBody
    data class Failed(val failure: Failure) : EditorBody

    /** A picture, an archive…: bytes that are not text. */
    data object NotText : EditorBody
    data class TooLarge(val size: Long) : EditorBody

    /** The text, in [EditorViewModel.text]. */
    data object Editing : EditorBody

    /** A file too large to edit on a phone, to read. */
    data class Reading(val lines: TextLines) : EditorBody
}

internal data class EditorNotice(@StringRes val text: Int, val failure: Failure? = null)

internal data class EditorUiState(
    /** The file open in the editor; null when it is closed. */
    val file: NasFile? = null,
    val body: EditorBody = EditorBody.Loading,
    val syntax: Syntax = PlainSyntax,
    val encoding: TextEncoding = TextEncoding.Utf8,
    val lineEnding: LineEnding = LineEnding.Lf,
    val saving: Boolean = false,
    /** A save wrote the file: the folder's list shows its new size and time. */
    val wrote: Boolean = false,
    /** The file changed on the NAS since it was read: the owner chooses before a save replaces it. */
    val conflict: Boolean = false,
    val notice: EditorNotice? = null,
)

/** A text file of the NAS, read, edited and saved back where it was. */
internal class EditorViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = state.asStateFlow()

    /** The text being edited. */
    val text = TextFieldState()

    /** The text as it is on the NAS, to tell what is not saved. */
    var saved by mutableStateOf("")
        private set

    /** The file as File Station saw it when it was read or saved: a change since then is someone else's. */
    private var baseline: NasFile? = null
    private var loading: Job? = null

    /** Opens [file], unless it is open already (the screen came back after a rotation). */
    fun open(file: NasFile) {
        if (state.value.file?.path == file.path) return
        reset()
        state.value = EditorUiState(file = file, syntax = syntaxFor(file.name))
        load(file)
    }

    /** Reads the file again from the NAS; what was not saved is lost. */
    fun reload() {
        val file = state.value.file ?: return
        state.update { it.copy(body = EditorBody.Loading, conflict = false) }
        load(file)
    }

    fun close() {
        reset()
        state.value = EditorUiState()
    }

    /** Colours the text as [syntax] (the owner's choice), for this file until it is closed. */
    fun colourAs(syntax: Syntax) {
        state.update { it.copy(syntax = syntax) }
        val body = state.value.body as? EditorBody.Reading ?: return
        viewModelScope.launch {
            val lines = withContext(Dispatchers.Default) { TextLines.of(body.lines.text, syntax) }
            state.update { if (it.body == body) it.copy(body = EditorBody.Reading(lines)) else it }
        }
    }

    /**
     * Writes the text to the NAS in the file's encoding and line endings. Unless [replace], it first checks that
     * nobody changed the file since it was read; if someone did, the owner chooses ([EditorUiState.conflict]).
     */
    fun save(replace: Boolean = false) {
        val file = state.value.file ?: return
        if (state.value.saving || state.value.body != EditorBody.Editing) return
        val content = text.text.toString()
        val encoding = TextCodec.encodingFor(content, state.value.encoding)
        state.update { it.copy(saving = true, conflict = false) }
        val lineEnding = state.value.lineEnding
        viewModelScope.launch {
            val result = attempt {
                repository.withClient { client ->
                    val known = baseline
                    if (!replace && known != null) {
                        val now = client.fileInfo(file.path)
                        if (now == null || now.modified != known.modified || now.size != known.size) return@withClient Saving.Changed
                    }
                    val bytes = TextCodec.encode(content, encoding, lineEnding)
                    client.upload(file.path.substringBeforeLast('/'), file.name, bytes.size.toLong(), overwrite = true, ByteArrayInputStream(bytes))
                    Saving.Done(attempt { client.fileInfo(file.path) }.getOrNull())
                }
            }
            if (state.value.file?.path != file.path) return@launch
            result
                .onSuccess { saving ->
                    when (saving) {
                        // Someone changed or removed the file on the NAS: nothing was written.
                        Saving.Changed -> state.update { it.copy(saving = false, conflict = true) }
                        is Saving.Done -> {
                            baseline = saving.info ?: baseline
                            saved = content
                            state.update { it.copy(saving = false, wrote = true, encoding = encoding, notice = EditorNotice(R.string.editor_saved)) }
                        }
                    }
                }
                .onFailure { e -> state.update { it.copy(saving = false, notice = EditorNotice(R.string.editor_save_failed, e.failure())) } }
        }
    }

    private sealed interface Saving {
        data object Changed : Saving
        data class Done(val info: NasFile?) : Saving
    }

    fun dismissConflict() {
        state.update { it.copy(conflict = false) }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    private fun load(file: NasFile) {
        loading?.cancel()
        loading = viewModelScope.launch {
            val result = attempt {
                repository.withClient { client ->
                    val info = attempt { client.fileInfo(file.path) }.getOrNull()
                    val size = info?.size ?: file.size
                    if (size != null && size > READ_MAX) throw TooLarge(size)
                    val sink = CappedSink(READ_MAX)
                    client.download(file.path, sink)
                    info to sink.toByteArray()
                }
            }
            result
                .onSuccess { (info, bytes) -> show(file, info, bytes) }
                .onFailure { e ->
                    val body = if (e is TooLarge) EditorBody.TooLarge(e.size) else EditorBody.Failed(e.failure())
                    state.update { it.copy(body = body) }
                }
        }
    }

    private suspend fun show(file: NasFile, info: NasFile?, bytes: ByteArray) {
        val decoded = withContext(Dispatchers.Default) { TextCodec.decode(bytes) }
        if (decoded == null) {
            state.update { it.copy(body = EditorBody.NotText) }
            return
        }
        val syntax = syntaxFor(file.name, decoded.text.substringBefore('\n', decoded.text).take(FIRST_LINE_MAX))
        baseline = info
        if (bytes.size > EDIT_MAX) {
            val lines = withContext(Dispatchers.Default) { TextLines.of(decoded.text, syntax) }
            state.update { it.copy(body = EditorBody.Reading(lines), syntax = syntax, encoding = decoded.encoding, lineEnding = decoded.lineEnding) }
            return
        }
        text.edit {
            replace(0, length, decoded.text)
            selection = TextRange.Zero
        }
        text.undoState.clearHistory()
        saved = decoded.text
        state.update { it.copy(body = EditorBody.Editing, syntax = syntax, encoding = decoded.encoding, lineEnding = decoded.lineEnding) }
    }

    private fun reset() {
        loading?.cancel()
        loading = null
        baseline = null
        text.clearText()
        text.undoState.clearHistory()
        saved = ""
    }

    /** A file past [READ_MAX]: the editor stops reading it. */
    private class TooLarge(val size: Long) : IOException("larger than $READ_MAX bytes")

    /** The bytes of a download, which stops with [TooLarge] past [max] (DSM may not say a file's size first). */
    private class CappedSink(private val max: Long) : ByteArrayOutputStream() {
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (count + len > max) throw TooLarge(count.toLong() + len)
            super.write(b, off, len)
        }

        override fun write(b: Int) {
            if (count + 1 > max) throw TooLarge(count.toLong() + 1)
            super.write(b)
        }
    }

    companion object {
        /** The first line read for a `#!` line, an XML declaration or a table's separator. */
        private const val FIRST_LINE_MAX = 512

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditorViewModel(repository) }
        }
    }
}

/** A file to read a line at a time: where each line starts, and what the lexer had open there. */
internal class TextLines private constructor(val text: String, private val starts: IntArray, private val states: IntArray, val syntax: Syntax) {
    val count: Int get() = starts.size

    fun start(line: Int): Int = starts[line]

    /** Where [line] ends, before its line break. */
    fun end(line: Int): Int = if (line + 1 < starts.size) starts[line + 1] - 1 else text.length

    fun state(line: Int): Int = states[line]

    /** The line holding the character at [offset]. */
    fun lineOf(offset: Int): Int {
        val found = starts.binarySearch(offset)
        return if (found >= 0) found else -found - 2
    }

    companion object {
        fun of(text: String, syntax: Syntax): TextLines {
            var count = 1
            for (c in text) if (c == '\n') count++
            val starts = IntArray(count)
            val states = IntArray(count)
            val scratch = Spans()
            var line = 0
            var start = 0
            var open = 0
            while (true) {
                var end = text.indexOf('\n', start)
                if (end < 0) end = text.length
                starts[line] = start
                states[line] = open
                if (syntax !== PlainSyntax) {
                    scratch.clear()
                    open = syntax.line(text, start, end, open, scratch)
                }
                if (end >= text.length) break
                line++
                start = end + 1
            }
            return TextLines(text, starts, states, syntax)
        }
    }
}
