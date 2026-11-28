import java.util.Properties

plugins {
    // AGP 9 provides built-in Kotlin; org.jetbrains.kotlin.android must NOT
    // be applied (it now fails the build with an explicit error).
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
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
    // navigation 2.10 and the 2026.09 Compose stack ship AAR metadata that
    // requires compileSdk 37 (targetSdk stays 35 on purpose).
    compileSdk = 37
    defaultConfig {
        applicationId = "com.dailymasterpiece.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "2.12.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Empty when no key is configured: the Smithsonian hall hides itself
        // instead of opening an empty room.
        buildConfigField("String", "SI_API_KEY", "\"$siApiKey\"")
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
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom); androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.19.1")
    // Installs the compiled baseline profile on first run (release builds).
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    // collectAsStateWithLifecycle: stops StateFlow work while the Activity is
    // stopped, instead of keeping the 60s day tick alive in the background.
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.navigation3:navigation3-runtime:1.2.1")
    implementation("androidx.navigation3:navigation3-ui:1.2.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.room:room-runtime:2.8.5"); implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    // The kotlinx-serialization converter ships with Retrofit itself since 3.0;
    // the old JakeWharton artifact is retired.
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:3.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Emit Room's schema so a hand-written migration can be diffed against the
// table Room itself would generate (the v1 -> v2 favorites table).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
