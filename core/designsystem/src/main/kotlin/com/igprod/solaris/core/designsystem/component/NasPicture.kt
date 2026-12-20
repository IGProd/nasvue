package com.igprod.solaris.core.designsystem.component

import androidx.annotation.DrawableRes
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.model.NasLook

/**
 * Picture of a NAS of [look]: the real device's design drawn in the app's style, with no brand or
 * logo. The Home pedestal, the onboarding finder and the sign-in card show the user's model.
 */
@DrawableRes
fun nasPicture(look: NasLook): Int = when (look) {
    NasLook.OneBayWhite -> R.drawable.sol_nas_1bay_white
    NasLook.OneBayBlack -> R.drawable.sol_nas_1bay_black
    NasLook.TwoBayWhite -> R.drawable.sol_nas_2bay_white
    NasLook.TwoBayBlack -> R.drawable.sol_nas_2bay_black
    NasLook.TwoBayTrays -> R.drawable.sol_nas_2bay_trays
    NasLook.FourBayGrille -> R.drawable.sol_nas_4bay_grille
    NasLook.FourBayGlossy -> R.drawable.sol_nas_4bay_glossy
    NasLook.FourBayTrays -> R.drawable.sol_nas_4bay_trays
    NasLook.FiveBayTrays -> R.drawable.sol_nas_5bay_trays
    NasLook.FiveBayTopBar -> R.drawable.sol_nas_5bay_topbar
    NasLook.SixBayTopBar -> R.drawable.sol_nas_6bay_topbar
    NasLook.EightBayTopBar -> R.drawable.sol_nas_8bay_topbar
    NasLook.TwelveBayTower -> R.drawable.sol_nas_12bay_tower
    NasLook.SlimCube -> R.drawable.sol_nas_slim_cube
    NasLook.SixBaySlim -> R.drawable.sol_nas_6bay_slim
    NasLook.DvaFourBay -> R.drawable.sol_nas_dva_4bay
    NasLook.Rack1U2Bay -> R.drawable.sol_nas_rack_1u_2bay
    NasLook.Rack1U4Bay -> R.drawable.sol_nas_rack_1u_4bay
    NasLook.Rack2U8Bay -> R.drawable.sol_nas_rack_2u_8bay
    NasLook.Rack2U12Bay -> R.drawable.sol_nas_rack_2u_12bay
    NasLook.Rack3U16Bay -> R.drawable.sol_nas_rack_3u_16bay
    NasLook.Rack1UFlash -> R.drawable.sol_nas_rack_1u_flash
    NasLook.Rack2UFlash -> R.drawable.sol_nas_rack_2u_flash
    NasLook.RackBezel1U -> R.drawable.sol_nas_rack_bezel_1u
    NasLook.RackBezel2U -> R.drawable.sol_nas_rack_bezel_2u
    NasLook.RackBezel4U -> R.drawable.sol_nas_rack_bezel_4u
}
