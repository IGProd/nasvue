plugins {
    alias(libs.plugins.solaris.android.feature)
}

android {
    namespace = "com.igprod.solaris.feature.services"

    // Pictures of the package pages (PagePictures) run only with -Pscreenshots and land in build/outputs/roborazzi/.
    val screenshots = providers.gradleProperty("screenshots").isPresent
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            if (screenshots) test.systemProperty("roborazzi.test.record", "true") else test.exclude("**/PagePictures*")
        }
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
