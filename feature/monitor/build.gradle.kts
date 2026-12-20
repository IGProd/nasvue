plugins {
    alias(libs.plugins.solaris.android.feature)
}

android.namespace = "com.igprod.solaris.feature.monitor"

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
    implementation(libs.androidx.activity.compose)
}
