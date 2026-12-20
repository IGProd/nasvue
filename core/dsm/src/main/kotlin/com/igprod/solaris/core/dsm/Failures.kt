package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.CancellationException

/** What a failed NAS call means for the owner. */
fun Throwable.failure(): Failure = when (this) {
    is DsmError.Unreachable -> Failure.Offline
    is DsmError.NotAllowed -> Failure.Denied
    is DsmError.Unsupported -> Failure.Missing
    is DsmError.SessionExpired, is DsmError.NotSignedIn, is DsmError.WrongCredentials, is DsmError.AccountDisabled,
    is DsmError.PasswordExpired, is DsmError.OtpRequired, is DsmError.OtpWrong, is DsmError.IpBlocked,
    -> Failure.SignedOut
    is DsmError.Api -> Failure.Refused(code)
    else -> Failure.Unknown
}

/** The result of [block], or the exception it failed with; cancelling still cancels. */
suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
