package com.igprod.solaris.core.dsm

import android.annotation.SuppressLint
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** What the owner sees before trusting the certificate of their NAS. */
data class CertificateInfo(
    /** SHA-256 of the DER certificate, lowercase hex without separators. */
    val sha256: String,
    val subject: String,
    val issuer: String,
    /** End of validity, epoch milliseconds. */
    val validUntil: Long,
)

/**
 * HTTPS trust for one NAS. A certificate passes when the phone trusts it for the host name (public
 * CA), or when it is exactly the certificate the owner trusted before, pinned by SHA-256. Anything
 * else fails, so a changed certificate is reported to the owner instead of silently accepted.
 */
internal class NasTrust(private val pinnedSha256: String?) {

    /** Leaf certificate of the last handshake, shown when the owner is asked to trust it. */
    @Volatile
    private var lastLeaf: X509Certificate? = null

    private val platform: X509TrustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers
        .filterIsInstance<X509TrustManager>()
        .first()

    // The platform decides, except for the one certificate the owner pinned: nothing passes unchecked.
    @SuppressLint("CustomX509TrustManager")
    private val trustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            platform.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            val leaf = chain.firstOrNull() ?: throw CertificateException("Empty certificate chain")
            lastLeaf = leaf
            if (pinnedSha256 != null && leaf.sha256() == pinnedSha256) return
            platform.checkServerTrusted(chain, authType)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = platform.acceptedIssuers
    }

    val socketFactory: SSLSocketFactory =
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }.socketFactory

    /** The host name must match, except for the exact certificate the owner pinned (NAS reached by IP). */
    val hostnameVerifier = HostnameVerifier { hostname, session ->
        val leaf = runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
        (pinnedSha256 != null && leaf != null && leaf.sha256() == pinnedSha256) ||
            HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
    }

    fun lastCertificate(): CertificateInfo? = lastLeaf?.let {
        CertificateInfo(it.sha256(), it.subjectX500Principal.name, it.issuerX500Principal.name, it.notAfter.time)
    }
}

/**
 * True for the exact certificate the owner trusted for this NAS (pinned by SHA-256): the in-app DSM
 * window accepts it like the app's own calls do, and nothing else the phone does not trust.
 */
fun SavedNas.trusts(certificate: X509Certificate): Boolean = certificateSha256 != null && certificate.sha256() == certificateSha256

/**
 * True when a NAS saved at [endpoint] had a certificate this phone trusted by itself (a public CA, so nothing pinned).
 * A certificate the phone does not trust there now is a change, shown as one, like a change of a pinned certificate:
 * someone on the network may be presenting their own.
 */
fun List<SavedNas>.trustedByPhoneAt(endpoint: DsmEndpoint): Boolean = endpoint.https && any {
    it.certificateSha256 == null && it.endpoint.https && it.endpoint.port == endpoint.port &&
        it.endpoint.host.equals(endpoint.host, ignoreCase = true)
}

internal fun X509Certificate.sha256(): String =
    MessageDigest.getInstance("SHA-256").digest(encoded).joinToString("") { "%02x".format(it) }
