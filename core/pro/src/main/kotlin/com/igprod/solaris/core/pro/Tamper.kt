package com.igprod.solaris.core.pro

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import android.content.pm.Signature as ApkSignature
import java.security.Signature as RsaSignature

/**
 * Checks that keep a cracked copy of Nasvue from unlocking Pro. Each one is skipped while the build
 * does not know the owner's value (debug builds, or before Play Console gives it):
 * - the APK is signed with Nasvue's app signing key ([BuildConfig.SIGNING_SHA256], release builds only),
 *   and a release build is not debuggable;
 * - Google Play signed the purchase ([BuildConfig.PLAY_LICENSE_KEY], the app's licence key in Play Console).
 * They raise the bar on the phone; the purchase check on a server (docs/PRO.md) is the one a patched APK cannot skip.
 */
internal object Tamper {

    fun isGenuine(context: Context): Boolean {
        val expected = BuildConfig.SIGNING_SHA256.replace(":", "").lowercase()
        if (expected.isEmpty()) return true
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return !debuggable && expected in signingDigests(context)
    }

    fun signedByPlay(json: String, signature: String): Boolean {
        val key = BuildConfig.PLAY_LICENSE_KEY
        if (key.isEmpty()) return true
        return runCatching {
            signedBy(Base64.decode(key, Base64.DEFAULT), json, Base64.decode(signature, Base64.DEFAULT))
        }.getOrDefault(false)
    }

    /** True when [signature] is [json] signed (SHA1withRSA, as Google Play signs purchases) by the X.509 public [key]. */
    fun signedBy(key: ByteArray, json: String, signature: ByteArray): Boolean = runCatching {
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(key))
        RsaSignature.getInstance("SHA1withRSA").run {
            initVerify(publicKey)
            update(json.toByteArray())
            verify(signature)
        }
    }.getOrDefault(false)

    /** SHA-256 of each certificate that signs this APK, as lower-case hex without colons. */
    private fun signingDigests(context: Context): Set<String> {
        val pm = context.packageManager
        val name = context.packageName
        val signers: Array<ApkSignature> = when {
            Build.VERSION.SDK_INT >= 33 ->
                pm.getPackageInfo(name, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
                    .signingInfo?.apkContentsSigners
            Build.VERSION.SDK_INT >= 28 ->
                @Suppress("DEPRECATION")
                pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
            else ->
                @Suppress("DEPRECATION")
                pm.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures
        } ?: emptyArray()
        val sha = MessageDigest.getInstance("SHA-256")
        return signers.map { signer -> sha.digest(signer.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }
}
