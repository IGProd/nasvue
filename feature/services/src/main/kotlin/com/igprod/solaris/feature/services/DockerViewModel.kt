package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.ContainerAction
import com.igprod.solaris.core.dsm.ContainerProfile
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.LogQuery
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.actOnContainer
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.UPDATABLE_TAG
import com.igprod.solaris.core.dsm.containerLog
import com.igprod.solaris.core.dsm.containerProfile
import com.igprod.solaris.core.dsm.containers
import com.igprod.solaris.core.dsm.deleteContainer
import com.igprod.solaris.core.dsm.deleteImage
import com.igprod.solaris.core.dsm.dockerImages
import com.igprod.solaris.core.dsm.dockerProjects
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.runProject
import com.igprod.solaris.core.dsm.saveContainerSettings
import com.igprod.solaris.core.dsm.upgradeImage
import com.igprod.solaris.core.dsm.uploadImage
import com.igprod.solaris.core.model.DockerContainer
import com.igprod.solaris.core.model.DockerImage
import com.igprod.solaris.core.model.DockerLogLine
import com.igprod.solaris.core.model.DockerProject
import com.igprod.solaris.core.model.DockerSettings
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.InputStream

/** The log of one container, as the screen shows it over the lists. */
/**
 * The log of the container [name] as shown: the [query] read, its page of [lines] (null while the page
 * loads) and how many lines match in all ([total]).
 */
data class DockerLog(
    val name: String,
    val query: LogQuery = LogQuery(),
    val lines: List<DockerLogLine>? = null,
    val total: Int = 0,
    val failure: Failure? = null,
)

data class DockerNotice(@StringRes val text: Int, val subject: String, val failure: Failure? = null)

/** What marks an image as busy while it is deleted or updated. */
internal val DockerImage.key: String get() = id.ifEmpty { repository }

/** Container Manager updates an image's [UPDATABLE_TAG] only, when the registry has a newer one. */
internal val DockerImage.canUpdate: Boolean get() = upgradable && UPDATABLE_TAG in tags

/** The settings page of the container [name]: its [profile] once read (null while it loads). */
data class DockerSettingsPage(
    val name: String,
    val profile: ContainerProfile? = null,
    val failure: Failure? = null,
    val saving: Boolean = false,
)

/** An image file sent from the phone: [sent] of its [size] bytes, then Docker loads it ([loading]). */
data class DockerImport(val name: String, val sent: Long = 0, val size: Long? = null) {
    val loading: Boolean get() = size != null && sent >= size
}

data class DockerUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    val containers: List<DockerContainer> = emptyList(),
    /** Null until read, like [images]. */
    val projects: List<DockerProject>? = null,
    val images: List<DockerImage>? = null,
    /** Containers, projects and images with an action on its way, by name or id. */
    val working: Set<String> = emptySet(),
    /** Images being updated, by [DockerImage.key]: how far the download is (0..1), or null at the other steps. */
    val updating: Map<String, Float?> = emptyMap(),
    val importing: DockerImport? = null,
    val log: DockerLog? = null,
    val settings: DockerSettingsPage? = null,
    val notice: DockerNotice? = null,
)

