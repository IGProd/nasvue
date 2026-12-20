plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose) apply false
}

// Every resolved dependency version of every module is kept in <module>/gradle.lockfile, so the
// vulnerability scan (osv-scanner) reads exactly what the app ships. After a version change, write
// them again (every included module):
// ./gradlew --write-locks $(sed -n 's/^include("\(.*\)")/\1:dependencies/p' settings.gradle.kts)

// The Android Lint tool of AGP 9.5.3 resolves libraries with known vulnerabilities (osv-scanner,
// 3 Dec 2026): guava 33.4.0, commons-lang3 3.16.0, httpclient 4.5.6, Bouncy Castle 1.80. Lint only
// runs on the build machine; nothing of it ships in the app. Patched copies of the same major
// versions replace them until an AGP release brings its own. Lint must still run after a change here.
val lintToolVersions = mapOf(
    "com.google.guava:guava" to libs.versions.lintGuava.get(),
    "org.apache.commons:commons-lang3" to libs.versions.lintCommonsLang3.get(),
    "org.apache.httpcomponents:httpclient" to libs.versions.lintHttpClient.get(),
)
val lintBouncyCastle = libs.versions.lintBouncyCastle.get()

subprojects {
    dependencyLocking { lockAllConfigurations() }
    configurations.matching { it.name == "androidLintTool" }.configureEach {
        resolutionStrategy.eachDependency {
            val module = "${requested.group}:${requested.name}"
            when {
                module in lintToolVersions -> useVersion(lintToolVersions.getValue(module))
                // bcprov, bcpkix and bcutil must stay on one version.
                requested.group == "org.bouncycastle" && requested.name.endsWith("-jdk18on") -> useVersion(lintBouncyCastle)
            }
        }
    }
}
