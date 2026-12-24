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

// See gradle.properties: a testing switch that turns off the adventure limits.
val unlimitedGenerations = providers.gradleProperty("sidequest.unlimitedGenerations")
    .map { it.trim().toBoolean() }
    .getOrElse(false)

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
        versionCode = 21
        versionName = "1.0.15"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "UNLIMITED_GENERATIONS", unlimitedGenerations.toString())
    }

    androidResources {
        localeFilters += setOf("en", "ru")
        generateLocaleConfig = true
    }

    // Players can switch the app's language in Android's settings, and the launcher shortcuts read the
    // phone's language; both need every language installed, which Play's language splits would not do.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Screen tests run on the computer with Robolectric, so they need no emulator.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // ./gradlew :app:testDebugUnitTest --tests "*StoreScreenshots*" -PstoreScreenshots=docs/store
                providers.gradleProperty("storeScreenshots").orNull?.let { folder ->
                    test.systemProperty("storeScreenshots", rootProject.file(folder).absolutePath)
                }
            }
        }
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

// A Play bundle must never ship with the testing switch on.
val checkGenerationLimitsForPlay = tasks.register("checkGenerationLimitsForPlay") {
    val unlimited = unlimitedGenerations
    doLast {
        check(!unlimited) {
            "sidequest.unlimitedGenerations=true turns off the adventure limits. " +
                "Set it to false in gradle.properties before building a Play bundle."
        }
    }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { dependsOn(checkGenerationLimitsForPlay) }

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
    implementation(libs.play.review.ktx)

    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
}
