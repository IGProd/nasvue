plugins {
    alias(libs.plugins.solaris.android.library)
}

android.namespace = "com.igprod.solaris.core.dsm"

dependencies {
    api(projects.core.model)
    implementation(libs.kotlinx.coroutines.android)

    // org.json ships with Android; unit tests on the JVM need the real implementation.
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
}