/** Container Manager: containers with their CPU and memory, projects and images, and what the owner does with them. */
class DockerViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(DockerUiState())
    private var logReading: Job? = null
    private var settingsReading: Job? = null
    val uiState: StateFlow<DockerUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { it.containers() } ?: return@launch
            state.update { if (it.loading && it.containers.isEmpty()) it.copy(containers = kept) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.read { it.containers() } }
                .onSuccess { containers -> state.update { it.copy(loading = false, containers = containers) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
            if (state.value.failure == null) {
                val projects = attempt { repository.read { it.dockerProjects() } }.getOrNull()
                val images = attempt { repository.read { it.dockerImages() } }.getOrNull()
                state.update { it.copy(projects = projects ?: it.projects ?: emptyList(), images = images ?: it.images ?: emptyList()) }
            }
        }
    }

    /** CPU and memory as Container Manager shows them: read again every few seconds while the screen is in front. */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        if (state.value.failure == null && state.value.log == null) {
            attempt { repository.read { it.containers() } }.onSuccess { containers -> state.update { it.copy(containers = containers) } }
        }
    }

    fun act(container: DockerContainer, action: ContainerAction) {
        val done = when (action) {
            ContainerAction.Start -> R.string.docker_started
            ContainerAction.Stop -> R.string.docker_stopped
            ContainerAction.Restart -> R.string.docker_restarted
        }
        work(container.name, done, R.string.docker_failed) { it.actOnContainer(container.name, action) }
    }

    fun delete(container: DockerContainer) = work(container.name, R.string.docker_deleted, R.string.docker_failed) { it.deleteContainer(container.name) }

    fun runProject(project: DockerProject, run: Boolean) =
        work(project.id, if (run) R.string.docker_started else R.string.docker_stopped, R.string.docker_failed, subject = project.name) {
            it.runProject(project.id, run)
        }

    fun deleteImage(image: DockerImage, tag: String) =
        work(image.key, R.string.docker_deleted, R.string.docker_failed, subject = "${image.repository}:$tag") {
            it.deleteImage(image.repository, tag)
        }

    /** Updates [image] to the registry's newest [UPDATABLE_TAG], as Container Manager's Update does. */
    fun updateImage(image: DockerImage) {
        val key = image.key
        if (key in state.value.working) return
        state.update { it.copy(updating = it.updating + (key to null)) }
        work(key, R.string.docker_updated, R.string.docker_failed, subject = "${image.repository}:$UPDATABLE_TAG") { client ->
            client.upgradeImage(image.repository) { fraction ->
                state.update { if (key in it.updating) it.copy(updating = it.updating + (key to fraction)) else it }
            }
        }
    }

    /**
     * Sends the image file [name] ([size] bytes, null when unknown) from the phone for Docker to load;
     * [open] reads it, again from the start if the session has to be opened again.
     */
    fun importImage(name: String, size: Long?, open: () -> InputStream?) {
        if (state.value.importing != null) return
        state.update { it.copy(importing = DockerImport(name, size = size)) }
        // A progress change every percent at most, so a large file does not redraw the page for each block.
        val step = maxOf((size ?: 0L) / 100, IMPORT_STEP_BYTES)
        viewModelScope.launch {
            val result = attempt {
                repository.withClient { client ->
                    var shown = 0L
                    (open() ?: throw FileNotFoundException(name)).use { source ->
                        client.uploadImage(name, size ?: -1L, source) { sent ->
                            if (sent - shown >= step || sent == size) {
                                shown = sent
                                state.update { it.copy(importing = it.importing?.copy(sent = sent)) }
                            }
                        }
                    }
                }
            }
            val images = attempt { repository.read { it.dockerImages() } }.getOrNull()
            state.update { current ->
                current.copy(
                    importing = null,
                    images = images ?: current.images,
                    notice = result.exceptionOrNull()?.let { DockerNotice(R.string.docker_import_failed, name, it.failure()) }
                        ?: DockerNotice(R.string.docker_imported, name),
                )
            }
        }
    }

    /** Opens the settings page of the container [name] and reads its settings. */
    fun openSettings(name: String) {
        state.update { it.copy(settings = DockerSettingsPage(name)) }
        settingsReading?.cancel()
        settingsReading = viewModelScope.launch {
            val read = attempt { repository.withClient { it.containerProfile(name) } }
            state.update { current ->
                val page = current.settings?.takeIf { it.name == name && it.profile == null } ?: return@update current
                current.copy(settings = page.copy(profile = read.getOrNull(), failure = read.exceptionOrNull()?.failure()))
            }
        }
    }

    /** Gives the stopped container of the settings page the [changed] settings; the page closes once DSM took them. */
    fun saveSettings(changed: DockerSettings) {
        val page = state.value.settings ?: return
        val profile = page.profile ?: return
        if (page.saving) return
        state.update { it.copy(settings = page.copy(saving = true)) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.saveContainerSettings(page.name, profile, changed) } }
            val containers = attempt { repository.read { it.containers() } }.getOrNull()
            state.update { current ->
                val failure = result.exceptionOrNull()?.failure()
                current.copy(
                    containers = containers ?: current.containers,
                    settings = if (failure == null) null else current.settings?.copy(saving = false),
                    notice = if (failure == null) {
                        DockerNotice(R.string.docker_settings_saved, changed.name)
                    } else {
                        DockerNotice(R.string.docker_failed, page.name, failure)
                    },
                )
            }
        }
    }

    fun closeSettings() {
        settingsReading?.cancel()
        state.update { it.copy(settings = null) }
    }

    private fun work(key: String, @StringRes done: Int, @StringRes failed: Int, subject: String = key, block: suspend (DsmClient) -> Unit) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            val containers = attempt { repository.read { it.containers() } }.getOrNull()
            val projects = attempt { repository.read { it.dockerProjects() } }.getOrNull()
            val images = attempt { repository.read { it.dockerImages() } }.getOrNull()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    updating = current.updating - key,
                    containers = containers ?: current.containers,
                    projects = projects ?: current.projects,
                    images = images ?: current.images,
                    notice = result.exceptionOrNull()?.let { DockerNotice(failed, subject, it.failure()) } ?: DockerNotice(done, subject),
                )
            }
        }
    }

    fun openLog(name: String) = readLog(DockerLog(name))

    /** Reads the log shown again with [query]: a search, a filter or another page. */
    fun showLog(query: LogQuery) {
        val log = state.value.log ?: return
        readLog(log.copy(query = query))
    }

    private fun readLog(log: DockerLog) {
        state.update { it.copy(log = log.copy(lines = null, failure = null)) }
        logReading?.cancel()
        logReading = viewModelScope.launch {
            val page = attempt { repository.withClient { it.containerLog(log.name, log.query) } }
            state.update { current ->
                val shown = current.log
                if (shown == null || shown.name != log.name || shown.query != log.query) return@update current
                current.copy(
                    log = shown.copy(
                        lines = page.getOrNull()?.lines,
                        total = page.getOrNull()?.total ?: shown.total,
                        failure = page.exceptionOrNull()?.failure(),
                    ),
                )
            }
        }
    }

    fun closeLog() {
        logReading?.cancel()
        state.update { it.copy(log = null) }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {

        private const val IMPORT_STEP_BYTES = 256L * 1_024

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { DockerViewModel(repository) }
        }
    }
}
