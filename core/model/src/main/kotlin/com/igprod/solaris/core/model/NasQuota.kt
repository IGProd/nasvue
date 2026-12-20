package com.igprod.solaris.core.model

/**
 * The quota of an account or a group in one shared folder, or on one volume where DSM sets quotas by volume (not on
 * Btrfs), as Control Panel > User > Quota shows it. Sizes are in MB.
 */
data class NasQuota(
    /** The shared folder it limits; null for a whole volume. */
    val share: String?,
    /** The volume, as DSM writes it: "/volume1". */
    val volume: String,
    /** The limit, 0 for none. */
    val limitMb: Long = 0,
    /** What the account's files take there; null for a group, and where DSM does not count. */
    val usedMb: Long? = null,
    /** For an account: the limit its groups set there, 0 for none. */
    val groupLimitMb: Long = 0,
    /** DSM can neither count nor limit space there ("incompatible"). */
    val off: Boolean = false,
)
