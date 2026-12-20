package com.igprod.solaris.core.model

/** What the Network screen shows: the links of the NAS and the services that reach it from outside. */
data class NasNetwork(
    val interfaces: List<NetInterface>,
    /** QuickConnect on or off; null when the NAS did not say (the account may not read it). */
    val quickConnect: Boolean? = null,
    /** The QuickConnect ID, when QuickConnect has one. */
    val quickConnectId: String = "",
    /** DDNS records; null when the NAS did not say. */
    val ddns: List<DdnsRecord>? = null,
    val firewall: Boolean? = null,
    /** The firewall profile in use ("default"). */
    val firewallProfile: String = "",
    /** Rules of the reverse proxy; null when the NAS did not say. */
    val proxyRules: Int? = null,
    /** Who is connected to VPN Server now; null when the package is not installed or not running. */
    val vpn: List<VpnConnection>? = null,
    /** VPN Server's protocols, on or off; null when the NAS did not say. */
    val vpnProtocols: List<VpnProtocol>? = null,
) {
    val connected: Boolean get() = interfaces.any { it.connected }
}

/** A network interface: a LAN port, a bond, Wi-Fi, PPPoE… */
data class NetInterface(
    /** DSM's name: eth0, bond0, ovs_eth0, wlan0, pppoe. */
    val name: String,
    /** DSM's kind: lan, bond, ovs, wlan, pppoe… */
    val type: String,
    val connected: Boolean,
    /** IPv4 address; empty when it has none. */
    val ip: String,
    val mask: String,
    /** Link speed in Mbit/s; 0 when unknown or down. */
    val speedMbps: Int,
    /** The address comes from DHCP. */
    val dhcp: Boolean,
) {
    val wireless: Boolean get() = type == "wlan" || name.startsWith("wlan")
}

/** A DDNS record: a host name that follows the NAS's public address. */
data class DdnsRecord(
    val host: String,
    val provider: String,
    /** DSM's word: service_ddns_normal, service_ddns_error…, empty while it is checked. */
    val status: String,
    val enabled: Boolean,
    /** The account at the provider; empty for Synology's own. */
    val username: String = "",
) {
    val working: Boolean get() = enabled && status.endsWith("normal")
}

/** A device connected to VPN Server. */
data class VpnConnection(
    val id: String,
    val user: String,
    /** Where it connects from (its public address). */
    val from: String,
    /** The address VPN Server gave it. */
    val address: String,
    /** The protocol's name: OpenVPN, L2TP/IPsec, PPTP (VPN Server gives its number, prtltype). */
    val protocol: String,
    /** How long it has been connected, in seconds (login_time, which VPN Server's page shows as an uptime); null when unknown. */
    val seconds: Long? = null,
)
