package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.CertificateService
import com.igprod.solaris.core.model.NasCertificate
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CRT = "SYNO.Core.Certificate.CRT"
private const val LETS_ENCRYPT = "SYNO.Core.Certificate.LetsEncrypt"
private const val LETS_ENCRYPT_ACCOUNT = "SYNO.Core.Certificate.LetsEncrypt.Account"
private const val CERTIFICATE_SERVICE = "SYNO.Core.Certificate.Service"

/** Let's Encrypt checks the domain from the internet: DSM's page waits up to six minutes. */
private const val LETS_ENCRYPT_TIMEOUT_MS = 360_000

/** The NAS's certificates, the default one first. */
suspend fun DsmClient.certificates(): List<NasCertificate> = certificatesOf(call(CRT, "list", 1))

/**
 * Asks Let's Encrypt for a certificate of [domain] and its [aliases] ("*.example.com" too), with
 * [email] for Let's Encrypt's notices. [replacing] puts it in place of that certificate. Port 80 of
 * the NAS must answer from the internet, as DSM's page says.
 */
suspend fun DsmClient.createLetsEncrypt(domain: String, aliases: List<String>, email: String, description: String, asDefault: Boolean, replacing: String? = null) {
    call(LETS_ENCRYPT, "create", 1, letsEncryptParams(domain, aliases, email, description, asDefault, replacing), LETS_ENCRYPT_TIMEOUT_MS)
}

/** The e-mail addresses used with Let's Encrypt before, to offer them again. */
suspend fun DsmClient.letsEncryptEmails(): List<String> =
    call(LETS_ENCRYPT_ACCOUNT, "list", 1).optJSONArray("email").objects().mapNotNull { it.optString("contact").ifEmpty { null } }

/** Renews [certificate] now: Let's Encrypt's through Let's Encrypt, DSM's own self-signed ones by DSM. */
suspend fun DsmClient.renewCertificate(certificate: NasCertificate) {
    val api = if (certificate.letsEncrypt) LETS_ENCRYPT else CRT
    call(api, "renew", 1, mapOf("id" to certificate.id, "force" to true), LETS_ENCRYPT_TIMEOUT_MS)
}

/** Changes the description of [id], and makes it the default certificate when [asDefault]. */
suspend fun DsmClient.saveCertificate(id: String, description: String, asDefault: Boolean) {
    call(CRT, "set", 1, buildMap {
        put("id", id)
        put("desc", description)
        if (asDefault) put("as_default", true)
    })
}

/** Deletes [id]. DSM may restart its web server, which drops the connection for a moment. */
suspend fun DsmClient.deleteCertificate(id: String) {
    call(CRT, "delete", 1, mapOf("ids" to listOf(id)))
}

/** Gives [service] the certificate [to] in place of [from]. DSM may restart its web server. */
suspend fun DsmClient.assignCertificate(service: CertificateService, from: String, to: String) {
    call(CERTIFICATE_SERVICE, "set", 1, mapOf("settings" to listOf(serviceSetting(service, from, to))))
}

/** `LetsEncrypt create`, as DSM's page sends it: the domain and its aliases in one text, split by ";". */
internal fun letsEncryptParams(domain: String, aliases: List<String>, email: String, description: String, asDefault: Boolean, replacing: String?): Map<String, Any> = buildMap {
    replacing?.let { put("id", it) }
    put("desc", description.trim())
    if (asDefault) put("as_default", true)
    put("domain_name", (listOf(domain.trim()) + aliases.map(String::trim).filter(String::isNotEmpty)).joinToString(";"))
    put("email", email.trim())
}

/** One change of `Certificate.Service set`: DSM's description of the service, its old and new certificate. */
internal fun serviceSetting(service: CertificateService, from: String, to: String): Map<String, Any> =
    mapOf("service" to JSONObject(service.json), "old_id" to from, "id" to to)

/** `CRT list`: `certificates` with their subject, issuer, dates and the services that use each. */
internal fun certificatesOf(data: JSONObject): List<NasCertificate> =
    data.optJSONArray("certificates").objects()
        .mapNotNull { item ->
            val id = item.optString("id").ifEmpty { return@mapNotNull null }
            val subject = item.optJSONObject("subject") ?: JSONObject()
            val issuer = item.optJSONObject("issuer") ?: JSONObject()
            val common = subject.optString("common_name")
            NasCertificate(
                id = id,
                description = item.optString("desc"),
                isDefault = item.optBoolean("is_default"),
                commonName = common,
                alternativeNames = subject.optJSONArray("sub_alt_name").strings().filter { it.isNotEmpty() && !it.equals(common, ignoreCase = true) },
                issuer = issuer.optString("common_name"),
                issuerOrganization = issuer.optString("organization"),
                expires = certificateDate(item.optString("valid_till")),
                renewable = item.optBoolean("renewable"),
                // DSM's own self-signed certificates carry their CA: DSM renews those in place too.
                selfSigned = item.has("self_signed_cacrt_info"),
                broken = item.optBoolean("is_broken"),
                services = item.optJSONArray("services").objects().map { service ->
                    CertificateService(
                        name = service.optString("display_name").ifEmpty { service.optString("service") },
                        key = service.optString("subscriber") + "_" + service.optString("service"),
                        json = service.toString(),
                    )
                },
            )
        }
        .sortedWith(compareByDescending<NasCertificate> { it.isDefault }.thenBy { it.commonName.lowercase() })

/** DSM's dates of a certificate, as OpenSSL writes them: "Mar  4 08:12:01 2027 GMT". */
internal fun certificateDate(text: String): Long? = runCatching {
    LocalDateTime.parse(text.trim().replace(Regex("\\s+"), " ").removeSuffix(" GMT"), CertificateDate).toEpochSecond(ZoneOffset.UTC)
}.getOrNull()

private val CertificateDate = DateTimeFormatter.ofPattern("MMM d HH:mm:ss yyyy", Locale.US)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
