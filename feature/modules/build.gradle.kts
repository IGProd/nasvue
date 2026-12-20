plugins {
    alias(libs.plugins.solaris.android.feature)
}

android.namespace = "com.igprod.solaris.feature.modules"

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.dsm)
    implementation(projects.core.pro)
}
