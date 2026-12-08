plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val sideQuestApplicationId = "io.github.todosievnikolay.sidequest"

// Keep a fresh checkout runnable before a Firebase Android app is registered for this application ID.
// google-services.json must contain a client for sideQuestApplicationId; an older file registered only for
// another ID is ignored so the build still succeeds, with Firebase AI and Crashlytics unavailable at runtime.
val firebaseConfig = file("google-services.json")
val firebaseConfigured = firebaseConfig.isFile &&
    Regex("\"package_name\"\\s*:\\s*\"${Regex.escape(sideQuestApplicationId)}\"").containsMatchIn(firebaseConfig.readText())
if (firebaseConfigured) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
} else if (firebaseConfig.isFile) {
    logger.warn(
        "app/google-services.json has no Android client for $sideQuestApplicationId. " +
            "Register this ID in Firebase and download the file again; Firebase is disabled for this build.",
    )
}

val releaseStoreFile = providers.environmentVariable("SIDEQUEST_SIGNING_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("SIDEQUEST_SIGNING_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("SIDEQUEST_SIGNING_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("SIDEQUEST_SIGNING_KEY_PASSWORD").orNull
val releaseSigningValues = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
require(releaseSigningValues.all { it == null } || releaseSigningValues.all { !it.isNullOrBlank() }) {
    "Provide all four SIDEQUEST_SIGNING_* environment variables to sign a release."
}

android {
    namespace = "com.example.sidequest"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = sideQuestApplicationId
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += setOf("en", "ru")
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("privateRelease") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("privateRelease")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.ai.ondevice)
    debugImplementation(libs.firebase.appcheck.debug)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.firebase.crashlytics)
    implementation(libs.billing)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
}
