import java.util.Properties

plugins {
    // AGP 9 provides built-in Kotlin; org.jetbrains.kotlin.android must NOT
    // be applied (it now fails the build with an explicit error).
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}
// Keys live in local.properties (git-ignored) or the environment, never in git.
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val siApiKey: String = (localProps.getProperty("SI_API_KEY") ?: System.getenv("SI_API_KEY") ?: "").trim()

// Release signing lives outside git: keystore path + passwords in
// local.properties (RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD /
// RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD). Without them release builds fall
// back to the debug key so the project still builds on any machine. The
// properties are prefixed `release…` — a bare `storeFile = storeFile` inside
// signingConfigs resolves to the config's own (null) property, not this scope.
val releaseStoreFile = localProps.getProperty("RELEASE_STORE_FILE")?.let { rootProject.file(it) }
val releaseStorePassword = localProps.getProperty("RELEASE_STORE_PASSWORD") ?: ""
val releaseKeyAlias = localProps.getProperty("RELEASE_KEY_ALIAS") ?: ""
val releaseKeyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD") ?: ""
val hasReleaseSigning = releaseStoreFile != null && releaseStoreFile.exists() &&
    releaseStorePassword.isNotBlank() && releaseKeyAlias.isNotBlank() && releaseKeyPassword.isNotBlank()

android {
    namespace = "com.dailymasterpiece.app"
    // Compose 1.14 alpha and Navigation3 1.3 alpha ship AAR metadata that
    // requires compileSdk 37.2; targetSdk stays 35 on purpose.
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        applicationId = "com.dailymasterpiece.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 45
        versionName = "2.16.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Empty when no key is configured: the Smithsonian hall hides itself
        // instead of opening an empty room.
        buildConfigField("String", "SI_API_KEY", "\"$siApiKey\"")
    }
    androidResources {
        // The app is Chinese-only. AndroidX/Material ship ~80 locales; keeping
        // only zh (plus the default values/) removes translations the UI can
        // never show and shrinks resources.arsc + res without touching content.
        localeFilters += listOf("zh")
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            // R8 full mode (AGP 9 default) + resource shrinking: the release
            // APK ships only reachable code and resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    // The app has no native code, so every ABI runs the same dex; the arm64
    // split just names the artifact for 64-bit-only distribution channels.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // AGP 9 built-in Kotlin: jvmTarget follows the Java toolchain; the old
    // `kotlinOptions {}` DSL belongs to the removed KGP-android plugin.
    buildFeatures { compose = true; buildConfig = true }
}
// androidx.test 1.4 alpha pulls concurrent-futures 1.2.0, while the existing
// resolution graph pins 1.1.0. Futures 1.2 is API-compatible and already the
// version core 1.20 alpha expects; force both artifacts so the test APK and
// lint model resolve to one graph.
configurations.configureEach {
    resolutionStrategy.force(
        "androidx.concurrent:concurrent-futures:1.2.0",
        "androidx.concurrent:concurrent-futures-ktx:1.2.0"
    )
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom); androidTestImplementation(composeBom)
    implementation(libs.androidx.core.ktx)
    // Installs the compiled baseline profile on first run (release builds).
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // collectAsStateWithLifecycle: stops StateFlow work while the Activity is
    // stopped, instead of keeping the 60s day tick alive in the background.
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    // ui-tooling-preview has no @Preview in this project; debug tooling below
    // is enough for inspection and keeps the release graph smaller.
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.room.runtime); implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.retrofit)
    // The kotlinx-serialization converter ships with Retrofit itself since 3.0;
    // the old JakeWharton artifact is retired.
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Emit Room's schema so a hand-written migration can be diffed against the
// table Room itself would generate (the v1 -> v2 favorites table).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}


