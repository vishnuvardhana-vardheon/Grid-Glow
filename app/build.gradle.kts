import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase is optional: the google-services plugin is only applied when
// app/google-services.json exists (locally, or written by CI from a secret).
val hasFirebaseConfig = file("google-services.json").exists()
if (hasFirebaseConfig) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Values come from (in order): environment variables, keystore.properties, defaults.
val localProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun cfg(name: String, default: String = ""): String =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: default

// Google's official AdMob test IDs. Replace via secrets for production.
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val testInterstitial = "ca-app-pub-3940256099942544/1033173712"
val testRewarded = "ca-app-pub-3940256099942544/5224354917"

val versionCodeValue = cfg("VERSION_CODE", "1").toInt()
val versionNameValue = cfg("VERSION_NAME", "1.0.$versionCodeValue")

val keystorePath = cfg("KEYSTORE_FILE")
val hasReleaseKey = keystorePath.isNotEmpty() && file(keystorePath).exists()

android {
    namespace = "com.vardheon.gridglow"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vardheon.gridglow"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeValue
        versionName = versionNameValue

        buildConfigField("boolean", "FIREBASE_CONFIGURED", hasFirebaseConfig.toString())
        val pgsId = cfg("PLAY_GAMES_APP_ID")
        buildConfigField("boolean", "PLAY_GAMES_ENABLED", pgsId.isNotEmpty().toString())
        resValue("string", "game_services_project_id", if (pgsId.isNotEmpty()) pgsId else "0")
        androidResources.localeFilters += listOf("en", "hi", "te")
        buildConfigField("String", "PRIVACY_POLICY_URL", "\"${cfg("PRIVACY_POLICY_URL", "https://github.com/vishnuvardhana-vardheon/Grid-Glow/blob/main/PRIVACY.md")}\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = cfg("KEYSTORE_PASSWORD")
                keyAlias = cfg("KEY_ALIAS", "upload")
                keyPassword = cfg("KEY_PASSWORD", cfg("KEYSTORE_PASSWORD"))
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "AD_BANNER_ID", "\"$testBanner\"")
            buildConfigField("String", "AD_INTERSTITIAL_ID", "\"$testInterstitial\"")
            buildConfigField("String", "AD_REWARDED_ID", "\"$testRewarded\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
            manifestPlaceholders["admobAppId"] = cfg("ADMOB_APP_ID", testAppId)
            buildConfigField("String", "AD_BANNER_ID", "\"${cfg("ADMOB_BANNER_ID", testBanner)}\"")
            buildConfigField("String", "AD_INTERSTITIAL_ID", "\"${cfg("ADMOB_INTERSTITIAL_ID", testInterstitial)}\"")
            buildConfigField("String", "AD_REWARDED_ID", "\"${cfg("ADMOB_REWARDED_ID", testRewarded)}\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // -Pscreenshots renders the main screens to app/build/screenshots (ScreenshotTest).
            if (project.hasProperty("screenshots")) {
                test.systemProperty("screenshots", "true")
                test.systemProperty("screenshotDir", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
            }
            // Keep the normal unit-test run fast: screenshot rendering only runs on request.
            if (!project.hasProperty("screenshots")) test.exclude("**/ScreenshotTest*")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// In CI a release build without the upload key would be debug-signed and rejected by Play: fail instead.
gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { it.project == project && (it.name == "bundleRelease" || it.name == "assembleRelease") }
    if (wantsRelease && !hasReleaseKey && System.getenv("CI") == "true") {
        throw GradleException("Release build needs the upload keystore (KEYSTORE_BASE64 / KEYSTORE_PASSWORD secrets).")
    }
}

if (!hasReleaseKey) {
    logger.warn("GridGlow: no upload keystore configured, release build is signed with the debug key (not uploadable to Play).")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-process:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // Ads + consent (GDPR / US states)
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")

    // Firebase: auth, leaderboards, analytics
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-crashlytics")

    // Play Billing (coins, remove ads), Play Games, background reminders
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    implementation("com.google.android.gms:play-services-games-v2:21.0.0")
    implementation("androidx.work:work-runtime-ktx:2.10.2")

    // Google sign-in via Credential Manager
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // In-app review
    implementation("com.google.android.play:review-ktx:2.0.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.json:json:20240303")
}
