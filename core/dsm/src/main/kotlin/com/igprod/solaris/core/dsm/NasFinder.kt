package com.igprod.solaris.core.dsm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL

/** A Synology NAS that answered on the local network. */
data class FoundNas(val name: String, val model: String, val host: String, val httpPort: Int) {
    /** DSM pairs its ports (5000 and 5001, 18500 and 18501): HTTPS is the HTTP port plus one. */
    val httpsPort: Int get() = httpPort + 1
}

/**
 * Finds Synology NAS on the local network the way Windows and DSM do it: an SSDP (UPnP) search on
 * every local network, then the device description each answer points to (manufacturer Synology,
 * model name, server name, DSM address and port).
 */
object NasFinder {

    suspend fun search(durationMillis: Long = 3_000): List<FoundNas> = withContext(Dispatchers.IO) {
        val locations = coroutineScope {
            sockets().map { socket -> async { socket.use { collect(it, durationMillis) } } }.awaitAll().flatten().toSet()
        }
        coroutineScope { locations.take(MAX_DEVICES).map { async { describe(it) } }.awaitAll() }
            .filterNotNull()
            .distinctBy { it.host to it.httpPort }
            .sortedBy { it.name.lowercase() }
    }

    /** One socket per local IPv4 network (Wi-Fi, Ethernet), so the search goes out on each of them. */
    private fun sockets(): List<MulticastSocket> {
        val local = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
            .filter { ni ->
                runCatching {
                    ni.isUp && !ni.isLoopback && ni.supportsMulticast() &&
                        ni.inetAddresses.toList().any { it is Inet4Address && it.isSiteLocalAddress }
                }.getOrDefault(false)
            }
        val sockets = local.mapNotNull { ni ->
            runCatching { MulticastSocket(0).apply { networkInterface = ni } }.getOrNull()
        }
        return sockets.ifEmpty { listOfNotNull(runCatching { MulticastSocket(0) }.getOrNull()) }
    }

    private fun collect(socket: MulticastSocket, durationMillis: Long): Set<String> {
        val query = M_SEARCH.toByteArray()
        val target = InetSocketAddress(InetAddress.getByName(SSDP_ADDRESS), SSDP_PORT)
        val found = mutableSetOf<String>()
        val buffer = ByteArray(4096)
        val end = System.currentTimeMillis() + durationMillis
        var nextSend = 0L
        socket.soTimeout = 250
        while (System.currentTimeMillis() < end) {
            if (System.currentTimeMillis() >= nextSend) {
                runCatching { socket.send(DatagramPacket(query, query.size, target)) }
                nextSend = System.currentTimeMillis() + RESEND_MS
            }
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: IOException) {
                break
            }
            ssdpLocation(String(packet.data, 0, packet.length))?.let(found::add)
        }
        return found
    }

    private fun describe(location: String): FoundNas? = runCatching {
        val url = URL(location)
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = DESCRIBE_TIMEOUT_MS
        connection.readTimeout = DESCRIBE_TIMEOUT_MS
        try {
            val xml = connection.inputStream.bufferedReader().use { it.readText().take(MAX_XML_CHARS) }
            parseDescription(xml, url)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val RESEND_MS = 1_000L
    private const val DESCRIBE_TIMEOUT_MS = 2_000
    private const val MAX_DEVICES = 32
    private const val MAX_XML_CHARS = 65_536
    private const val M_SEARCH = "M-SEARCH * HTTP/1.1\r\n" +
        "HOST: 239.255.255.250:1900\r\n" +
        "MAN: \"ssdp:discover\"\r\n" +
        "MX: 2\r\n" +
        "ST: upnp:rootdevice\r\n\r\n"
}

/** LOCATION header of an SSDP answer: where the device description is. */
internal fun ssdpLocation(answer: String): String? = answer.lineSequence()
    .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
    ?.substringAfter(':')
    ?.trim()
    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

/**
 * A Synology NAS from its UPnP device description (DSM serves it at /ssdp/desc-DSM-<interface>.xml):
 * friendly name "MYNAS (DS720+)", model "DS720+", presentation URL "http://192.168.1.50:5000/".
 * Other devices, Synology routers included, give null.
 */
internal fun parseDescription(xml: String, location: URL): FoundNas? {
    fun tag(name: String) = Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL)
        .find(xml)?.groupValues?.get(1)?.trim()?.xmlUnescaped()
    if (tag("manufacturer")?.contains("Synology", ignoreCase = true) != true) return null
    val kind = "${tag("modelType").orEmpty()} ${tag("modelDescription").orEmpty()}"
    if (!kind.contains("NAS", ignoreCase = true)) return null
    val model = tag("modelName").orEmpty()
    val name = tag("friendlyName").orEmpty().removeSuffix("($model)").trim().ifEmpty { model }
    val presentation = tag("presentationURL")?.let { runCatching { URL(it) }.getOrNull() }
    val host = presentation?.host?.ifEmpty { null } ?: location.host
    val port = presentation?.port?.takeIf { it > 0 } ?: location.port.takeIf { it > 0 } ?: DsmEndpoint.DEFAULT_HTTP_PORT
    return FoundNas(name, model, host, port)
}

private fun String.xmlUnescaped() = replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&amp;", "&")
