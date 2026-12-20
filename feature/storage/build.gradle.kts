plugins {
    alias(libs.plugins.solaris.android.feature)
}

android {
    namespace = "com.igprod.solaris.feature.storage"

    // Pictures of the pages (StoragePictures) run only with -Pscreenshots and land in build/outputs/roborazzi/.
    val screenshots = providers.gradleProperty("screenshots").isPresent
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            if (screenshots) {
                test.systemProperty("roborazzi.test.record", "true")
            } else {
                test.exclude("**/StoragePictures*")
                // The pictures are this module's only tests: without -Pscreenshots it has none to run, on purpose.
                test.failOnNoDiscoveredTests = false
            }
        }
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
