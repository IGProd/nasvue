package com.igprod.solaris.core.model

/** Why something asked of the NAS did not happen, as the screens explain it. */
sealed interface Failure {
    /** The NAS did not answer: network, VPN or the NAS itself is off. */
    data object Offline : Failure

    /** The DSM account may not do this (not an administrator, or a DSM setting forbids it). */
    data object Denied : Failure

    /** This NAS lacks the API: its package is not installed, or its DSM is older. */
    data object Missing : Failure

    /** DSM ended the session and signing in again failed: the owner signs in again. */
    data object SignedOut : Failure

    /** DSM refused with its error [code]. */
    data class Refused(val code: Int) : Failure

    data object Unknown : Failure
}
