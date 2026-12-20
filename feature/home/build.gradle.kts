plugins {
    alias(libs.plugins.solaris.android.feature)
}

android {
    namespace = "com.igprod.solaris.feature.home"

    // Home with sample readings for Google Play (StorePictures) runs only with -Pscreenshots and lands in
    // build/outputs/roborazzi/.
    val screenshots = providers.gradleProperty("screenshots").isPresent
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            if (screenshots) test.systemProperty("roborazzi.test.record", "true") else test.exclude("**/StorePictures*")
        }
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)

    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // The pictures' ComponentActivity, at the catalog's version (the test manifest alone asks for activity 1.2.1).
    debugImplementation(libs.androidx.activity.compose)
}
