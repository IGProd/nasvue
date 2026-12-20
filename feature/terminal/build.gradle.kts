plugins {
    alias(libs.plugins.solaris.android.feature)
}

android.namespace = "com.igprod.solaris.feature.terminal"

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
    implementation(libs.androidx.activity.compose)
    implementation(libs.connectbot.ssh)
    implementation(libs.connectbot.terminal)
    implementation(libs.tink)

    testImplementation(libs.kotlinx.coroutines.test)
}
