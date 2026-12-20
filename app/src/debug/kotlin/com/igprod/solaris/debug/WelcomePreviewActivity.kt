package com.igprod.solaris.debug

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.feature.onboarding.OnboardingRoute
import com.igprod.solaris.feature.onboarding.Step

/**
 * Debug builds only: the first-run welcome, its intro videos and the way in, shown while a NAS is
 * saved (the app itself shows them only before), so they can be checked without signing out. Back
 * closes it; what is saved stays as it is unless a sign-in is made here.
 */
class WelcomePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            SolarisTheme {
                SolarisBackground {
                    OnboardingRoute(start = Step.Welcome, onClose = ::finish)
                }
            }
        }
    }
}
