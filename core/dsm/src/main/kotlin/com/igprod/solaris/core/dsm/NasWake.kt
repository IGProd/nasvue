package com.igprod.solaris.core.dsm

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress

/*
 * Wake-on-LAN: the NAS starts when its network port receives the "magic packet" (six 0xFF bytes, then
 * its MAC address 16 times), if Wake-on-LAN is on in Hardware & Power. The phone learns the MAC
 * addresses while the NAS answers (Info Center > Network), and keeps them for when it is off.
 */

/** DSM's Info Center reads the network ports, with their MAC addresses, from this. */
private const val SYSTEM = "SYNO.Core.System"

/** The ports Wake-on-LAN tools send to: 9 ("discard") and 7 ("echo"). */
private val WakePorts = listOf(9, 7)

private const val MAC_BYTES = 6
private const val MAC_REPEATS = 16

/** The MAC address of each network port of the NAS, as "00:11:32:AA:BB:CC". */
suspend fun DsmClient.macAddresses(): List<String> = macsOf(call(SYSTEM, "info", 1, mapOf("type" to "network")).optJSONArray("nif"))

internal fun macsOf(ports: JSONArray?): List<String> = buildList {
    if (ports == null) return@buildList
    for (i in 0 until ports.length()) {
        val mac = normalizedMac(ports.optJSONObject(i)?.optString("mac").orEmpty()) ?: continue
        if (mac !in this) add(mac)
    }
}

/** [text] as "00:11:32:AA:BB:CC", or null when it is not a MAC address (or all zeros). */
fun normalizedMac(text: String): String? {
    val hex = text.filter { it.isLetterOrDigit() }.uppercase()
    if (hex.length != MAC_BYTES * 2 || hex.any { it !in '0'..'9' && it !in 'A'..'F' } || hex.all { it == '0' }) return null
    return hex.chunked(2).joinToString(":")
}

/** The magic packet that wakes the port with [mac]. */
fun magicPacket(mac: String): ByteArray {
    val bytes = requireNotNull(normalizedMac(mac)) { "Not a MAC address" }.split(':').map { it.toInt(16).toByte() }
    return ByteArray(MAC_BYTES) { 0xFF.toByte() } + ByteArray(MAC_BYTES * MAC_REPEATS) { bytes[it % MAC_BYTES] }
}

/** The MAC addresses each saved NAS had when it last answered, kept on this phone only. */
internal class NasWake(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun macs(nasId: String): List<String> = prefs.getString(nasId, null)?.split(',')?.mapNotNull(::normalizedMac).orEmpty()

    fun save(nasId: String, macs: List<String>) {
        if (macs != macs(nasId)) prefs.edit().putString(nasId, macs.joinToString(",")).apply()
    }

    fun forget(nasId: String) {
        prefs.edit().remove(nasId).apply()
    }

    companion object {
        private const val FILE = "wake"

        /**
         * Sends the magic packet of each of [macs] on the phone's network: to every IPv4 broadcast
         * address of the network the phone uses, to 255.255.255.255, and to [host] (the NAS's saved
         * address), which reaches it from outside when the router forwards the port. Throws when the
         * phone could not send a single one.
         */
        suspend fun send(context: Context, macs: List<String>, host: String) = withContext(Dispatchers.IO) {
            val targets = buildList {
                addAll(broadcasts(context))
                add(InetAddress.getByName("255.255.255.255"))
                runCatching { InetAddress.getByName(host) }.getOrNull()?.let(::add)
            }.distinct()
            var sent = 0
            var failure: Exception? = null
            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (mac in macs) {
                    val packet = magicPacket(mac)
                    for (target in targets) {
                        for (port in WakePorts) {
                            try {
                                socket.send(DatagramPacket(packet, packet.size, target, port))
                                sent++
                            } catch (e: IOException) {
                                failure = e
                            }
                        }
                    }
                }
            }
            if (sent == 0) throw failure ?: IOException("No network")
        }

        /** The IPv4 broadcast address of each network of the link the phone uses now. */
        private fun broadcasts(context: Context): List<InetAddress> {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
            val link = manager.activeNetwork?.let(manager::getLinkProperties) ?: return emptyList()
            return link.linkAddresses.mapNotNull { address ->
                val ip = address.address as? Inet4Address ?: return@mapNotNull null
                broadcastOf(ip.address, address.prefixLength)?.let(InetAddress::getByAddress)
            }
        }
    }
}

/** The broadcast address of [ip] in a network of [prefix] bits; null for a single host or a point-to-point link. */
internal fun broadcastOf(ip: ByteArray, prefix: Int): ByteArray? {
    if (ip.size != 4 || prefix !in 1..30) return null
    val value = ip.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
    val broadcast = value or ((1 shl (32 - prefix)) - 1)
    return ByteArray(4) { (broadcast ushr (24 - 8 * it)).toByte() }
}
