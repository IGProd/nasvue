package com.igprod.solaris

import com.igprod.solaris.core.designsystem.component.SolarisDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The bottom bar on every page. The pages drawn outside the dashboard (Accounts and
 * signing in again, over it; the DSM window) show the bar too, lit on the dashboard's place, and hand a
 * tap on it back to the dashboard, which opens that place.
 */
internal object BarPlaces {
    private val shownPlace = MutableStateFlow(SolarisDestination.Home)
    private val askedPlace = MutableStateFlow<SolarisDestination?>(null)

    /** The dashboard's place. */
    val shown: StateFlow<SolarisDestination> = shownPlace.asStateFlow()

    /** A place tapped on a page outside the dashboard, until the dashboard opens it. */
    val asked: StateFlow<SolarisDestination?> = askedPlace.asStateFlow()

    fun show(place: SolarisDestination) {
        shownPlace.value = place
    }

    fun ask(place: SolarisDestination) {
        askedPlace.value = place
    }

    fun answered() {
        askedPlace.value = null
    }
}
