package com.igprod.solaris.core.dsm

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.Reader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.URL
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket

/**
 * Finds a NAS behind the phone's VPN. SSDP is multicast and stays on the local network, and DSM
 * serves its device description to local clients only, so over a VPN the finder asks hosts one by
 * one: each NAS saved on this phone at the address it was saved with, then every host of the /24
 * networks of the saved NAS and of the VPN. It knocks on DSM's standard port pair and on the pairs
 * of the saved NAS, and keeps the hosts whose DSM answers its public ping page, over HTTP or HTTPS.
 * A NAS on other ports has to be typed in.
 */
internal object VpnSweep {

    /** Hosts asked over HTTP at the same time, once their port answered. */
    private const val PARALLEL = 32

    /** TCP connections opened at the same time, so the sweep stays gentle on the VPN and the network behind it. */
    private const val KNOCK_BATCH = 256
    private const val CONNECT_TIMEOUT_MS = 450
    private const val READ_TIMEOUT_MS = 1_500
    private const val MAX_NETWORKS = 4
    private const val MAX_ANSWER_CHARS = 2_048
    private const val MAX_PORT = 65_535
    private const val MASK_24 = -0x100 // 255.255.255.0
    private const val NANOS_PER_MS = 1_000_000L
    private const val PING = "/webman/pingpong.cgi?action=cors"

