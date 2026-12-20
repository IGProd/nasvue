package com.igprod.solaris.core.dsm

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A NAS saved on this phone, with the DSM account the app signs in with. */
data class SavedNas(
    /** Stays the same when the owner changes the address or the account. */
    val id: String,
    val endpoint: DsmEndpoint,
    val account: String,
    val name: String,
    val model: String,
    val bays: Int,
    /** SHA-256 of the HTTPS certificate the owner trusted; null when the phone trusts it already. */
    val certificateSha256: String?,
)

/**
 * Keeps the NAS saved on this phone in private preferences, and which of them the app shows.
 * Passwords and DSM device tokens are encrypted with an AES key that never leaves the Android
 * Keystore, and nothing is sent anywhere but the NAS each belongs to.
 */
internal class NasAccountStore(context: Context) {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    init {
        migrate()
    }

    /** Every saved NAS, in the order they were added. */
    fun all(): List<SavedNas> = prefs.getString(ACCOUNTS, null)?.let(::decodeAccounts).orEmpty()

    /** The NAS the app shows; null when none is saved. */
    fun active(): SavedNas? {
        val all = all()
        val id = prefs.getString(ACTIVE, null)
        return all.firstOrNull { it.id == id } ?: all.firstOrNull()
    }

    fun password(id: String): String? = prefs.getString(PASSWORD + id, null)?.let(SecretBox::open)

    /** True while the phone keeps the password of [id]; false once the owner signed out of it. */
    fun hasPassword(id: String): Boolean = prefs.contains(PASSWORD + id)

    /** Signing out: forgets the password of [id], and keeps the NAS, its account and its DSM device token. */
    fun forgetPassword(id: String) {
        prefs.edit().remove(PASSWORD + id).apply()
    }

    /** The account of [id] has a new password, set from the app: the phone signs in with it from now on. */
    fun updatePassword(id: String, password: String) {
        prefs.edit().putString(PASSWORD + id, SecretBox.seal(password)).apply()
    }

    fun deviceId(id: String): String? = prefs.getString(DEVICE_ID + id, null)?.let(SecretBox::open)

    /** Adds [nas], or replaces the saved NAS with its id, and makes it the one the app shows. */
    @Synchronized
    fun save(nas: SavedNas, password: String, deviceId: String?) {
        val all = all()
        val next = if (all.any { it.id == nas.id }) all.map { if (it.id == nas.id) nas else it } else all + nas
        val edit = prefs.edit()
            .putString(ACCOUNTS, encodeAccounts(next))
            .putString(ACTIVE, nas.id)
            .putString(PASSWORD + nas.id, SecretBox.seal(password))
        if (deviceId != null) edit.putString(DEVICE_ID + nas.id, SecretBox.seal(deviceId)) else edit.remove(DEVICE_ID + nas.id)
        edit.apply()
    }

    fun activate(id: String) {
        prefs.edit().putString(ACTIVE, id).apply()
    }

    @Synchronized
    fun updateIdentity(id: String, name: String, model: String, bays: Int) {
        val next = all().map { if (it.id == id) it.copy(name = name, model = model, bays = bays) else it }
        prefs.edit().putString(ACCOUNTS, encodeAccounts(next)).apply()
    }

    fun updateDeviceId(id: String, deviceId: String) {
        prefs.edit().putString(DEVICE_ID + id, SecretBox.seal(deviceId)).apply()
    }

    /** Forgets [id] with its password and device token; when the app showed it, the first other NAS takes its place. */
    @Synchronized
    fun remove(id: String) {
        val rest = all().filter { it.id != id }
        val edit = prefs.edit()
            .putString(ACCOUNTS, encodeAccounts(rest))
            .remove(PASSWORD + id)
            .remove(DEVICE_ID + id)
        if (prefs.getString(ACTIVE, null) == id) {
            rest.firstOrNull()?.let { edit.putString(ACTIVE, it.id) } ?: edit.remove(ACTIVE)
        }
        edit.apply()
    }

