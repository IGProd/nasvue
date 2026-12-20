package com.igprod.solaris.feature.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.packageArt
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState

/** The filter chips, in order: everything, then one kind of result each. */
private val SearchTabs = listOf(null, SearchKind.Solaris, SearchKind.App)

/**
 * Search over everything the NAS does: what each Solaris screen does, the apps the NAS has installed,
 * and the Control Panel pages of DSM. Without words it lists them all, so it is also an index.
 */
@Composable
fun SearchRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenPlace: (SearchPlace) -> Unit,
    onOpenApp: (NasPackage) -> Unit,
    modifier: Modifier = Modifier,
    opensInApp: (NasPackage) -> Boolean = { false },
    viewModel: ModulesViewModel = viewModel(factory = ModulesViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refresh() }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val entries = catalogEntries(SolarisCatalog.availableWith(state.apps)) + appEntries(state.apps.orEmpty(), opensInApp)
    val found = entries.search(query, SearchTabs[tab])
    val open = { target: SearchTarget ->
        when (target) {
            is SearchTarget.Place -> onOpenPlace(target.place)
            is SearchTarget.App -> onOpenApp(target.app)
        }
    }

    SolarisPage(stringResource(R.string.search_title), onBack, modifier, contentPadding) {
        Spacer(Modifier.height(18.dp))
        SolarisField(
            query,
            { query = it },
            label = stringResource(R.string.search_label),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            placeholder = stringResource(R.string.search_placeholder),
        )
        SolarisChipTabs(
            tabs = listOf(
                stringResource(R.string.search_tab_all),
                stringResource(R.string.search_tab_solaris),
                stringResource(R.string.search_tab_apps),
            ),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 10.5.dp),
        )
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 12.5.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                found.isNotEmpty() -> found.forEach { entry ->
                    ItemCard(
                        art = entry.art,
                        title = entry.title,
                        lines = listOf(entry.place),
                        status = null,
                        busy = false,
                        onClick = { open(entry.target) },
                    )
                }
                SearchTabs[tab] == SearchKind.App && state.apps == null -> MessageCard(
                    state.failure?.let { failureText(it) } ?: stringResource(R.string.modules_apps_loading),
                )
                query.isNotBlank() -> MessageCard(stringResource(R.string.search_none, query.trim()))
                else -> MessageCard(stringResource(R.string.search_none_here))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun catalogEntries(catalog: List<CatalogItem>): List<SearchEntry> = catalog.map { item ->
    SearchEntry(
        title = stringResource(item.title),
        place = stringResource(item.place),
        art = item.art,
        kind = SearchKind.Solaris,
        words = stringResource(item.words),
        target = item.target,
    )
}

/** The installed packages Nasvue opens, as the Modules hub lists them. */
@Composable
private fun appEntries(apps: List<NasPackage>, opensInApp: (NasPackage) -> Boolean): List<SearchEntry> = apps
    .filter(opensInApp)
    .sortedBy { it.name.lowercase() }
    .map { app ->
        SearchEntry(
            title = app.name,
            place = stringResource(if (app.state == PackageState.Stopped) R.string.search_app_stopped else R.string.search_app_solaris),
            art = packageArt(app.id),
            kind = SearchKind.App,
            words = "${app.id} ${app.description}",
            target = SearchTarget.App(app),
        )
    }
