package com.igprod.solaris.core.dsm

import java.io.IOException

/** Why a DSM call failed, in terms the app can explain to the NAS owner. */
sealed class DsmError(message: String, cause: Throwable? = null) : IOException(message, cause) {

    /** Nothing answered at that address and port (wrong address, NAS off, other network, VPN down). */
    class Unreachable(cause: Throwable) : DsmError("NAS unreachable: ${cause.message}", cause)

    /** Something answered, but it is not the DSM web API. */
    class NotDsm(detail: String) : DsmError("Not a DSM web service: $detail")

    /** DSM sends HTTP connections to HTTPS on [httpsPort] ("redirect HTTP to HTTPS" is on). */
    class MovedToHttps(val httpsPort: Int) : DsmError("DSM redirects to HTTPS port $httpsPort")

    /** This NAS does not offer [api] in a version the app speaks (older DSM, or package not installed). */
    class Unsupported(val api: String) : DsmError("$api is not available on this NAS")

    /**
     * The phone does not trust the HTTPS certificate of the NAS. The owner may trust it; the app then
     * pins it by fingerprint. [changed] is true when another certificate was trusted before.
     */
    class UntrustedCertificate(val certificate: CertificateInfo, val changed: Boolean) :
        DsmError("Untrusted certificate ${certificate.sha256}")

    /** DSM 400: no such account or wrong password. */
    class WrongCredentials : DsmError("Wrong account or password")

    /** DSM 401: the account is disabled. */
    class AccountDisabled : DsmError("Account disabled")

    /** DSM 402 and 105: the account may not use this (often: not an administrator). */
    class NotAllowed : DsmError("Permission denied")

    /** DSM 403: the account uses 2-step verification; ask for the code. */
    class OtpRequired : DsmError("2-step verification code required")

    /** DSM 404: the 2-step verification code is wrong or expired. */
    class OtpWrong : DsmError("Wrong 2-step verification code")

    /** DSM 406: DSM enforces 2-step verification and the account has not set it up yet. */
    class OtpSetupRequired : DsmError("2-step verification must be set up in DSM first")

    /** DSM 407: too many failed sign-ins; DSM auto block refuses this address. */
    class IpBlocked : DsmError("Address blocked by DSM auto block")

    /** DSM 408, 409 and 410: the password expired or must be changed in DSM. */
    class PasswordExpired : DsmError("Password expired")

    /** DSM 106, 107 and 119: the session ended; sign in again. */
    class SessionExpired : DsmError("Session expired")

    /** No NAS is saved on this phone, or its password could not be read back: sign in again. */
    class NotSignedIn : DsmError("No NAS signed in")

    /** The phone kept no answer for this read yet (see [NasAnswers]). */
    class NotKept : DsmError("No answer kept on this phone")

    /**
     * Any other DSM error code. [details] is the JSON of the error's "errors" when DSM sends one: the
     * reasons some APIs give (a shared folder that packages use, for one).
     */
    class Api(val api: String, val code: Int, val details: String? = null) : DsmError("$api failed with DSM error $code")

    internal companion object {
        /** Error codes of SYNO.API.Auth login. */
        fun auth(code: Int): DsmError = when (code) {
            400 -> WrongCredentials()
            401 -> AccountDisabled()
            402 -> NotAllowed()
            403 -> OtpRequired()
            404 -> OtpWrong()
            406 -> OtpSetupRequired()
            407 -> IpBlocked()
            408, 409, 410 -> PasswordExpired()
            else -> common("SYNO.API.Auth", code)
        }

        /** Error codes every DSM API shares. */
        fun common(api: String, code: Int): DsmError = when (code) {
            105 -> NotAllowed()
            106, 107, 119 -> SessionExpired()
            else -> Api(api, code)
        }
    }
}
