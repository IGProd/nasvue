import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.igprod.solaris.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin.compilerOptions.jvmTarget = JvmTarget.JVM_17

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "solaris.android.application"
            implementationClass = "com.igprod.solaris.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = "solaris.android.application.compose"
            implementationClass = "com.igprod.solaris.buildlogic.AndroidApplicationComposeConventionPlugin"
        }
        register("androidLibrary") {
            id = "solaris.android.library"
            implementationClass = "com.igprod.solaris.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = "solaris.android.library.compose"
            implementationClass = "com.igprod.solaris.buildlogic.AndroidLibraryComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "solaris.android.feature"
            implementationClass = "com.igprod.solaris.buildlogic.AndroidFeatureConventionPlugin"
        }
    }
}
