plugins {
    alias(libs.plugins.solaris.android.feature)
}

android {
    namespace = "com.igprod.solaris.feature.settings"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)
}
