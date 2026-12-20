package com.igprod.solaris.feature.modules

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.igprod.solaris.core.dsm.PackageFeature
import com.igprod.solaris.core.dsm.has
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.designsystem.R as DesignR

/** A screen of Solaris that a search result opens. */
enum class SearchPlace { Files, Storage, Security, Network, Backups, Packages, Users, Tasks, Logs, Terminal, Monitor, Activity, Notifications, Docker, Downloads, Settings, Accounts }

/** What a result is, for the filter chips. */
internal enum class SearchKind { Solaris, App }

/** Where a result leads. */
sealed interface SearchTarget {
    /** A screen of Solaris. */
    data class Place(val place: SearchPlace) : SearchTarget

    /** An installed package: its Nasvue screen. */
    data class App(val app: NasPackage) : SearchTarget
}

/** One result: what it is, where it is, and more words it is found by. */
internal data class SearchEntry(
    val title: String,
    val place: String,
    @DrawableRes val art: Int,
    val kind: SearchKind,
    val words: String,
    val target: SearchTarget,
)

/** A function of Nasvue, before its texts are read. */
internal class CatalogItem(
    @StringRes val title: Int,
    @StringRes val place: Int,
    @DrawableRes val art: Int,
    @StringRes val words: Int,
    val target: SearchTarget,
)

/** The package a place reads, or null for places of DSM itself. */
internal val SearchPlace.feature: PackageFeature?
    get() = when (this) {
        SearchPlace.Backups -> PackageFeature.Backup
        SearchPlace.Docker -> PackageFeature.Docker
        SearchPlace.Downloads -> PackageFeature.Downloads
        else -> null
    }

/** The items this NAS can open: those of a package it has not installed are left out. */
internal fun List<CatalogItem>.availableWith(apps: List<NasPackage>?): List<CatalogItem> =
    filter { item -> (item.target as? SearchTarget.Place)?.place?.feature?.let { apps.has(it) } ?: true }

/**
 * The entries that hold every word of [query] in their title, place or words, of [kind] when given.
 * Titles that start with the first word come first, then titles that hold every word, then the rest;
 * the catalog's own order stays within each.
 */
internal fun List<SearchEntry>.search(query: String, kind: SearchKind?): List<SearchEntry> {
    val words = query.lowercase().split(Blanks).filter { it.isNotEmpty() }
    return filter { kind == null || it.kind == kind }
        .filter { entry ->
            val text = "${entry.title} ${entry.place} ${entry.words}".lowercase()
            words.all { it in text }
        }
        .sortedBy { entry ->
            val title = entry.title.lowercase()
            when {
                words.isEmpty() || title.startsWith(words.first()) -> 0
                words.all { it in title } -> 1
                else -> 2
            }
        }
}

private val Blanks = Regex("""\s+""")

private fun place(place: SearchPlace) = SearchTarget.Place(place)

