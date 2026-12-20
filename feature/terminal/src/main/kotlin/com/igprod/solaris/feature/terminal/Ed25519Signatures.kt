package com.igprod.solaris.feature.terminal

import com.google.crypto.tink.subtle.Ed25519Verify
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.InvalidParameterException
import java.security.PrivateKey
import java.security.Provider
import java.security.PublicKey
import java.security.Security
import java.security.SignatureException
import java.security.SignatureSpi

/**
 * Ed25519 signature checks for any Ed25519 public key, as a security provider. When the phone's key factories do not
 * take a NAS's ssh-ed25519 host key, the SSH library reads it with its own key class, then asks the phone for an
 * "Ed25519" signature, and the phone's providers refuse that class ("No installed provider supports this key").
 * This provider takes any X.509 Ed25519 key, so the host key's signature is checked; it uses Tink, which the SSH
 * library already brings. It only verifies: Nasvue signs nothing with Ed25519.
 */
internal object Ed25519Signatures {

    const val NAME = "Nasvue Ed25519"

    /** Adds the provider once, after the phone's own, which still check the keys they take. */
    fun install() {
        if (Security.getProvider(NAME) == null) Security.addProvider(Ed25519Provider())
    }

    /** The 32 bytes of an X.509 Ed25519 public key (OID 1.3.101.112), or null when [key] is not one. */
    fun raw(key: PublicKey): ByteArray? {
        val encoded = key.encoded ?: return null
        if (encoded.size != X509_PREFIX.size + KEY_SIZE) return null
        if (!encoded.copyOfRange(0, X509_PREFIX.size).contentEquals(X509_PREFIX)) return null
        return encoded.copyOfRange(X509_PREFIX.size, encoded.size)
    }

    private class Ed25519Provider : Provider(NAME, 1.0, "Ed25519 signature checks for SSH host keys") {
        init {
            // The service makes its checker itself, so nothing is looked up by class name (R8 renames classes).
            putService(
                object : Provider.Service(this, "Signature", "Ed25519", Verifier::class.java.name, listOf("EdDSA", "1.3.101.112", "OID.1.3.101.112"), null) {
                    override fun newInstance(constructorParameter: Any?): Any = Verifier()
                },
            )
        }
    }

    private class Verifier : SignatureSpi() {
        private var check: Ed25519Verify? = null
        private val data = ByteArrayOutputStream()

        override fun engineInitVerify(publicKey: PublicKey) {
            val raw = raw(publicKey) ?: throw InvalidKeyException("Not an Ed25519 public key")
            check = Ed25519Verify(raw)
            data.reset()
        }

        override fun engineInitSign(privateKey: PrivateKey): Unit = throw InvalidKeyException("Ed25519 signing is not offered")

        override fun engineUpdate(b: Byte) = data.write(b.toInt())

        override fun engineUpdate(b: ByteArray, off: Int, len: Int) = data.write(b, off, len)

        override fun engineSign(): ByteArray = throw SignatureException("Ed25519 signing is not offered")

        override fun engineVerify(sigBytes: ByteArray): Boolean {
            val verify = check ?: throw SignatureException("Not set up for a key")
            return try {
                verify.verify(sigBytes, data.toByteArray())
                true
            } catch (e: GeneralSecurityException) {
                false
            } finally {
                data.reset()
            }
        }

        @Deprecated("Replaced by engineSetParameter(AlgorithmParameterSpec)")
        override fun engineSetParameter(param: String?, value: Any?): Unit = throw InvalidParameterException("No parameters")

        @Deprecated("Replaced by engineGetParameters()")
        override fun engineGetParameter(param: String?): Any = throw InvalidParameterException("No parameters")
    }

    /** SubjectPublicKeyInfo of an Ed25519 key, up to the key's 32 bytes. */
    private val X509_PREFIX = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00)
    private const val KEY_SIZE = 32
}
