pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Solaris"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:dsm")
include(":core:pro")
include(":feature:home")
include(":feature:onboarding")
include(":feature:modules")
include(":feature:storage")
include(":feature:monitor")
include(":feature:services")
include(":feature:protection")
include(":feature:settings")
include(":feature:terminal")
include(":feature:photos")

check(JavaVersion.current().isCompatibleWith(JavaVersion.VERSION_17)) {
    "This project requires JDK 17 or newer. Current JDK: ${JavaVersion.current()}"
}
