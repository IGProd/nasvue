package com.igprod.solaris.core.model

/** A certificate of the NAS, as Control Panel > Security > Certificate lists it. */
data class NasCertificate(
    val id: String,
    /** The owner's own description; may be empty. */
    val description: String,
    /** The certificate DSM uses for every service not given another one. */
    val isDefault: Boolean,
    val commonName: String,
    /** The other names it covers (subject alternative names), without [commonName]. */
    val alternativeNames: List<String>,
    /** Who signed it: its common name and organisation ("R11", "Let's Encrypt"). */
    val issuer: String,
    val issuerOrganization: String,
    /** Seconds since 1970 when it expires; null when DSM's date could not be read. */
    val expires: Long?,
    /** Let's Encrypt (or another automatic issuer) can renew it in place. */
    val renewable: Boolean,
    val selfSigned: Boolean,
    /** DSM found it damaged (a missing key or file). */
    val broken: Boolean,
    val services: List<CertificateService>,
) {
    val letsEncrypt: Boolean get() = issuerOrganization.equals("Let's Encrypt", ignoreCase = true)

    /** DSM renews it in place: Let's Encrypt's, and DSM's own self-signed ones. Others need a new request. */
    val canRenew: Boolean get() = renewable || selfSigned || letsEncrypt
}

/**
 * A service that uses a certificate (DSM's web pages, a package, VPN Server...). [json] is DSM's own
 * description of it: it goes back to DSM as is when the service changes certificate.
 */
data class CertificateService(val name: String, val key: String, val json: String)