    /** True when the phone's traffic goes through a VPN. */
    fun active(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    suspend fun search(context: Context, saved: List<SavedNas>): List<FoundNas> = withContext(Dispatchers.IO) {
        // DSM pairs its ports: HTTP on the first, HTTPS on the next (5000 and 5001, 18500 and 18501).
        val pairs = (listOf(DsmEndpoint.DEFAULT_HTTP_PORT) + saved.map { it.endpoint.httpPort() })
            .filter { it in 1 until MAX_PORT }
            .distinct()
        val ports = pairs.flatMap { listOf(it, it + 1) }
        val swept = networks(context, saved).flatMap { base -> (1..254).map { (base or it).toAddress() } }
        val hosts = (saved.map { it.endpoint.host } + swept).distinct()
        val open = knock(hosts.flatMap { host -> ports.map { port -> host to port } })
        val probing = Dispatchers.IO.limitedParallelism(PARALLEL)
        coroutineScope {
            hosts.mapNotNull { host -> ports.filter { (host to it) in open }.toSet().takeIf { it.isNotEmpty() }?.let { host to it } }
                .map { (host, answered) -> async(probing) { probe(host, pairs, answered) } }
                .awaitAll()
        }
            .filterNotNull()
            .distinctBy { it.host }
            .map { found ->
                // A saved NAS shows as it was saved: its name and model, which the ping page does not give.
                saved.firstOrNull { it.endpoint.host.equals(found.host, ignoreCase = true) }
                    ?.let { found.copy(name = it.name, model = it.model) } ?: found
            }
    }

    /**
     * Base addresses (a.b.c.0) of the private /24 networks to sweep: those of the saved NAS, then
     * those the VPN reaches (its routes, its own addresses, its DNS servers).
     */
    private fun networks(context: Context, saved: List<SavedNas>): List<Int> {
        val found = linkedSetOf<Int>()
        saved.forEach { nas -> ipv4(nas.endpoint.host)?.takeIf { it.isPrivate() }?.let { found += it and MASK_24 } }
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val links = network
            ?.takeIf { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
            ?.let { manager.getLinkProperties(it) }
        links?.routes?.forEach { route ->
            val prefix = route.destination
            val address = (prefix.address as? Inet4Address)?.toInt()
            // A whole /8 or /16 is too wide to ask host by host; its /24s come from the addresses below.
            if (address != null && address.isPrivate() && prefix.prefixLength in 24..30) found += address and MASK_24
        }
        links?.linkAddresses?.forEach { link ->
            (link.address as? Inet4Address)?.toInt()?.takeIf { it.isPrivate() }?.let { found += it and MASK_24 }
        }
        links?.dnsServers?.forEach { server ->
            (server as? Inet4Address)?.toInt()?.takeIf { it.isPrivate() }?.let { found += it and MASK_24 }
        }
        return found.take(MAX_NETWORKS)
    }

    /**
     * The (host, port) [targets] that accept a TCP connection within [CONNECT_TIMEOUT_MS]. One selector
     * waits for a batch at once, so a sweep of a thousand silent hosts takes seconds, not minutes.
     */
    internal fun knock(targets: List<Pair<String, Int>>): Set<Pair<String, Int>> {
        val open = HashSet<Pair<String, Int>>()
        targets.chunked(KNOCK_BATCH).forEach { batch ->
            val selector = Selector.open()
            val channels = ArrayList<SocketChannel>(batch.size)
            try {
                var waiting = 0
                batch.forEach { target ->
                    runCatching {
                        val channel = SocketChannel.open().also(channels::add)
                        channel.configureBlocking(false)
                        if (channel.connect(InetSocketAddress(target.first, target.second))) {
                            open += target
                        } else {
                            channel.register(selector, SelectionKey.OP_CONNECT, target)
                            waiting++
                        }
                    }
                }
                val deadline = System.nanoTime() + CONNECT_TIMEOUT_MS * NANOS_PER_MS
                while (waiting > 0) {
                    val left = (deadline - System.nanoTime()) / NANOS_PER_MS
                    if (left <= 0) break
                    if (selector.select(left) == 0) continue
                    val ready = selector.selectedKeys().iterator()
                    while (ready.hasNext()) {
                        val key = ready.next()
                        ready.remove()
                        if (runCatching { (key.channel() as SocketChannel).finishConnect() }.getOrDefault(false)) {
                            @Suppress("UNCHECKED_CAST")
                            open += key.attachment() as Pair<String, Int>
                        }
                        key.cancel()
                        waiting--
                    }
                }
            } finally {
                channels.forEach { runCatching { it.close() } }
                runCatching { selector.close() }
            }
        }
        return open
    }

    /** DSM at [host] on one of its port [pairs], among the ports that [answered]: its ping page over HTTP, else over HTTPS. */
    internal fun probe(host: String, pairs: List<Int>, answered: Set<Int>): FoundNas? {
        pairs.firstOrNull { it in answered && pings(DsmEndpoint(host, it, https = false), trust = null) }
            ?.let { return FoundNas("", "", host, it) }
        pairs.firstOrNull { it + 1 in answered && pingsOverHttps(host, it + 1) }
            ?.let { return FoundNas("", "", host, it) }
        return null
    }

    /**
     * The ping page over HTTPS. A NAS's certificate is rarely one the phone trusts, so the finder
     * reads it first (the handshake fails, [NasTrust] keeps it), then asks again pinned to exactly
     * that certificate. The ping page is public: nothing is signed in or sent, and the owner still
     * decides whether to trust the certificate when they sign in.
     */
    private fun pingsOverHttps(host: String, port: Int): Boolean {
        val first = NasTrust(pinnedSha256 = null)
        runCatching {
            (first.socketFactory.createSocket() as SSLSocket).use { socket ->
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS
                socket.startHandshake()
            }
        }
        val certificate = first.lastCertificate() ?: return false
        return pings(DsmEndpoint(host, port, https = true), NasTrust(pinnedSha256 = certificate.sha256))
    }

    /** DSM's ping page answers `{"boot_done": true, ...}` without sign-in. */
    private fun pings(endpoint: DsmEndpoint, trust: NasTrust?): Boolean = runCatching {
        val connection = URL(endpoint.baseUrl + PING).openConnection() as HttpURLConnection
        if (trust != null && connection is HttpsURLConnection) {
            connection.sslSocketFactory = trust.socketFactory
            connection.hostnameVerifier = trust.hostnameVerifier
        }
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        // DSM set to move HTTP to HTTPS answers with a redirect: its HTTPS port is asked next.
        connection.instanceFollowRedirects = false
        try {
            connection.responseCode == HttpURLConnection.HTTP_OK &&
                connection.inputStream.bufferedReader().use { it.readAtMost(MAX_ANSWER_CHARS) }.contains("\"boot_done\"")
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)

    private fun Reader.readAtMost(limit: Int): String {
        val text = StringBuilder()
        val buffer = CharArray(512)
        while (text.length < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - text.length))
            if (read < 0) break
            text.appendRange(buffer, 0, read)
        }
        return text.toString()
    }

    /** HTTP port of the DSM pair of a saved address. */
    private fun DsmEndpoint.httpPort(): Int = if (https) port - 1 else port

    /** An IPv4 literal as a number, or null for a host name or an IPv6 address. */
    private fun ipv4(host: String): Int? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        return parts.fold(0) { value, part ->
            val byte = part.takeIf { it.length in 1..3 }?.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            (value shl 8) or byte
        }
    }

    /** 10.0.0.0/8, 172.16.0.0/12 and 192.168.0.0/16. */
    private fun Int.isPrivate(): Boolean = (this ushr 24) == 10 || (this ushr 20) == 0xAC1 || (this ushr 16) == 0xC0A8

    private fun Inet4Address.toInt(): Int = address.fold(0) { value, byte -> (value shl 8) or (byte.toInt() and 0xFF) }

    private fun Int.toAddress(): String = "${(this ushr 24) and 0xFF}.${(this ushr 16) and 0xFF}.${(this ushr 8) and 0xFF}.${this and 0xFF}"
}
