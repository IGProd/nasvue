plugins {
    alias(libs.plugins.solaris.android.library)
    alias(libs.plugins.solaris.android.library.compose)
}

// The publisher's values, from ~/.gradle/gradle.properties (never from the repo). Without them the build skips the
// release checks of the signature and of Google Play's purchase signature. See docs/PRO.md, "Setting up Pro".
fun owner(name: String, default: String = ""): String = providers.gradleProperty("nasdeck.$name").getOrElse(default)

android {
    namespace = "com.igprod.solaris.core.pro"
    buildFeatures.buildConfig = true

    defaultConfig {
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"${owner("playLicenseKey")}\"")
    }

    buildTypes {
        // Debug builds are signed with the debug key and debuggable, so only release builds check both.
        getByName("debug") {
            // For now, debug builds open every Pro feature so they can be tested on the phone.
            buildConfigField("boolean", "PRO_FOR_TESTING", "true")
            buildConfigField("String", "SIGNING_SHA256", "\"\"")
        }
        getByName("release") {
            buildConfigField("boolean", "PRO_FOR_TESTING", "false")
            buildConfigField("String", "SIGNING_SHA256", "\"${owner("signingSha256")}\"")
        }
    }
}

// A release without the publisher's values would unlock Pro without checks. A bundle or an APK for users is never built
// without them; other release tasks (lint, tests) only warn, as the CI has none of these values. Since 0.4.1 the app
// shows no ads: the AdMob values are no longer needed.
val missingOwnerValues = listOf("playLicenseKey", "signingSha256")
    .filterNot { providers.gradleProperty("nasdeck.$it").isPresent }
val releaseTasks = gradle.startParameter.taskNames.filter { "Release" in it }
if (missingOwnerValues.isNotEmpty() && releaseTasks.any { Regex("(^|:)(bundle|assemble|package)Release$").containsMatchIn(it) }) {
    throw GradleException(
        "Nasvue release without ${missingOwnerValues.joinToString { "nasdeck.$it" }} in ~/.gradle/gradle.properties " +
            "(docs/PRO.md, \"Setting up Pro\")",
    )
}
if (releaseTasks.isNotEmpty()) {
    missingOwnerValues.forEach { logger.warn("w: Nasvue release without nasdeck.$it in ~/.gradle/gradle.properties (docs/PRO.md, \"Setting up Pro\")") }
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.billing.ktx)
}
