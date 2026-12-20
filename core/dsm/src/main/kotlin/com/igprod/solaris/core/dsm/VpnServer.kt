package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.VpnKind
import com.igprod.solaris.core.model.VpnProtocol
import org.json.JSONObject

// VPN Server's Overview, as the package's own page (app/vpn.js) reads it: Settings.Config status_load.
internal const val VPN_STATUS = "SYNO.VPNServer.Settings.Config"

internal fun vpnProtocolsOf(data: JSONObject): List<VpnProtocol> =
    listOf("openvpn" to VpnKind.OpenVPN, "l2tp" to VpnKind.L2TP, "pptp" to VpnKind.PPTP).mapNotNull { (key, kind) ->
        val item = data.optJSONObject(key) ?: return@mapNotNull null
        val enabled = item.optBoolean("serv_enable")
        VpnProtocol(
            kind = kind,
            enabled = enabled,
            running = enabled && item.optBoolean("serv_run"),
            clients = if (enabled) item.optInt("con_count") else 0,
            range = if (enabled) rangeOf(item.optString("serv_ip")) else "",
        )
    }

/** The /24 of the server's address, as the Overview shows it: 10.8.0.0 – 10.8.0.255. */
private fun rangeOf(address: String): String {
    val parts = address.split('.')
    if (parts.size != 4) return address
    val net = parts.take(3).joinToString(".")
    return "$net.0 – $net.255"
}

/** The protocol's name from VPN Server's number (prtltype: 1 PPTP, 2 L2TP, 3 OpenVPN, 0 the system), or its word. */
internal fun vpnProtocolName(raw: String): String = when (raw.trim().lowercase()) {
    "1", "pptp" -> "PPTP"
    "2", "l2tp" -> "L2TP/IPsec"
    "3", "openvpn" -> "OpenVPN"
    "0" -> "System"
    else -> raw.trim()
}
