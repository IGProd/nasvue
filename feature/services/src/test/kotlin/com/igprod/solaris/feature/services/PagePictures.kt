package com.igprod.solaris.feature.services

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.takahirom.roborazzi.captureRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.AntivirusSettings
import com.igprod.solaris.core.model.AntivirusState
import com.igprod.solaris.core.model.DhcpClient
import com.igprod.solaris.core.model.DhcpInterface
import com.igprod.solaris.core.model.DhcpReservation
import com.igprod.solaris.core.model.DhcpSubnet
import com.igprod.solaris.core.model.DnsRecord
import com.igprod.solaris.core.model.DnsServer
import com.igprod.solaris.core.model.DnsZone
import com.igprod.solaris.core.model.IndexedFolder
import com.igprod.solaris.core.model.QuarantinedFile
import com.igprod.solaris.core.model.SearchIndex
import com.igprod.solaris.core.model.StorageReport
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the package pages (Antivirus, Storage Analyzer, Universal Search, DHCP Server, DNS Server) with sample answers, to look at
 * their layouts without a NAS. They run only with
 * `./gradlew :feature:services:testDebugUnitTest --tests '*PagePictures*' -Pscreenshots` and land in
 * `feature/services/build/outputs/roborazzi/`. Tall screens, so a whole page fits in one picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PagePictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val repository get() = NasRepository.get(compose.activity)

    private fun shoot(name: String, dark: Boolean, page: @Composable () -> Unit) {
        // MainActivity sets the palette before it composes; the pictures do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        // Progress lines and spinners move for ever: the clock moves only when told to.
        compose.mainClock.autoAdvance = false
        compose.setContent { SolarisTheme { SolarisBackground { page() } } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    private val antivirus = AntivirusUiState(
        loading = false,
        antivirus = AntivirusState(
            status = "scanning",
            scanned = 18_420,
            handled = 2,
            total = 52_000,
            round = 1,
            rounds = 2,
            definitions = "2026-12-4 21:05",
            quarantined = 2,
            licenceDays = "Unknown",
        ),
        quarantine = listOf(
            QuarantinedFile("/docs/invoices/scan-0412.pdf.exe", "Win.Trojan.Agent-1234", "2026-12-5 07:12:40", "q1", "/volume1"),
            QuarantinedFile("/downloads/setup-tool.zip", "Win.Malware.Generic", "2026-12-4 22:03:11", "q2", "/volume1"),
        ),
        settings = AntivirusSettings(virusAction = "quarantine_it", allowList = false, listedTypesOnly = false, smartScan = true, updateFirst = true),
    )

    @Test
    @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun antivirus() = shoot("page-antivirus", dark = false) {
        AntivirusScreen(antivirus, PaddingValues(), {}, {}, viewModel { AntivirusViewModel(repository) })
    }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-night-xxhdpi")
    fun antivirusDark() = shoot("page-antivirus-dark", dark = true) {
        AntivirusScreen(antivirus, PaddingValues(), {}, {}, viewModel { AntivirusViewModel(repository) })
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun storageAnalyzer() = shoot("page-storage-analyzer", dark = false) {
        val reports = listOf(
            StorageReport(1, "Weekly usage", "success", scheduled = true, days = listOf(1, 5), hour = 3, minute = 30, ready = true),
            StorageReport(2, "Media folders", "collect_data", scheduled = false, days = emptyList(), hour = 0, minute = 0, ready = false),
            StorageReport(3, "Monthly review", "fail", scheduled = true, days = (0..6).toList(), hour = 1, minute = 0, ready = false),
        )
        StorageAnalyzerScreen(
            StorageAnalyzerUiState(loading = false, reports = reports),
            PaddingValues(),
            {},
            {},
            viewModel { StorageAnalyzerViewModel(repository) },
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-night-xxhdpi")
    fun universalSearchDark() = shoot("page-universal-search-dark", dark = true) {
        val index = SearchIndex(
            "processing",
            listOf(
                IndexedFolder("/docs", "docs", "finished", documents = true, photos = false, music = false, videos = false),
                IndexedFolder("/photo", "photo", "processing", documents = false, photos = true, music = false, videos = true),
                IndexedFolder("/music", "music", "need_reindex", documents = false, photos = false, music = true, videos = false),
            ),
        )
        UniversalSearchScreen(
            UniversalSearchUiState(loading = false, index = index),
            PaddingValues(),
            {},
            {},
            viewModel { UniversalSearchViewModel(repository) },
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun dhcpServer() = shoot("page-dhcp-server", dark = false) {
        val lan = DhcpInterface(
            "eth0",
            enabled = true,
            primaryDns = "192.168.1.2",
            secondaryDns = "1.1.1.1",
            subnets = listOf(DhcpSubnet("192.168.1.100", "192.168.1.200", "255.255.255.0", "192.168.1.1", active = true, leaseSeconds = 86_400)),
            clients = listOf(
                DhcpClient("aa:bb:cc:dd:ee:01", "192.168.1.120", "laptop-office", "0,5,30"),
                DhcpClient("aa:bb:cc:dd:ee:02", "192.168.1.50", "", "unlimited"),
            ),
            reservations = listOf(
                DhcpReservation("aa:bb:cc:dd:ee:02", "192.168.1.50", "printer"),
                DhcpReservation("aa:bb:cc:dd:ee:03", "192.168.1.60", "camera-garden"),
            ),
        )
        val second = DhcpInterface("eth1", enabled = false, primaryDns = "", secondaryDns = "", subnets = emptyList())
        DhcpServerScreen(DhcpServerUiState(loading = false, interfaces = listOf(lan, second)), PaddingValues(), {}, {}, viewModel { DhcpServerViewModel(repository) })
    }

    private val dns = DnsServer(
        resolution = true,
        forwarding = true,
        forwarders = listOf("1.1.1.1", "9.9.9.9"),
        zones = listOf(
            DnsZone("home.lan", "master", "home.lan", enabled = true, domainType = "forward", readOnly = false),
            DnsZone("1.168.192.in-addr.arpa", "master", "1.168.192.in-addr.arpa", enabled = true, domainType = "reverse", readOnly = false),
            DnsZone("office.example", "slave", "office.example", enabled = false, domainType = "forward", readOnly = false),
            DnsZone("partner.example", "forward", "partner.example", enabled = true, domainType = "forward", readOnly = false),
        ),
    )

    @Test
    @Config(qualifiers = "w411dp-h1100dp-night-xxhdpi")
    fun dnsServerDark() = shoot("page-dns-server-dark", dark = true) {
        DnsServerScreen(DnsServerUiState(loading = false, server = dns), PaddingValues(), {}, {}, viewModel { DnsServerViewModel(repository) })
    }

    @Test
    @Config(qualifiers = "w360dp-h900dp-xxhdpi")
    fun dnsRecords() = shoot("page-dns-records", dark = false) {
        val records = listOf(
            DnsRecord("home.lan.", "86400", "NS", "ns.home.lan.", "home.lan.\t86400\tNS\tns.home.lan."),
            DnsRecord("nas.home.lan.", "86400", "A", "192.168.1.10", "nas.home.lan.\t86400\tA\t192.168.1.10"),
            DnsRecord("nas.home.lan.", "86400", "AAAA", "fd00::10", "nas.home.lan.\t86400\tAAAA\tfd00::10"),
            DnsRecord("files.home.lan.", "3600", "CNAME", "nas.home.lan.", "files.home.lan.\t3600\tCNAME\tnas.home.lan."),
            DnsRecord(
                "home.lan.",
                "300",
                "TXT",
                "\"v=spf1 ip4:192.168.1.0/24 include:mail.example.net -all\"",
                "home.lan.\t300\tTXT\t\"v=spf1 ip4:192.168.1.0/24 include:mail.example.net -all\"",
            ),
        )
        DnsServerScreen(
            DnsServerUiState(loading = false, server = dns, zone = "home.lan", records = records, working = setOf("record:${records[3].full}")),
            PaddingValues(),
            {},
            {},
            viewModel { DnsServerViewModel(repository) },
        )
    }
}
