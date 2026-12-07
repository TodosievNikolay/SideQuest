buildscript {
    dependencies {
        // Override AGP's bundled KGP so the compiler can read the ML Kit SDK's Kotlin 2.4 metadata.
        // Keep this aligned with the Kotlin/Compose plugin version in libs.versions.toml.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}
