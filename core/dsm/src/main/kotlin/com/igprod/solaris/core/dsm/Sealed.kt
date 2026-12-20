package com.igprod.solaris.core.dsm

import org.json.JSONObject
import java.math.BigInteger
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * DSM's own protection of secrets sent through its web API (SYNO.API.Encryption), as its web pages
 * use it for passwords: the parameters travel AES-encrypted with a random passphrase (OpenSSL's
 * salted format), and the passphrase travels RSA-encrypted with the NAS's key. A password set from
 * the app stays unreadable on the network even when DSM is reached over HTTP.
 */

private const val ENCRYPTION = "SYNO.API.Encryption"

/** DSM's passphrase length; its RSA key (4096 bits) holds at most this much in one PKCS #1 block. */
private const val PASSPHRASE_LENGTH = 501
private const val PKCS1_OVERHEAD = 11
private const val RSA_EXPONENT = 0x10001L
private val PassphraseChars = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ~!@#$%^&*()_+-/".toCharArray()

/** A parameter sent as it is, without the JSON encoding of JSON-format APIs. */
internal class RawParam(val text: String)

/**
 * [params] of a call to [api], sealed for the NAS: one parameter, named by DSM, that only the NAS can
 * open. The values inside are written as [api] reads its parameters.
 */
internal suspend fun DsmClient.sealed(api: String, params: Map<String, Any>): Map<String, Any> {
    val json = apis()[api]?.jsonRequests ?: throw DsmError.Unsupported(api)
    val info = call(ENCRYPTION, "getinfo", 1, mapOf("format" to "module"))
    val cipherKey = info.optString("cipherkey").ifEmpty { throw DsmError.NotDsm("no cipher key") }
    val cipherToken = info.optString("ciphertoken").ifEmpty { throw DsmError.NotDsm("no cipher token") }
    val modulus = BigInteger(info.optString("public_key").ifEmpty { throw DsmError.NotDsm("no public key") }, 16)
    val inner = params.mapValues { (_, value) -> encodeValue(value, json) } + (cipherToken to info.opt("server_time").toString())
    return mapOf(cipherKey to RawParam(seal(inner, modulus)))
}

/** The sealed text DSM reads: `{"rsa": passphrase under the NAS key, "aes": the parameters under the passphrase}`. */
internal fun seal(params: Map<String, String>, modulus: BigInteger, random: SecureRandom = SecureRandom()): String {
    val length = minOf(PASSPHRASE_LENGTH, modulus.bitLength() / 8 - PKCS1_OVERHEAD)
    val passphrase = String(CharArray(length) { PassphraseChars[random.nextInt(PassphraseChars.size)] }).toByteArray()
    val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, BigInteger.valueOf(RSA_EXPONENT)))
    val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply { init(Cipher.ENCRYPT_MODE, key) }.doFinal(passphrase)
    val form = params.entries.joinToString("&") { (name, value) -> "${URLEncoder.encode(name, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}" }
    val aes = opensslEncrypt(passphrase, form.toByteArray(), random)
    return JSONObject().put("rsa", base64(rsa)).put("aes", base64(aes)).toString()
}

/** AES-256-CBC as `openssl enc -salt` writes it: "Salted__", the salt, then the cipher text; key and IV from MD5 rounds. */
internal fun opensslEncrypt(passphrase: ByteArray, plain: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
    val keyAndIv = keyAndIv(passphrase, salt)
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyAndIv, 0, KEY_BYTES, "AES"), IvParameterSpec(keyAndIv, KEY_BYTES, IV_BYTES))
    return "Salted__".toByteArray() + salt + cipher.doFinal(plain)
}

/** OpenSSL's EVP_BytesToKey with MD5 and one round: the 32-byte key, then the 16-byte IV. */
internal fun keyAndIv(passphrase: ByteArray, salt: ByteArray): ByteArray {
    val out = ByteArray(KEY_BYTES + IV_BYTES)
    var filled = 0
    var previous = ByteArray(0)
    while (filled < out.size) {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(previous)
        md5.update(passphrase)
        md5.update(salt)
        previous = md5.digest()
        val take = minOf(previous.size, out.size - filled)
        previous.copyInto(out, filled, 0, take)
        filled += take
    }
    return out
}

/** Standard Base64 with padding; java.util.Base64 needs Android 8, the app runs from Android 7. */
internal fun base64(bytes: ByteArray): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    val out = StringBuilder((bytes.size + 2) / 3 * 4)
    for (at in bytes.indices step 3) {
        val chunk = (bytes[at].toInt() and 0xFF shl 16) or
            ((bytes.getOrNull(at + 1)?.toInt() ?: 0) and 0xFF shl 8) or
            ((bytes.getOrNull(at + 2)?.toInt() ?: 0) and 0xFF)
        val count = minOf(3, bytes.size - at)
        for (digit in 0..3) {
            out.append(if (digit <= count) alphabet[chunk shr (18 - 6 * digit) and 0x3F] else '=')
        }
    }
    return out.toString()
}

private const val SALT_BYTES = 8
private const val KEY_BYTES = 32
private const val IV_BYTES = 16
