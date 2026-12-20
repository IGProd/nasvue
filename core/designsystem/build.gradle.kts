plugins {
    alias(libs.plugins.solaris.android.library)
    alias(libs.plugins.solaris.android.library.compose)
}

android.namespace = "com.igprod.solaris.core.designsystem"

dependencies {
    api(libs.androidx.compose.material3)
    implementation(projects.core.model)
}
