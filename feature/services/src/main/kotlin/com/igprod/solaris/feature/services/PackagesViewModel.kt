package com.igprod.solaris.feature.services

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.CatalogPackage
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.installPackage
import com.igprod.solaris.core.dsm.mergePackages
import com.igprod.solaris.core.dsm.packageCatalog
import com.igprod.solaris.core.dsm.startPackage
import com.igprod.solaris.core.dsm.stopPackage
import com.igprod.solaris.core.dsm.uninstallPackage
import com.igprod.solaris.core.dsm.updatePackage
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the owner can ask of a package. */
enum class PackageAction { Start, Stop, Install, Update, Uninstall }

/** A package the NAS works on: the [step], and how far for a download. */
data class PackageWork(val step: Step, val fraction: Float? = null) {
    enum class Step { Downloading, Installing, Updating, Starting, Stopping, Removing }
}

/**
 * The installed packages that need [id], then those that need them, and so on, in the order they must go before
 * it: a package comes after every package that needs it.
 */
internal fun dependentsOf(id: String, installed: List<NasPackage>): List<NasPackage> {
    val order = mutableListOf<NasPackage>()
    val seen = mutableSetOf(id)
    fun visit(of: String) {
        installed.filter { it.installed && of in it.needs }.forEach { dependent ->
            if (!seen.add(dependent.id)) return@forEach
            visit(dependent.id)
            order += dependent
        }
    }
    visit(id)
    return order
}

/** The end of an action, told once at the bottom of the screen. */
data class PackageNotice(val action: PackageAction, val name: String, val failure: Failure? = null)

data class PackagesUiState(
    val loading: Boolean = true,
    /** The installed packages could not be read. */
    val failure: Failure? = null,
    /** Installed packages with their updates, then the catalog's others, by name. */
    val packages: List<NasPackage> = emptyList(),
    /** Null while Synology's catalog is on its way; false when DSM could not read it. */
    val catalog: Boolean? = null,
    val working: Map<String, PackageWork> = emptyMap(),
    val notice: PackageNotice? = null,
)

/**
 * Package Center: the packages installed on the NAS and the catalog Synology offers it, and the
 * owner's actions on them (start, stop, install, update, uninstall), each followed until DSM is done.
 */
class PackagesViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(PackagesUiState())
    val uiState: StateFlow<PackagesUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    private var installed: List<NasPackage> = emptyList()
    private var catalog: List<CatalogPackage> = emptyList()

    init {
        // What the phone kept shows at once; the NAS is read right after.
        repository.packages.value?.let {
            installed = it
            publish()
        }
        viewModelScope.launch {
            val kept = repository.kept { it.packageCatalog() } ?: return@launch
            if (catalog.isEmpty()) {
                catalog = kept
                publish()
            }
        }
        refresh()
    }

    /** Reads the installed packages, then the catalog (which DSM fetches from Synology). */
    fun refresh() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.readPackages() }
                .onSuccess {
                    installed = it
                    publish()
                }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
            if (state.value.failure != null) return@launch
            val offered = attempt { repository.read { it.packageCatalog() } }
            offered.onSuccess { catalog = it }
            state.update { it.copy(catalog = offered.isSuccess) }
            publish()
        }
    }

    /**
     * Packages started, stopped, installed or updated elsewhere show here too: the installed ones are read again
     * every few seconds while the screen is in front, and not while the app works on one.
     */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        if (state.value.failure == null && state.value.working.isEmpty()) {
            attempt { repository.readPackages() }.onSuccess {
                installed = it
                publish()
            }
        }
    }

    fun act(action: PackageAction, target: NasPackage) {
        if (target.id in state.value.working) return
        // The packages this action works on: the target, and those an install brings with it.
        val touched = mutableSetOf(target.id)
        viewModelScope.launch {
            val result = attempt {
                when (action) {
                    PackageAction.Start -> {
                        work(target, PackageWork(PackageWork.Step.Starting))
                        repository.withClient { it.startPackage(target.id) }
                    }
                    PackageAction.Stop -> {
                        work(target, PackageWork(PackageWork.Step.Stopping))
                        repository.withClient { it.stopPackage(target.id) }
                    }
                    PackageAction.Uninstall -> {
                        // DSM refuses to remove a package others need: those go first, as Package Center does.
                        val chain = dependentsOf(target.id, installed) + target
                        chain.forEach { touched += it.id }
                        repository.withClient { client ->
                            chain.forEach { item ->
                                work(item, PackageWork(PackageWork.Step.Removing))
                                client.uninstallPackage(item.id)
                            }
                        }
                    }
                    PackageAction.Install -> {
                        val offered = catalog.firstOrNull { it.info.id == target.id } ?: error("not in the catalog")
                        val mine = installed.mapTo(HashSet()) { it.id }
                        repository.withClient { client ->
                            client.installPackage(offered, catalog, mine) { id, progress ->
                                touched += id
                                val name = catalog.firstOrNull { it.info.id == id }?.info ?: target
                                work(name, progress.asWork(PackageWork.Step.Installing))
                            }
                        }
                    }
                    PackageAction.Update -> {
                        val offered = catalog.firstOrNull { it.info.id == target.id } ?: error("not in the catalog")
                        repository.withClient { client ->
                            client.updatePackage(offered) { work(target, it.asWork(PackageWork.Step.Updating)) }
                        }
                    }
                }
            }
            // What DSM did, whatever the answer: a long install can end after the phone stopped waiting.
            attempt { repository.readPackages() }.onSuccess { installed = it }
            state.update { current ->
                current.copy(
                    working = current.working.filterKeys { it !in touched },
                    notice = PackageNotice(action, target.name, result.exceptionOrNull()?.failure()),
                )
            }
            publish()
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    private fun work(target: NasPackage, work: PackageWork) {
        state.update { it.copy(working = it.working + (target.id to work)) }
    }

    private fun publish() {
        state.update { it.copy(loading = false, packages = mergePackages(installed, catalog)) }
    }

    private fun PackageProgress.asWork(last: PackageWork.Step): PackageWork = when (this) {
        is PackageProgress.Downloading -> PackageWork(PackageWork.Step.Downloading, fraction)
        PackageProgress.Installing -> PackageWork(last)
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { PackagesViewModel(repository) }
        }
    }
}
