package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DhcpClient
import com.igprod.solaris.core.model.DhcpInterface
import com.igprod.solaris.core.model.DhcpReservation
import com.igprod.solaris.core.model.DhcpSubnet
import org.json.JSONArray
import org.json.JSONObject

// DHCP Server's calls and fields, as the package's own page (ui/dhcp.js) sends and reads them.
private const val DHCP = "SYNO.Network.DHCPServer"
private const val DHCP_CLIENTS = "SYNO.Network.DHCPServer.ClientList"
private const val DHCP_RESERVATIONS = "SYNO.Network.DHCPServer.Reservation"
private const val ETHERNET = "SYNO.Core.Network.Ethernet"
private const val BOND = "SYNO.Core.Network.Bond"

/** The wired interfaces the package lists: Ethernet ports and bonds, with or without Open vSwitch. */
private val WIRED = listOf("eth", "ovs_eth", "bond", "ovs_bond")

/**
 * Every wired interface with its IPv4 DHCP server, the devices it lent an address to and the addresses
 * it keeps, read the way the package's server list and client list read them.
 */
suspend fun DsmClient.dhcpServer(): List<DhcpInterface> {
    if (newest(DHCP) == null) throw DsmError.Unsupported(DHCP)
    val lists = compound(listOf(DsmCall(BOND, "list", 1), DsmCall(ETHERNET, "list", 1)))
    if (lists.all { it.isFailure }) lists.first().getOrThrow()
    val names = lists.flatMap { answer -> answer.getOrNull()?.optJSONArray(LIST_DATA).objects().map { it.optString("ifname") } ?: emptyList() }
        .filter { name -> WIRED.any { name.startsWith(it) } }
        .distinct()
    if (names.isEmpty()) return emptyList()
    val answers = compound(
        names.flatMap { name ->
            val interfaceOf = mapOf("ifname" to name)
            listOf(DsmCall(DHCP, "get", 4, interfaceOf), DsmCall(DHCP_CLIENTS, "list", 2, interfaceOf), DsmCall(DHCP_RESERVATIONS, "get", 3, interfaceOf))
        },
    )
    val servers = names.indices.map { answers[it * 3] }
    if (servers.all { it.isFailure }) servers.first().getOrThrow()
    return names.mapIndexedNotNull { i, name ->
        val server = servers[i].getOrNull() ?: return@mapIndexedNotNull null
        dhcpInterfaceOf(name, server, answers[i * 3 + 1].getOrNull(), answers[i * 3 + 2].getOrNull())
    }
}

/** Turns the DHCP server of [ifname] on or off, as the server list's Enable and Disable button does. */
suspend fun DsmClient.setDhcpServer(ifname: String, enabled: Boolean) {
    call(DHCP, "set", 3, mapOf("ifname" to ifname, "enable" to enabled))
}

/** Clears the leases of [macs] from the client list, as its Clear button does (IPv4). */
suspend fun DsmClient.clearDhcpClients(macs: List<String>) {
    call(DHCP_CLIENTS, "delete_devices", 1, mapOf("ipv4" to RawParam(JSONArray(macs).toString())))
}

internal fun dhcpInterfaceOf(ifname: String, server: JSONObject, clients: JSONObject?, reservations: JSONObject?): DhcpInterface {
    val v4 = server.optJSONObject("ipv4") ?: JSONObject()
    return DhcpInterface(
        ifname = ifname,
        enabled = v4.optBoolean("enable"),
        primaryDns = v4.optString("pdns"),
        secondaryDns = v4.optString("sdns"),
        subnets = v4.optJSONArray("subnetList").objects().map { subnet ->
            DhcpSubnet(
                start = subnet.optString("startip"),
                end = subnet.optString("endip"),
                netmask = subnet.optString("netmask"),
                gateway = subnet.optString("gateway"),
                active = subnet.optBoolean("activated"),
                leaseSeconds = subnet.optLong("leasetime").takeIf { it > 0 },
            )
        },
        clients = clients?.optJSONObject("clientList")?.optJSONArray("ipv4").objects().map { client ->
            DhcpClient(client.optString("clid"), client.optString("ip"), client.optString("hostname"), client.optString("expire"))
        },
        reservations = reservations?.optJSONObject("reservationList")?.optJSONArray("ipv4").objects().map { kept ->
            DhcpReservation(kept.optString("clid").ifBlank { kept.optString("mac") }, kept.optString("ip"), kept.optString("hostname"))
        },
    )
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