    /** Versions before several NAS kept one under flat keys: it becomes the first of the list. */
    private fun migrate() {
        val host = prefs.getString(OLD_HOST, null) ?: return
        val account = prefs.getString(OLD_ACCOUNT, null)
        val edit = prefs.edit()
        if (account != null && prefs.getString(ACCOUNTS, null) == null) {
            val nas = SavedNas(
                id = newId(),
                endpoint = DsmEndpoint(host, prefs.getInt(OLD_PORT, DsmEndpoint.DEFAULT_HTTPS_PORT), prefs.getBoolean(OLD_HTTPS, true)),
                account = account,
                name = prefs.getString(OLD_NAME, null).orEmpty(),
                model = prefs.getString(OLD_MODEL, null).orEmpty(),
                bays = prefs.getInt(OLD_BAYS, 0),
                certificateSha256 = prefs.getString(OLD_CERTIFICATE, null),
            )
            edit.putString(ACCOUNTS, encodeAccounts(listOf(nas))).putString(ACTIVE, nas.id)
            // Sealed with the same Keystore key: the secrets move as they are.
            prefs.getString(OLD_PASSWORD, null)?.let { edit.putString(PASSWORD + nas.id, it) }
            prefs.getString(OLD_DEVICE_ID, null)?.let { edit.putString(DEVICE_ID + nas.id, it) }
        }
        OLD_KEYS.forEach(edit::remove)
        edit.apply()
    }

    companion object {
        /** A new [SavedNas.id]. */
        fun newId(): String = UUID.randomUUID().toString()

        private const val FILE = "nas_account"
        private const val ACCOUNTS = "accounts"
        private const val ACTIVE = "active"
        private const val PASSWORD = "password."
        private const val DEVICE_ID = "device_id."

        private const val OLD_HOST = "host"
        private const val OLD_PORT = "port"
        private const val OLD_HTTPS = "https"
        private const val OLD_ACCOUNT = "account"
        private const val OLD_NAME = "name"
        private const val OLD_MODEL = "model"
        private const val OLD_BAYS = "bays"
        private const val OLD_CERTIFICATE = "certificate_sha256"
        private const val OLD_PASSWORD = "password"
        private const val OLD_DEVICE_ID = "device_id"
        private val OLD_KEYS = listOf(
            OLD_HOST, OLD_PORT, OLD_HTTPS, OLD_ACCOUNT, OLD_NAME, OLD_MODEL, OLD_BAYS, OLD_CERTIFICATE, OLD_PASSWORD, OLD_DEVICE_ID,
        )
    }
}

/** The saved NAS as JSON (no secrets: those stay sealed under their own keys). */
internal fun encodeAccounts(accounts: List<SavedNas>): String = JSONArray(
    accounts.map { nas ->
        JSONObject()
            .put("id", nas.id)
            .put("host", nas.endpoint.host)
            .put("port", nas.endpoint.port)
            .put("https", nas.endpoint.https)
            .put("account", nas.account)
            .put("name", nas.name)
            .put("model", nas.model)
            .put("bays", nas.bays)
            .also { json -> nas.certificateSha256?.let { json.put("certificate_sha256", it) } }
    },
).toString()

/** What [encodeAccounts] wrote; entries without an id, address or account are skipped. */
internal fun decodeAccounts(text: String): List<SavedNas> {
    val array = try {
        JSONArray(text)
    } catch (_: JSONException) {
        return emptyList()
    }
    return (0 until array.length()).mapNotNull { i ->
        val json = array.optJSONObject(i) ?: return@mapNotNull null
        val id = json.optString("id").ifEmpty { return@mapNotNull null }
        val host = json.optString("host").ifEmpty { return@mapNotNull null }
        val account = json.optString("account").ifEmpty { return@mapNotNull null }
        SavedNas(
            id = id,
            endpoint = DsmEndpoint(host, json.optInt("port", DsmEndpoint.DEFAULT_HTTPS_PORT), json.optBoolean("https", true)),
            account = account,
            name = json.optString("name"),
            model = json.optString("model"),
            bays = json.optInt("bays"),
            certificateSha256 = json.optString("certificate_sha256").ifEmpty { null },
        )
    }
}

/** AES-256-GCM with a key kept in the Android Keystore; a sealed value is Base64 of IV then ciphertext. */
private object SecretBox {
    private const val KEY_ALIAS = "solaris.nas.secrets"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    /** Null when the value cannot be opened (for example data restored onto another phone). */
    fun open(sealed: String): String? = runCatching {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()

    @Synchronized
    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }
}
