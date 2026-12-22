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
    // requires compileSdk 37.2; targetSdk is 37 (Android 17) — see defaultConfig.
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        applicationId = "com.dailymasterpiece.app"
        minSdk = 26
        // targetSdk 37 (Android 17) since 2026-12-05. Each gate was checked
        // against the code before raising it:
        //  - API 36 predictive back: already migrated — the only back handling
        //    is Compose `BackHandler` and Navigation3's `onBack`, and the
        //    manifest sets enableOnBackInvokedCallback="true". No onBackPressed
        //    override anywhere, so "onBackPressed is no longer called" is moot.
        //  - API 36 edge-to-edge: MainActivity calls enableEdgeToEdge() and the
        //    theme never sets windowOptOutEdgeToEdgeEnforcement (disabled at 36).
        //  - API 37 certificate transparency: enabled by default; all museum
        //    hosts are public HTTPS, so CT only tightens validation.
        //  - API 37 safer native DCL: no .so / NDK / JNI in this app.
        //  - API 37 CP2 PII columns + strict SQL: no ContactsContract, no
        //    READ_CONTACTS.
        //  - API 37 static-final fields are truly final: no reflection, no
        //    getDeclaredField/setAccessible anywhere in main.
        //  - API 37 custom notification view limits: notifications use the
        //    standard NotificationCompat builder, no RemoteViews.
        //  - API 37 large-screen orientation/resizeable opt-out removal: the
        //    manifest declares none of screenOrientation/resizeableActivity/
        //    minAspectRatio, and setRequestedOrientation is never called.
        //  - MediaStore: saving uses IS_PENDING + RELATIVE_PATH (API 29+); the
        //    pre-Q branch stays behind the WRITE_EXTERNAL_STORAGE cap.
        targetSdk = 37
        versionCode = 65
        versionName = "2.27.8"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Empty when no key is configured: the Smithsonian hall hides itself
        // instead of opening an empty room.
        buildConfigField("String", "SI_API_KEY", "\"$siApiKey\"")
        // Where a newer year is published. Several mirrors of the same branch,
        // comma separated: whichever is reachable from the user's network wins.
        // Override in local.properties for a fork.
        val contentUrls = (localProps.getProperty("CONTENT_MANIFEST_URL")
            ?: System.getenv("CONTENT_MANIFEST_URL")
            ?: "https://fastly.jsdelivr.net/gh/iloat20/daily-masterpiece-content@content/manifest.json," +
            "https://gcore.jsdelivr.net/gh/iloat20/daily-masterpiece-content@content/manifest.json," +
            "https://raw.githubusercontent.com/iloat20/daily-masterpiece-content/content/manifest.json").trim()
        buildConfigField("String", "CONTENT_MANIFEST_URLS", "\"$contentUrls\"")
    }
    androidResources {
        // The app is Chinese-only. AndroidX/Material ship ~80 locales; keeping
        // only zh (plus the default values/) removes translations the UI can
        // never show and shrinks resources.arsc + res without touching content.
        localeFilters += listOf("zh")
    }
    sourceSets {
        // Expose exported Room schemas to the androidTest assets so the
        // MigrationTestHelper in MigrationTest.kt can resolve 1.json / 2.json.
        getByName("androidTest") {
            assets.srcDirs("$projectDir/schemas")
        }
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

    // Two checks are disabled deliberately, each with a reason that is not
    // "we have not got around to it". Both were verified by hand before being
    // switched off; a lint baseline would hide new findings in the same files.
    lint {
        // This app has no native code at all — no .so, no NDK, no JNI. The ABI
        // split exists purely to name the artifact for 64-bit distribution
        // channels; every ABI runs the same dex. Adding x86_64 would only ship
        // a second identical APK.
        disable += "ChromeOsAbiSupport"
        // False positive: `<adaptive-icon>` is an API 26 element, so the
        // `-v26` qualifier on mipmap-anydpi-v26 is required, not redundant.
        // Renaming the folder to mipmap-anydpi breaks resource linking outright
        // ("resource mipmap/ic_launcher not found") — verified 2026-12-05.
        disable += "ObsoleteSdkInt"
    }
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
    // Room MigrationTestHelper: loads exported schemas and runs the v1 -> v2
    // migration on a device/emulator (see src/androidTest/.../MigrationTest.kt).
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Emit Room's schema so a hand-written migration can be diffed against the
// table Room itself would generate (the v1 -> v2 favorites table).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// AgentDocsContractTest reads these files directly, so Gradle must treat them
// as test inputs; otherwise a docs-only edit can reuse a stale cached result.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    inputs.file(rootProject.file("AGENT.md"))
    inputs.file(rootProject.file("AGENTS.md"))
    inputs.file(rootProject.file("docs/agent/INVARIANTS.md"))
    inputs.file(rootProject.file("docs/agent/ENFORCEMENT.md"))
    // 测试彼此不共享进程状态（Fake DAO、临时目录都自己造），按核数并行。
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
}

// 代码层面能自动判断的部分走这一个入口；静态门禁与文档审计在 CI 里排它前面。
tasks.register("verify") {
    group = "verification"
    description = "Unit tests plus Android lint"
    dependsOn("testDebugUnitTest", "lintDebug")
}


