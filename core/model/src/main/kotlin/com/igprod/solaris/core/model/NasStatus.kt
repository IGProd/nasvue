package com.igprod.solaris.core.model

/** Health the NAS reports for itself, with the DSM names: Healthy, Warning, Critical. */
enum class NasHealth { Healthy, Warning, Critical }

/** DSM update state. [Unknown] when the NAS could not reach the Synology update server. */
enum class UpdateState { UpToDate, Available, Unknown }

/** What the home dashboard shows about one NAS. Percentages are 0..100. */
data class NasStatus(
    val name: String,
    val model: String,
    /** DSM version for people, without the build number ("DSM 7.4.1 Update 2"). */
    val osVersion: String,
    val health: NasHealth,
    val cpuPercent: Int,
    val ramPercent: Int,
    val storagePercent: Int,
    val temperatureCelsius: Int,
    val uptimeSeconds: Long,
    val unreadNotifications: Int = 0,
    /** DSM health rule behind a warning or critical state, for example "storage_is_attention". */
    val healthRule: String? = null,
    val update: UpdateState = UpdateState.Unknown,
    /** Version DSM offers when [update] is [UpdateState.Available]. */
    val updateVersion: String? = null,
    val temperatureWarning: Boolean = false,
    /** Drive bays of the NAS itself (expansion units not counted); 0 when unknown. */
    val bays: Int = 0,
) {
    /** Design of this model, to show a picture of the real device. */
    val look: NasLook get() = NasLook.of(model, bays)
}
