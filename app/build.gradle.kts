import java.net.InetAddress
import java.util.Properties

plugins {
    alias(libs.plugins.solaris.android.application)
    alias(libs.plugins.solaris.android.application.compose)
}

// The upload key, from the git-ignored keystore.properties (storeFile, storePassword, keyAlias, keyPassword).
// Without it a release build is left unsigned.
val upload = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

android {
    namespace = "com.igprod.solaris"
    // The NDK only extracts the native libraries' debug symbols for Google Play (release below); the app
    // builds no native code of its own. The latest stable NDK, installed with the SDK.
    ndkVersion = "30.0.16248370"

    defaultConfig {
        // The store name is Nasvue; the code keeps its com.igprod.solaris packages.
        applicationId = "com.igprod.nasdeck"
        // Each upload to Google Play needs a higher versionCode (1 went to internal testing on 5 Dec 2026; 6, 0.3.3, and
        // 7, 0.3.4, are built from the release/0.3 branch, so this branch goes on at 8).
        versionCode = 10
        versionName = "0.4.2"
    }

    signingConfigs {
        if (upload != null) {
            create("upload") {
                storeFile = file(upload.getProperty("storeFile"))
                storePassword = upload.getProperty("storePassword")
                keyAlias = upload.getProperty("keyAlias")
                keyPassword = upload.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            // The bundle carries the debug symbols of its native libraries (Compose, the libraries'
            // .so files), so Play Console can read native crashes and ANRs (its warning on version 5).
            ndk.debugSymbolLevel = "FULL"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"

    // Layout pictures (LayoutScreenshots) and the walk through the whole app on the demo NAS (PhoneWalk) run only
    // with -Pscreenshots; they land in build/outputs/roborazzi/ and build/outputs/walk/.
    val screenshots = providers.gradleProperty("screenshots").isPresent
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            if (screenshots) {
                test.systemProperty("roborazzi.test.record", "true")
                // The whole app starts Google Play's billing library, whose logs would go to Google from this computer:
                // every connection meets a closed proxy instead. Robolectric's Android jars must already be downloaded
                // (any other module's tests do it).
                test.systemProperty("socksProxyHost", InetAddress.getLoopbackAddress().hostAddress)
                test.systemProperty("socksProxyPort", "9")
            } else {
                // The pictures are the app's only unit tests: without them the task finds none.
                test.exclude("**/LayoutScreenshots*")
                test.exclude("**/PhoneWalk*")
                test.failOnNoDiscoveredTests.set(false)
            }
        }
    }
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
    implementation(projects.feature.home)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.modules)
    implementation(projects.feature.storage)
    implementation(projects.feature.monitor)
    implementation(projects.feature.services)
    implementation(projects.feature.protection)
    implementation(projects.feature.settings)
    implementation(projects.feature.terminal)
    implementation(projects.feature.photos)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.play.app.update)
    constraints {
        // Play Billing brings Fragment 1.1.0 (play-services-basement); Activity Result APIs need 1.3.0 or newer.
        implementation(libs.androidx.fragment)
    }

    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
