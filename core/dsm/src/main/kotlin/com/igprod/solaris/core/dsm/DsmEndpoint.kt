package com.igprod.solaris.core.dsm

/** Where DSM answers: host name or IP address, port, and whether the port speaks HTTPS. */
data class DsmEndpoint(val host: String, val port: Int, val https: Boolean) {

    /** The demo NAS ([DemoNas]): answered on the phone, never over the network. */
    val isDemo: Boolean
        get() = host == DemoNas.HOST || host == DemoNas.OLD_HOST

    /** Base URL without a trailing slash, with IPv6 literals in brackets. */
    val baseUrl: String
        get() {
            val name = if (':' in host && !host.startsWith("[")) "[$host]" else host
            return "${if (https) "https" else "http"}://$name:$port"
        }

    companion object {
        /** DSM factory ports; many owners change them (for example 18500 and 18501). */
        const val DEFAULT_HTTP_PORT = 5000
        const val DEFAULT_HTTPS_PORT = 5001
    }
}

/** A NAS address as the owner typed it: the host, and the scheme and port when the text carried them. */
data class TypedAddress(val host: String, val https: Boolean? = null, val port: Int? = null)

/**
 * The host of a typed NAS address, without what a browser's address bar adds: "https://nas.example.com:5001/dsm"
 * gives nas.example.com with HTTPS and port 5001, and "nas.example.com:443" gives the host and port 443. Before
 * 0.4.1 such an address failed before reaching anything, with "Sign-in failed". A host name or an IP address,
 * IPv6 too, comes back as typed.
 */
fun typedAddress(text: String): TypedAddress {
    val trimmed = text.trim()
    val scheme = Regex("^(https?)://", RegexOption.IGNORE_CASE).find(trimmed)
    val rest = (if (scheme != null) trimmed.substring(scheme.value.length) else trimmed)
        .substringBefore('/').substringBefore('?').substringBefore('#')
    val https = scheme?.let { it.groupValues[1].equals("https", ignoreCase = true) }
    // [IPv6]:port, then host:port; a bare IPv6 address has more than one colon and no port.
    val bracketed = Regex("^\\[([0-9A-Fa-f:.%]+)](?::(\\d{1,5}))?$").find(rest)
    val hostPort = Regex("^([^:\\[\\]]+):(\\d{1,5})$").find(rest)
    return when {
        bracketed != null -> TypedAddress(bracketed.groupValues[1], https, bracketed.groupValues[2].toIntOrNull())
        hostPort != null -> TypedAddress(hostPort.groupValues[1], https, hostPort.groupValues[2].toInt())
        else -> TypedAddress(rest, https, null)
    }
}