/** What each screen of Solaris does, in the order of the Modules hub. */
internal val SolarisCatalog = listOf(
    CatalogItem(R.string.search_files, R.string.module_files, DesignR.drawable.sol_ic_files, R.string.search_files_words, place(SearchPlace.Files)),
    CatalogItem(R.string.search_upload, R.string.module_files, DesignR.drawable.sol_ic_cloud_upload, R.string.search_upload_words, place(SearchPlace.Files)),
    CatalogItem(R.string.search_share_links, R.string.module_files, DesignR.drawable.sol_ic_share, R.string.search_share_links_words, place(SearchPlace.Files)),
    CatalogItem(R.string.search_storage, R.string.module_storage, DesignR.drawable.sol_ic_storage, R.string.search_storage_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_pools, R.string.module_storage, DesignR.drawable.sol_ic_storage, R.string.search_pools_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_volumes, R.string.module_storage, DesignR.drawable.sol_ic_volumes, R.string.search_volumes_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_drives, R.string.module_storage, DesignR.drawable.sol_ic_drives, R.string.search_drives_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_scrubbing, R.string.module_storage, DesignR.drawable.sol_ic_storage, R.string.search_scrubbing_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_smart, R.string.module_storage, DesignR.drawable.sol_ic_drives, R.string.search_smart_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_shared_folders, R.string.module_storage, DesignR.drawable.sol_ic_files, R.string.search_shared_folders_words, place(SearchPlace.Storage)),
    CatalogItem(R.string.search_security, R.string.module_security, DesignR.drawable.sol_ic_security, R.string.search_security_words, place(SearchPlace.Security)),
    CatalogItem(R.string.search_advisor, R.string.module_security, DesignR.drawable.sol_ic_security, R.string.search_advisor_words, place(SearchPlace.Security)),
    CatalogItem(R.string.search_auto_block, R.string.module_security, DesignR.drawable.sol_ic_firewall, R.string.search_auto_block_words, place(SearchPlace.Security)),
    CatalogItem(R.string.search_certificates, R.string.module_security, DesignR.drawable.sol_badge_check, R.string.search_certificates_words, place(SearchPlace.Security)),
    CatalogItem(R.string.search_network, R.string.module_network, DesignR.drawable.sol_ic_network, R.string.search_network_words, place(SearchPlace.Network)),
    CatalogItem(R.string.search_ddns, R.string.module_network, DesignR.drawable.sol_ic_ddns, R.string.search_ddns_words, place(SearchPlace.Network)),
    CatalogItem(R.string.search_vpn, R.string.module_network, DesignR.drawable.sol_ic_lan, R.string.search_vpn_words, place(SearchPlace.Network)),
    CatalogItem(R.string.search_quickconnect, R.string.module_network, DesignR.drawable.sol_ic_quickconnect, R.string.search_quickconnect_words, place(SearchPlace.Network)),
    CatalogItem(R.string.search_proxy, R.string.module_network, DesignR.drawable.sol_ic_nginx, R.string.search_proxy_words, place(SearchPlace.Network)),
    CatalogItem(R.string.search_hyper_backup, R.string.module_backups, DesignR.drawable.sol_ic_backup, R.string.search_hyper_backup_words, place(SearchPlace.Backups)),
    CatalogItem(R.string.search_cloud_sync, R.string.module_backups, DesignR.drawable.sol_ic_cloud_sync, R.string.search_cloud_sync_words, place(SearchPlace.Backups)),
    CatalogItem(R.string.search_packages, R.string.module_packages, DesignR.drawable.sol_ic_packages, R.string.search_packages_words, place(SearchPlace.Packages)),
    CatalogItem(R.string.search_users, R.string.module_users, DesignR.drawable.sol_ic_users, R.string.search_users_words, place(SearchPlace.Users)),
    CatalogItem(R.string.search_groups, R.string.module_users, DesignR.drawable.sol_ic_users, R.string.search_groups_words, place(SearchPlace.Users)),
    CatalogItem(R.string.search_permissions, R.string.module_users, DesignR.drawable.sol_ic_share, R.string.search_permissions_words, place(SearchPlace.Users)),
    CatalogItem(R.string.search_tasks, R.string.module_tasks, DesignR.drawable.sol_ic_tasks, R.string.search_tasks_words, place(SearchPlace.Tasks)),
    CatalogItem(R.string.search_logs, R.string.module_logs, DesignR.drawable.sol_ic_logs, R.string.search_logs_words, place(SearchPlace.Logs)),
    CatalogItem(R.string.search_sign_ins, R.string.module_logs, DesignR.drawable.sol_ic_user, R.string.search_sign_ins_words, place(SearchPlace.Logs)),
    CatalogItem(R.string.search_terminal, R.string.module_terminal, DesignR.drawable.sol_ic_terminal, R.string.search_terminal_words, place(SearchPlace.Terminal)),
    CatalogItem(R.string.search_monitor, R.string.search_place_monitor, DesignR.drawable.sol_ic_info, R.string.search_monitor_words, place(SearchPlace.Monitor)),
    CatalogItem(R.string.search_activity, R.string.search_place_activity, DesignR.drawable.sol_ic_sync, R.string.search_activity_words, place(SearchPlace.Activity)),
    CatalogItem(R.string.search_notifications, R.string.search_place_notifications, DesignR.drawable.sol_ic_warning, R.string.search_notifications_words, place(SearchPlace.Notifications)),
    CatalogItem(R.string.search_docker, R.string.search_place_apps, DesignR.drawable.sol_ic_docker, R.string.search_docker_words, place(SearchPlace.Docker)),
    CatalogItem(R.string.search_downloads, R.string.search_place_apps, DesignR.drawable.sol_ic_download_station, R.string.search_downloads_words, place(SearchPlace.Downloads)),
    CatalogItem(R.string.search_settings, R.string.search_place_settings, DesignR.drawable.sol_ic_info, R.string.search_settings_words, place(SearchPlace.Settings)),
    CatalogItem(R.string.search_accounts, R.string.search_place_settings, DesignR.drawable.sol_ic_user, R.string.search_accounts_words, place(SearchPlace.Accounts)),
    // Control Panel pages the app has natively: they open here, not in DSM.
    CatalogItem(R.string.search_dsm_file_services, R.string.search_place_settings, DesignR.drawable.sol_ic_files, R.string.search_dsm_file_services_words, place(SearchPlace.Settings)),
    CatalogItem(R.string.search_dsm_hardware, R.string.search_place_settings, DesignR.drawable.sol_ic_power, R.string.search_dsm_hardware_words, place(SearchPlace.Settings)),
    CatalogItem(R.string.search_dsm_region, R.string.search_place_settings, DesignR.drawable.sol_ic_info, R.string.search_dsm_region_words, place(SearchPlace.Settings)),
    CatalogItem(R.string.search_dsm_indexing, R.string.search_place_settings, DesignR.drawable.sol_ic_photos, R.string.search_dsm_indexing_words, place(SearchPlace.Settings)),
)

