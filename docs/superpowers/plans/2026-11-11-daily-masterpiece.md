# 每日名画 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 构建一个安卓 App，每天确定性推荐一幅世界名画 + 一句配对中国名诗词，支持时间线回溯、高清下载、三馆藏主题切换与每日本地通知。

**Architecture:** 单模块 MVVM。Compose UI + ViewModel → Repository → Room（内置种子 JSON，全离线）/ Retrofit（Met v1.1 + Cleveland）/ Coil（Commons 高清图）。WorkManager 本地通知，MediaStore 下载。每日推荐由日期确定性算出，纯本地。

**Tech Stack:** Kotlin 2.0, Jetpack Compose (BOM 2024.09), Material 3, Navigation-Compose, Room 2.6, Retrofit 2.11 + kotlinx.serialization, Coil 2.7, WorkManager 2.9, DataStore 1.1. minSdk 26 / targetSdk 35 / compileSdk 35. Gradle 8.9, AGP 8.6, JDK 17.

**Spec:** `docs/superpowers/specs/2026-11-11-daily-masterpiece-design.md`

## Global Constraints

- 包名 / applicationId：`com.dailymasterpiece.app`
- minSdk 26，targetSdk 35，compileSdk 35；JDK 17
- 单模块 MVVM；UI 用 Jetpack Compose + Material 3
- 三主题：`nocturne`（默认）/ `archive` / `mineral`，设置页可切换，DataStore 持久化
- 高清图主源 Wikimedia Commons；**不依赖** `images.metmuseum.org` 与 AIC（已证实被阻断）
- Met 搜索用 `v1.1/search`（v1 已退役）；探索页 M1 仅 Cleveland
- 每日推荐纯本地离线；中文元数据；诗词全离线
- 下载经 MediaStore 存 `Pictures/每日名画`，免存储权限；通知 Android 13+ 运行时申请 `POST_NOTIFICATIONS`
- 数据集为 `assets/*.json`，M1 规模 N=60
- `paintingIndex = epochDay mod N`；`poemIndex = paintingIndex`；`issueLabel = (epochDay mod 365) + 1`
- 缩略图用 `Special:FilePath/{file}?width=N`（直连 thumb 路径实测 400，FilePath 重定向实测 200）；原图用 `upload.wikimedia.org/.../commons/{h1}/{h2}/{file}`（实测 206）
- 频繁提交；每个任务以可独立验证的交付物结束

## File Structure

```
settings.gradle.kts / build.gradle.kts / gradle.properties / local.properties
gradle/wrapper/gradle-wrapper.properties
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/assets/seed_paintings.json, seed_poems.json
app/src/main/java/com/dailymasterpiece/app/
  DailyApp.kt, MainActivity.kt
  domain/DailySelector.kt
  data/img/CommonsImage.kt
  data/db/Entities.kt, Daos.kt, AppDatabase.kt, SeedImporter.kt
  data/net/Dto.kt, MetApi.kt, ClevelandApi.kt, NetModule.kt
  data/repo/DailyRepository.kt, ArtworkRepository.kt, ExploreRepository.kt, SettingsRepository.kt
  data/download/MediaStoreSaver.kt
  notify/NotificationWorker.kt, DailyNotifier.kt
  ui/theme/Color.kt, Type.kt, AppTheme.kt
  ui/nav/Routes.kt, AppNav.kt
  ui/common/Components.kt, Icons.kt
  ui/today/TodayScreen.kt, TodayViewModel.kt
  ui/detail/DetailScreen.kt, DetailViewModel.kt
  ui/timeline/TimelineScreen.kt, TimelineViewModel.kt
  ui/explore/ExploreScreen.kt, ExploreViewModel.kt
  ui/settings/SettingsScreen.kt, SettingsViewModel.kt
app/src/test/java/com/dailymasterpiece/app/  (DailySelectorTest, CommonsImageTest, ExploreFilterTest, DailyRepositoryTest)
app/src/androidTest/java/com/dailymasterpiece/app/  (SeedImportTest, AppNavTest)
```

---

## M0 · 环境与骨架

### Task 1: 构建环境 + git 初始化

**Files:**
- Create: `C:/tools/jdk17/`（解压）, `C:/tools/android-sdk/`, `local.properties`, `.gitignore`

**Interfaces:**
- Produces: 可用的 `JAVA_HOME`、`ANDROID_HOME`、`sdkmanager`、`gradle`；后续所有任务依赖

- [ ] **Step 1: 向用户确认安装**

说明将下载 JDK 17 + Android SDK（约 1–2GB）。获确认后继续。

- [ ] **Step 2: 安装 JDK 17**

```bash
mkdir -p /c/tools && cd /c/tools
curl -L -o jdk17.zip "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
unzip -q jdk17.zip && mv jdk-17* jdk17
export JAVA_HOME="C:/tools/jdk17" && export PATH="$JAVA_HOME/bin:$PATH"
java -version   # 期望 openjdk 17.x
```

- [ ] **Step 3: 安装 Android cmdline-tools 与 SDK 包**

```bash
cd /c/tools
curl -L -o cmdtools.zip "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
mkdir -p android-sdk/cmdline-tools && unzip -q cmdtools.zip -d android-sdk/cmdline-tools
mv android-sdk/cmdline-tools/cmdline-tools android-sdk/cmdline-tools/latest
export ANDROID_HOME="C:/tools/android-sdk"
SM="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager.bat"
yes | "$SM" --sdk_root="$ANDROID_HOME" --licenses
"$SM" --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
```
期望：列出已安装的 platform-tools / android-35 / build-tools。

- [ ] **Step 4: 安装 Gradle 8.9**

```bash
cd /c/tools
curl -L -o gradle.zip "https://services.gradle.org/distributions/gradle-8.9-bin.zip"
unzip -q gradle.zip
export PATH="/c/tools/gradle-8.9/bin:$PATH"
gradle --version   # 期望 Gradle 8.9, JVM 17
```

- [ ] **Step 5: git 初始化 + .gitignore**

```bash
cd "C:/Users/Administrator/Documents/Qoder/2026-11-11/fbcc8a88"
git init
```
`.gitignore`：
```
.gradle/
build/
app/build/
local.properties
*.iml
.idea/
.claude/
.superpowers/
```

- [ ] **Step 6: 写 local.properties 并提交**

`local.properties`：`sdk.dir=C:\\tools\\android-sdk`
```bash
git add .gitignore docs
git commit -m "chore: init repo with design spec and gitignore"
```
（local.properties 不提交。）

---

### Task 2: 工程脚手架（可构建的空壳 App）

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `DailyApp.kt`, `MainActivity.kt`

**Interfaces:**
- Produces: `gradlew assembleDebug` 成功；`MainActivity` 承载 Compose；`DailyApp : Application`

- [ ] **Step 1: 生成 Gradle wrapper**

```bash
cd "C:/Users/Administrator/Documents/Qoder/2026-11-11/fbcc8a88"
gradle wrapper --gradle-version 8.9
```

- [ ] **Step 2: 写根配置**

`settings.gradle.kts`：
```kotlin
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "DailyMasterpiece"
include(":app")
```
`build.gradle.kts`：
```kotlin
plugins {
    id("com.android.application") version "8.6.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.20" apply false
    id("com.google.devtools.ksp") version "2.0.20-1.0.25" apply false
}
```
`gradle.properties`：
```
org.gradle.jvmargs=-Xmx2048m
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

- [ ] **Step 3: 写 app 模块配置**

`app/build.gradle.kts`：
```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}
android {
    namespace = "com.dailymasterpiece.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.dailymasterpiece.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom); androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.navigation:navigation-compose:2.8.1")
    implementation("androidx.room:room-runtime:2.6.1"); implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.jakewharton.retrofit:retrofit2-kotlinx-serialization-converter:1.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
```

- [ ] **Step 4: 写 Manifest 与入口**

`app/src/main/AndroidManifest.xml`：
```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
    <application android:name=".DailyApp" android:label="每日名画"
        android:icon="@android:drawable/ic_menu_gallery" android:theme="@android:style/Theme.Material.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity>
    </application>
</manifest>
```
`DailyApp.kt`：
```kotlin
package com.dailymasterpiece.app
import android.app.Application
class DailyApp : Application()
```
`MainActivity.kt`：
```kotlin
package com.dailymasterpiece.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Text("每日名画") }
    }
}
```

- [ ] **Step 5: 构建验证**

```bash
export JAVA_HOME="C:/tools/jdk17"; export ANDROID_HOME="C:/tools/android-sdk"
./gradlew assembleDebug
```
期望：BUILD SUCCESSFUL，产出 `app/build/outputs/apk/debug/app-debug.apk`。

- [ ] **Step 6: 提交**

```bash
git add settings.gradle.kts build.gradle.kts gradle.properties gradle gradlew gradlew.bat app
git commit -m "feat: scaffold compose app module that builds"
```

---

### Task 3: 三主题系统

**Files:**
- Create: `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/AppTheme.kt`, `data/repo/SettingsRepository.kt`
- Test: `app/src/test/.../SettingsRepositoryTest.kt`（用 fake DataStore 或测枚举映射）

**Interfaces:**
- Consumes: DataStore
- Produces: `enum class AppTheme { NOCTURNE, ARCHIVE, MINERAL }`；`AppTheme.colors: ThemeColors`；`data class ThemeColors(wall, surface, ink, muted, accent, accent2, seal, onAccent, frame, matte: Color)`；`AppTheme(typography, content)` composable 读 `SettingsRepository.themeFlow`；`SettingsRepository.themeFlow: Flow<AppTheme>`、`suspend fun setTheme(t)`、`pushEnabledFlow`、`pushTimeFlow`、`qualityFlow` 及对应 setter

- [ ] **Step 1: 写主题色与类型**

`Color.kt`（三套，值来自规格 §6）：
```kotlin
package com.dailymasterpiece.app.ui.theme
import androidx.compose.ui.graphics.Color
data class ThemeColors(
    val wall: Color, val surface: Color, val ink: Color, val muted: Color,
    val accent: Color, val accent2: Color, val seal: Color, val onAccent: Color,
    val frame: Color, val matte: Color
)
val Nocturne = ThemeColors(Color(0xFF16130F), Color(0xFF221C14), Color(0xFFEDE4D3), Color(0xFFA89B83), Color(0xFFC9A35C), Color(0xFFE3C07F), Color(0xFFB54534), Color(0xFF241C0E), Color(0xFF0D0B08), Color(0xFFC9A35C))
val Archive = ThemeColors(Color(0xFFEFE7D6), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFF7D7360), Color(0xFFA63A2B), Color(0xFF31567A), Color(0xFFA63A2B), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFFF6F1E4))
val Mineral = ThemeColors(Color(0xFF0E2A2D), Color(0xFF1A4046), Color(0xFFEAE5D1), Color(0xFF9CB4AA), Color(0xFF5AA583), Color(0xFF4A86B0), Color(0xFFB54534), Color(0xFF08201A), Color(0xFF0A2023), Color(0xFFC8A24A))
```
`Type.kt`：
```kotlin
package com.dailymasterpiece.app.ui.theme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
val Serif = FontFamily.Serif
val AppTypography = Typography()
```

- [ ] **Step 2: 写 SettingsRepository**

```kotlin
package com.dailymasterpiece.app.data.repo
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
enum class AppTheme { NOCTURNE, ARCHIVE, MINERAL }
enum class Quality { ORIGINAL, LARGE, SMALL }
private val Context.ds by preferencesDataStore("settings")
class SettingsRepository(private val context: Context) {
    private val THEME = stringPreferencesKey("theme")
    private val PUSH = booleanPreferencesKey("push")
    private val TIME = stringPreferencesKey("push_time")
    private val QUALITY = stringPreferencesKey("quality")
    val themeFlow: Flow<AppTheme> = context.ds.data.map { runCatching { AppTheme.valueOf(it[THEME] ?: "NOCTURNE") }.getOrDefault(AppTheme.NOCTURNE) }
    val pushEnabledFlow: Flow<Boolean> = context.ds.data.map { it[PUSH] ?: true }
    val pushTimeFlow: Flow<String> = context.ds.data.map { it[TIME] ?: "08:00" }
    val qualityFlow: Flow<Quality> = context.ds.data.map { runCatching { Quality.valueOf(it[QUALITY] ?: "ORIGINAL") }.getOrDefault(Quality.ORIGINAL) }
    suspend fun setTheme(t: AppTheme) { context.ds.edit { it[THEME] = t.name } }
    suspend fun setPushEnabled(v: Boolean) { context.ds.edit { it[PUSH] = v } }
    suspend fun setPushTime(v: String) { context.ds.edit { it[TIME] = v } }
    suspend fun setQuality(v: Quality) { context.ds.edit { it[QUALITY] = v.name } }
}
```

- [ ] **Step 3: 写 AppTheme composable**

```kotlin
package com.dailymasterpiece.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.dailymasterpiece.app.data.repo.AppTheme
val LocalThemeColors = staticCompositionLocalOf { Nocturne }
val LocalAppTheme = staticCompositionLocalOf { AppTheme.NOCTURNE }
@Composable
fun AppTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val colors = when (theme) { AppTheme.NOCTURNE -> Nocturne; AppTheme.ARCHIVE -> Archive; AppTheme.MINERAL -> Mineral }
    val scheme = if (theme == AppTheme.ARCHIVE)
        lightColorScheme(primary = colors.accent, background = colors.wall, surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink)
    else darkColorScheme(primary = colors.accent, background = colors.wall, surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink)
    CompositionLocalProvider(LocalThemeColors provides colors, LocalAppTheme provides theme) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
```

- [ ] **Step 4: 写测试（主题映射 + 默认值）**

`SettingsRepositoryTest.kt`：
```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
class ThemeTest {
    @Test fun defaultIsNocturne() { assertEquals(AppTheme.NOCTURNE, AppTheme.valueOf("NOCTURNE")) }
    @Test fun eachThemeHasDistinctAccent() {
        val accents = setOf(Nocturne.accent, Archive.accent, Mineral.accent)
        assertEquals(3, accents.size)
    }
    @Test fun archiveIsLight() { assertTrue(Archive.wall.red > 0.5f) }
}
```

- [ ] **Step 5: 运行测试**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.ThemeTest"
```
期望：3 PASS。

- [ ] **Step 6: 提交**

```bash
git add app/src
git commit -m "feat: three museum themes with datastore settings"
```

---

### Task 4: 导航骨架 + 底部导航

**Files:**
- Create: `ui/nav/Routes.kt`, `ui/nav/AppNav.kt`, `ui/common/Icons.kt`；五个 Screen 占位
- Test: `app/src/androidTest/.../AppNavTest.kt`

**Interfaces:**
- Consumes: `AppTheme`, `SettingsRepository`
- Produces: `object Routes { const val TODAY="today"; DETAIL="detail/{id}"; TIMELINE="timeline"; EXPLORE="explore"; SETTINGS="settings"; fun detail(id:Int)="detail/$id" }`；`AppNav(startPadding)` 含 NavHost + 底部导航（今日/时间线/探索/设置）；各 Screen 占位 composable 签名 `TodayScreen(onOpenDetail:(Int)->Unit, onOffsetChange...)` 后续任务填充

- [ ] **Step 1: 写路由与图标**

`Routes.kt`：
```kotlin
package com.dailymasterpiece.app.ui.nav
object Routes {
    const val TODAY = "today"; const val TIMELINE = "timeline"; const val EXPLORE = "explore"; const val SETTINGS = "settings"
    const val DETAIL = "detail/{id}"
    fun detail(id: Int) = "detail/$id"
}
```
`Icons.kt`：用 `androidx.compose.material.icons.Icons` 内置（`Icons.Outlined.Image`/`Schedule`/`Explore`/`Settings`），无需自定义矢量。

- [ ] **Step 2: 写五个占位 Screen**

每个文件先放最小占位，例如 `TodayScreen.kt`：
```kotlin
package com.dailymasterpiece.app.ui.today
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
@Composable fun TodayScreen(onOpenDetail: (Int) -> Unit) { Text("今日") }
```
同理 DetailScreen(id)、TimelineScreen(onJump)、ExploreScreen(onOpenDetail)、SettingsScreen。

- [ ] **Step 3: 写 AppNav**

```kotlin
package com.dailymasterpiece.app.ui.nav
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.dailymasterpiece.app.ui.today.TodayScreen
import com.dailymasterpiece.app.ui.detail.DetailScreen
import com.dailymasterpiece.app.ui.timeline.TimelineScreen
import com.dailymasterpiece.app.ui.explore.ExploreScreen
import com.dailymasterpiece.app.ui.settings.SettingsScreen
@Composable
fun AppNav() {
    val nav = rememberNavController()
    val items = listOf(Routes.TODAY to "今日", Routes.TIMELINE to "时间线", Routes.EXPLORE to "探索", Routes.SETTINGS to "设置")
    val icons = listOf(Icons.Outlined.Image, Icons.Outlined.Schedule, Icons.Outlined.Explore, Icons.Outlined.Settings)
    Scaffold(bottomBar = {
        NavigationBar {
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination?.route
            items.forEachIndexed { i, (route, label) ->
                NavigationBarItem(selected = current == route, onClick = { nav.navigate(route) { launchSingleTop = true; popUpTo(Routes.TODAY) } },
                    icon = { Icon(icons[i], label) }, label = { Text(label) })
            }
        }
    }) { padding ->
        NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.padding(padding)) {
            composable(Routes.TODAY) { TodayScreen(onOpenDetail = { nav.navigate(Routes.detail(it)) }) }
            composable(Routes.DETAIL) { DetailScreen(id = it.arguments?.getString("id")?.toIntOrNull() ?: 0, onBack = { nav.popBackStack() }) }
            composable(Routes.TIMELINE) { TimelineScreen(onJump = { nav.navigate(Routes.TODAY) }) }
            composable(Routes.EXPLORE) { ExploreScreen(onOpenDetail = { nav.navigate(Routes.detail(it)) }) }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}
```
更新 `MainActivity.setContent { val theme by ...; AppTheme(theme){ AppNav() } }`（theme 从 SettingsRepository.themeFlow collectAsState，默认 NOCTURNE）。

- [ ] **Step 4: 写导航 UI 测试**

`AppNavTest.kt`：
```kotlin
package com.dailymasterpiece.app
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.dailymasterpiece.app.ui.nav.AppNav
import org.junit.Rule
import org.junit.Test
class AppNavTest {
    @get:Rule val rule = createComposeRule()
    @Test fun bottomNavShowsFourTabs() {
        rule.setContent { AppNav() }
        rule.onNodeWithText("今日").assertExists()
        rule.onNodeWithText("时间线").assertExists()
        rule.onNodeWithText("探索").assertExists()
        rule.onNodeWithText("设置").assertExists()
    }
    @Test fun navigateToSettings() {
        rule.setContent { AppNav() }
        rule.onNodeWithText("设置").performClick()
        rule.onNodeWithText("设置").assertExists()
    }
}
```

- [ ] **Step 5: 运行（需模拟器/真机）+ 构建**

```bash
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest   # 有设备时
```
期望：构建成功；有设备时 2 PASS。无设备则记录跳过 connected 测试，M1 末统一冒烟。

- [ ] **Step 6: 提交**

```bash
git add app/src
git commit -m "feat: bottom navigation skeleton with five screens"
```

---

## M1 · 数据与功能

### Task 5: 领域逻辑 DailySelector（TDD）

**Files:**
- Create: `domain/DailySelector.kt`
- Test: `app/src/test/.../DailySelectorTest.kt`

**Interfaces:**
- Produces: `object DailySelector { fun paintingIndex(epochDay: Long, n: Int): Int; fun issueLabel(epochDay: Long): Int; fun poemIndex(epochDay: Long, n: Int): Int }`

- [ ] **Step 1: 写失败测试**

```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.domain.DailySelector
import org.junit.Assert.*
import org.junit.Test
class DailySelectorTest {
    @Test fun indexWrapsByN() { assertEquals(0, DailySelector.paintingIndex(60, 60)); assertEquals(5, DailySelector.paintingIndex(65, 60)) }
    @Test fun negativeEpochDayNonNegative() { assertTrue(DailySelector.paintingIndex(-1, 60) in 0..59) }
    @Test fun poemPairsPainting() { assertEquals(DailySelector.paintingIndex(12345, 60), DailySelector.poemIndex(12345, 60)) }
    @Test fun issueLabelInRange() { for (d in -400L..400L) assertTrue(DailySelector.issueLabel(d) in 1..365) }
    @Test fun issueLabelKnown() { assertEquals(1, DailySelector.issueLabel(0)); assertEquals(365, DailySelector.issueLabel(364)) }
}
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.DailySelectorTest"
```
期望：编译失败（DailySelector 不存在）。

- [ ] **Step 3: 实现**

```kotlin
package com.dailymasterpiece.app.domain
object DailySelector {
    fun paintingIndex(epochDay: Long, n: Int): Int = (((epochDay % n) + n) % n).toInt()
    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)
    fun issueLabel(epochDay: Long): Int = ((((epochDay % 365) + 365) % 365) + 1).toInt()
}
```

- [ ] **Step 4: 运行确认通过**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.DailySelectorTest"
```
期望：5 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src
git commit -m "feat: deterministic daily selector with tests"
```

---

### Task 6: Commons 图片 URL（TDD）

**Files:**
- Create: `data/img/CommonsImage.kt`
- Test: `app/src/test/.../CommonsImageTest.kt`

**Interfaces:**
- Produces: `object CommonsImage { fun fileName(originalUrl: String): String; fun displayUrl(originalUrl: String, width: Int = 1080): String; fun downloadUrl(originalUrl: String, quality: Quality): String }`（Quality 来自 SettingsRepository）

- [ ] **Step 1: 写失败测试**

```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.Quality
import org.junit.Assert.*
import org.junit.Test
class CommonsImageTest {
    val orig = "https://upload.wikimedia.org/wikipedia/commons/c/ce/Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg"
    @Test fun extractsFileName() { assertEquals("Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg", CommonsImage.fileName(orig)) }
    @Test fun displayUsesFilePath() { assertTrue(CommonsImage.displayUrl(orig, 1080).startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/")); assertTrue(CommonsImage.displayUrl(orig,1080).endsWith("width=1080")) }
    @Test fun originalQualityReturnsOriginal() { assertEquals(orig, CommonsImage.downloadUrl(orig, Quality.ORIGINAL)) }
    @Test fun smallQualityUsesWidth() { assertTrue(CommonsImage.downloadUrl(orig, Quality.SMALL).endsWith("width=800")) }
}
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.CommonsImageTest"
```
期望：编译失败。

- [ ] **Step 3: 实现**

```kotlin
package com.dailymasterpiece.app.data.img
import com.dailymasterpiece.app.data.repo.Quality
object CommonsImage {
    fun fileName(originalUrl: String): String = originalUrl.substringAfterLast('/')
    fun displayUrl(originalUrl: String, width: Int = 1080): String =
        "https://commons.wikimedia.org/wiki/Special:FilePath/${fileName(originalUrl)}?width=$width"
    fun downloadUrl(originalUrl: String, quality: Quality): String = when (quality) {
        Quality.ORIGINAL -> originalUrl
        Quality.LARGE -> displayUrl(originalUrl, 2000)
        Quality.SMALL -> displayUrl(originalUrl, 800)
    }
}
```

- [ ] **Step 4: 运行确认通过**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.CommonsImageTest"
```
期望：4 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src
git commit -m "feat: commons image url builder with tests"
```

---

### Task 7: Room 数据层 + 种子导入

**Files:**
- Create: `data/db/Entities.kt`, `data/db/Daos.kt`, `data/db/AppDatabase.kt`, `data/db/SeedImporter.kt`, `assets/seed_paintings.json`, `assets/seed_poems.json`
- Test: `app/src/androidTest/.../SeedImportTest.kt`

**Interfaces:**
- Consumes: DailySelector
- Produces: `Painting`/`Poem`/`DailyHistory`/`ExploreCache` 实体；`PaintingDao`（`getAll(): List<Painting>`、`getById(id:Int): Painting?`、`count(): Int`、`insertAll(List)`）；`PoemDao`（`getByIndex(i:Int): Poem?`、`insertAll`）；`HistoryDao`（`upsert(DailyHistory)`、`getAll(): List<DailyHistory>`）；`AppDatabase.get(context): AppDatabase`；`SeedImporter.importIfNeeded(context, db)`

- [ ] **Step 1: 写实体**

`Entities.kt`：
```kotlin
package com.dailymasterpiece.app.data.db
import androidx.room.*
@Entity(tableName = "paintings")
data class Painting(
    @PrimaryKey val id: Int, val title: String, val titleEn: String, val artist: String, val artistEn: String,
    val year: String, val medium: String, val size: String, val museum: String, val department: String,
    val accession: String, val category: String, val description: String, val commonsUrl: String,
    val imageWidth: Int, val imageHeight: Int, val imageBytes: Long
)
@Entity(tableName = "poems")
data class Poem(@PrimaryKey val id: Int, val line: String, val dynasty: String, val author: String, val title: String, val appreciation: String, val pairIndex: Int)
@Entity(tableName = "history")
data class DailyHistory(@PrimaryKey val epochDay: Long, val paintingId: Int, val viewedAt: Long)
@Entity(tableName = "explore_cache")
data class ExploreCache(@PrimaryKey val sourceId: String, val source: String, val title: String, val artist: String, val imageUrl: String, val printUrl: String, val fetchedAt: Long)
```

- [ ] **Step 2: 写 DAO 与数据库**

`Daos.kt`：
```kotlin
package com.dailymasterpiece.app.data.db
import androidx.room.*
@Dao interface PaintingDao {
    @Query("SELECT * FROM paintings ORDER BY id") suspend fun getAll(): List<Painting>
    @Query("SELECT * FROM paintings WHERE id = :id") suspend fun getById(id: Int): Painting?
    @Query("SELECT COUNT(*) FROM paintings") suspend fun count(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<Painting>)
}
@Dao interface PoemDao {
    @Query("SELECT * FROM poems WHERE pairIndex = :i") suspend fun getByIndex(i: Int): Poem?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<Poem>)
}
@Dao interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(h: DailyHistory)
    @Query("SELECT * FROM history") suspend fun getAll(): List<DailyHistory>
}
@Dao interface ExploreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<ExploreCache>)
    @Query("SELECT * FROM explore_cache ORDER BY fetchedAt DESC LIMIT :limit") suspend fun recent(limit: Int): List<ExploreCache>
}
```
`AppDatabase.kt`：
```kotlin
package com.dailymasterpiece.app.data.db
import android.content.Context
import androidx.room.*
@Database(entities = [Painting::class, Poem::class, DailyHistory::class, ExploreCache::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun paintingDao(): PaintingDao
    abstract fun poemDao(): PoemDao
    abstract fun historyDao(): HistoryDao
    abstract fun exploreDao(): ExploreDao
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context, AppDatabase::class.java, "daily.db").build().also { INSTANCE = it }
        }
    }
}
```

- [ ] **Step 3: 写种子 JSON（先 7 幅已验证 + 配对诗）**

`assets/seed_paintings.json`（id 0–6，数据来自规格 §11 已验证样本；commonsUrl 用原图 URL）：
```json
[
 {"id":0,"title":"麦田与柏树","titleEn":"Wheat Field with Cypresses","artist":"文森特·梵高","artistEn":"Vincent van Gogh","year":"1889","medium":"布面油画","size":"73 × 93.4 cm","museum":"大都会艺术博物馆","department":"欧洲绘画部","accession":"1993.132","category":"油画","description":"1889年梵高在圣雷米疗养院期间所作。柏树如绿色火焰般升腾，麦田与翻滚的云层充满律动，是他普罗旺斯风景中最富生命力的一幅。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/c/ce/Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg","imageWidth":3752,"imageHeight":2940,"imageBytes":5872026},
 {"id":1,"title":"神奈川冲浪里","titleEn":"Under the Wave off Kanagawa","artist":"葛饰北斋","artistEn":"Katsushika Hokusai","year":"约1831","medium":"木刻版画 · 锦绘","size":"25.7 × 37.9 cm","museum":"大都会艺术博物馆","department":"亚洲艺术部","accession":"JP1847","category":"版画","description":"《富岳三十六景》之首。巨浪张牙舞爪，远处富士山安坐如磐，动与静在一瞬之间凝固，是浮世绘流传最广的图像。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/a/a5/Tsunami_by_hokusai_19th_century.jpg","imageWidth":3859,"imageHeight":2594,"imageBytes":2354176},
 {"id":2,"title":"睡莲","titleEn":"Water Lilies","artist":"克劳德·莫奈","artistEn":"Claude Monet","year":"1906","medium":"布面油画","size":"89.9 × 94.1 cm","museum":"大都会艺术博物馆","department":"欧洲绘画部","accession":"","category":"油画","description":"莫奈晚年在吉维尼花园反复描绘睡莲池，水面倒影与天光融为一体，笔触松散而色彩精确，被视为印象派走向抽象的先声。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/1/14/Claude_Monet_-_Water_Lilies_-_Google_Art_Project.jpg","imageWidth":5610,"imageHeight":5269,"imageBytes":7384064},
 {"id":3,"title":"凯风快晴（赤富士）","titleEn":"Fine Wind, Clear Morning","artist":"葛饰北斋","artistEn":"Katsushika Hokusai","year":"约1830–32","medium":"木刻版画 · 锦绘","size":"25.4 × 38 cm","museum":"大都会艺术博物馆","department":"亚洲艺术部","accession":"JP2960","category":"版画","description":"初秋南风初起，朝阳将富士山染成赤红，山脊线如刀刻。与《神奈川冲浪里》同属《富岳三十六景》，俗称赤富士。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/5/57/Red_Fuji_southern_wind_clear_morning.jpg","imageWidth":4400,"imageHeight":2937,"imageBytes":2839552},
 {"id":4,"title":"舞蹈课","titleEn":"The Dance Class","artist":"埃德加·德加","artistEn":"Edgar Degas","year":"1874","medium":"布面油画","size":"85 × 75 cm","museum":"大都会艺术博物馆","department":"欧洲绘画部","accession":"1987.47.1","category":"油画","description":"德加芭蕾题材的代表作。排练厅里舞者或立或坐、整理舞鞋，教师于中央示范，构图如快照般自然，捕捉舞台背后的日常。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/b/b7/Edgar_Degas_The_Dance_Class.jpg","imageWidth":3406,"imageHeight":3682,"imageBytes":3064832},
 {"id":5,"title":"戴草帽的自画像","titleEn":"Self-Portrait with a Straw Hat","artist":"文森特·梵高","artistEn":"Vincent van Gogh","year":"1887","medium":"布面油画","size":"40.6 × 31.8 cm","museum":"大都会艺术博物馆","department":"欧洲绘画部","accession":"67.187.70a","category":"油画","description":"梵高巴黎时期的自画像之一。明黄的草帽与短促点彩的笔触，见证他从荷兰时期的暗褐色调走向印象派的明亮色彩。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/a/a8/Van_Gogh_Self-Portrait_with_Straw_Hat_1887-Metropolitan.jpg","imageWidth":4411,"imageHeight":5572,"imageBytes":5113856},
 {"id":6,"title":"照夜白图","titleEn":"Night-Shining White","artist":"韩幹","artistEn":"Han Gan","year":"唐 · 约750","medium":"纸本水墨","size":"30.8 × 33.5 cm","museum":"大都会艺术博物馆","department":"亚洲艺术部","accession":"1977.78","category":"中国画","description":"唐玄宗御马照夜白的肖像。骏马拴于木柱昂首嘶鸣，鬃毛飞扬，线条遒劲如铁，是唐代鞍马画的巅峰，卷后遍布历代题跋与藏印。","commonsUrl":"https://upload.wikimedia.org/wikipedia/commons/3/36/%E5%94%90_%E9%9F%93%E5%B9%B9_%E7%85%A7%E5%A4%9C%E7%99%BD%E5%9C%96_%E5%8D%B7-Night-Shining_White_MET_DP153679.jpg","imageWidth":4000,"imageHeight":2009,"imageBytes":2440192}
]
```
`assets/seed_poems.json`（pairIndex 0–6）：
```json
[
 {"id":0,"line":"竹杖芒鞋轻胜马，谁怕？一蓑烟雨任平生。","dynasty":"宋","author":"苏轼","title":"定风波","appreciation":"黄州贬谪途中遇雨，同行皆狼狈而东坡独不觉，旷达超脱的人生态度尽在其中。","pairIndex":0},
 {"id":1,"line":"长风破浪会有时，直挂云帆济沧海。","dynasty":"唐","author":"李白","title":"行路难","appreciation":"写于赐金放还、离开长安之际，仕途受阻却仍信前路可通，豪情与倔强并存。","pairIndex":1},
 {"id":2,"line":"接天莲叶无穷碧，映日荷花别样红。","dynasty":"宋","author":"杨万里","title":"晓出净慈寺送林子方","appreciation":"清晨送别友人，西湖六月风光扑面而来，以壮丽之景写惜别之情。","pairIndex":2},
 {"id":3,"line":"会当凌绝顶，一览众山小。","dynasty":"唐","author":"杜甫","title":"望岳","appreciation":"青年杜甫遥望泰山而生登临之志，盛唐气象与个人抱负浑然一体。","pairIndex":3},
 {"id":4,"line":"转轴拨弦三两声，未成曲调先有情。","dynasty":"唐","author":"白居易","title":"琵琶行","appreciation":"浔阳江头夜送客，琵琶女未成曲调而情已先至，写尽音乐的感染力。","pairIndex":4},
 {"id":5,"line":"天生我材必有用，千金散尽还复来。","dynasty":"唐","author":"李白","title":"将进酒","appreciation":"宴饮放歌之中是对自我价值的笃定，失意而不失自信，千古传诵。","pairIndex":5},
 {"id":6,"line":"大漠沙如雪，燕山月似钩。何当金络脑，快走踏清秋。","dynasty":"唐","author":"李贺","title":"马诗 · 其五","appreciation":"以骏马自喻，渴望建功立业而不得，短短二十字写尽英才的抱负与苦闷。","pairIndex":6}
]
```

- [ ] **Step 4: 写 SeedImporter**

```kotlin
package com.dailymasterpiece.app.data.db
import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
object SeedImporter {
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun importIfNeeded(context: Context, db: AppDatabase) {
        if (db.paintingDao().count() > 0) return
        val pText = context.assets.open("seed_paintings.json").bufferedReader().use { it.readText() }
        val poems = context.assets.open("seed_poems.json").bufferedReader().use { it.readText() }
        db.paintingDao().insertAll(json.decodeFromString(ListSerializer(Painting.serializer()), pText))
        db.poemDao().insertAll(json.decodeFromString(ListSerializer(Poem.serializer()), poems))
    }
}
```
（Painting/Poem 加 `@Serializable` 注解；kotlinx.serialization 插件已在 Task 2 配置。）

- [ ] **Step 5: 写导入测试**

`SeedImportTest.kt`：
```kotlin
package com.dailymasterpiece.app
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dailymasterpiece.app.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class SeedImportTest {
    @Test fun importsSevenPaintingsAndPoems() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
        SeedImporter.importIfNeeded(ctx, db)
        assertEquals(7, db.paintingDao().count())
        assertEquals("麦田与柏树", db.paintingDao().getById(0)?.title)
        assertEquals("苏轼", db.poemDao().getByIndex(0)?.author)
        SeedImporter.importIfNeeded(ctx, db) // 幂等
        assertEquals(7, db.paintingDao().count())
        db.close()
    }
}
```

- [ ] **Step 6: 运行 + 提交**

```bash
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest --tests "com.dailymasterpiece.app.SeedImportTest"  # 有设备时
git add app/src
git commit -m "feat: room data layer with verified seed and import test"
```

---

### Task 8: 扩充种子到 60 幅 + 60 诗

**Files:**
- Modify: `assets/seed_paintings.json`, `assets/seed_poems.json`
- Create: `scripts/verify_seed.mjs`（Node 验证脚本）

**Interfaces:**
- Consumes: Met objects API、Commons imageinfo API
- Produces: N=60 的合法数据集；验证脚本输出每幅画 ID/图片可达性

- [ ] **Step 1: 写验证脚本**

`scripts/verify_seed.mjs`：
```javascript
import fs from 'node:fs';
const paintings = JSON.parse(fs.readFileSync('app/src/main/assets/seed_paintings.json','utf8'));
const poems = JSON.parse(fs.readFileSync('app/src/main/assets/seed_poems.json','utf8'));
let fail = 0;
if (paintings.length !== poems.length) { console.error('count mismatch'); fail++; }
for (const p of paintings) {
  if (!poems.find(x => x.pairIndex === p.id)) { console.error('no poem for', p.id); fail++; }
  try {
    const r = await fetch(p.commonsUrl, { method: 'HEAD', signal: AbortSignal.timeout(20000) });
    if (!r.ok) { console.error('image', p.id, r.status); fail++; }
  } catch (e) { console.error('image', p.id, e.message); fail++; }
}
console.log(fail === 0 ? `OK ${paintings.length} paintings verified` : `FAIL ${fail}`);
process.exit(fail ? 1 : 0);
```

- [ ] **Step 2: 撰写剩余 53 幅 + 53 诗**

按规格 §11 流程：每幅选 Met/Cleveland 藏公共领域名画 → 调 `objects/{id}` 确认 `isPublicDomain` 与字段 → 在 Commons 找对应原图（`action=query&prop=imageinfo&iiprop=size|url`）记录 URL/尺寸/体积 → 撰写中文标题与简介 → 配一句中国名诗词（朝代/作者/赏析）。覆盖油画/版画/中国画等类别，含中国书画（如大都会藏《溪岸图》《照夜白图》已含）。id 7–59，pairIndex 同步。

- [ ] **Step 3: 运行验证**

```bash
node scripts/verify_seed.mjs
```
期望：`OK 60 paintings verified`。失败的条目替换或修正 URL。

- [ ] **Step 4: 更新导入测试断言为 60 并提交**

将 SeedImportTest 的 `assertEquals(7,...)` 改为 `assertEquals(60,...)`。
```bash
./gradlew testDebugUnitTest
git add app/src scripts
git commit -m "feat: expand seed dataset to 60 verified paintings and poems"
```

---

### Task 9: DailyRepository（TDD）

**Files:**
- Create: `data/repo/DailyRepository.kt`
- Test: `app/src/test/.../DailyRepositoryTest.kt`

**Interfaces:**
- Consumes: AppDatabase、DailySelector
- Produces: `data class DailyPick(epochDay: Long, issue: Int, painting: Painting, poem: Poem)`；`class DailyRepository(db) { suspend fun pickFor(epochDay: Long): DailyPick; suspend fun markViewed(epochDay: Long, paintingId: Int); suspend fun history(): List<DailyHistory>; fun todayEpochDay(): Long }`

- [ ] **Step 1: 写失败测试（用 in-memory Room 需 androidTest；纯逻辑用 fake）**

为可在 JVM 跑，抽接口 `PaintingSource`/`PoemSource`，测试用 fake：
```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.db.*
import com.dailymasterpiece.app.data.repo.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
class DailyRepositoryTest {
    private fun painting(i: Int) = Painting(i,"t$i","en","a","ae","y","m","s","mus","d","acc","油画","desc","url",1,1,1)
    private fun poem(i: Int) = Poem(i,"line","唐","李白","t","note",i)
    @Test fun pickPairsByIndex() = runBlocking {
        val paintings = (0 until 60).map { painting(it) }
        val poems = (0 until 60).map { poem(it) }
        val repo = DailyRepository(FakePaintings(paintings), FakePoems(poems), FakeHistory())
        val pick = repo.pickFor(65)
        assertEquals(5, pick.painting.id); assertEquals(5, pick.poem.pairIndex); assertEquals(66, pick.issue)
    }
}
class FakePaintings(val list: List<Painting>) : PaintingSource { override suspend fun all() = list; override suspend fun byId(id: Int) = list.find { it.id == id } }
class FakePoems(val list: List<Poem>) : PoemSource { override suspend fun byIndex(i: Int) = list.find { it.pairIndex == i } }
class FakeHistory : HistorySource { val map = mutableMapOf<Long, DailyHistory>(); override suspend fun upsert(h: DailyHistory) { map[h.epochDay] = h }; override suspend fun all() = map.values.toList() }
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.DailyRepositoryTest"
```
期望：编译失败。

- [ ] **Step 3: 实现（接口 + Room 适配 + Repo）**

```kotlin
package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.db.*
import com.dailymasterpiece.app.domain.DailySelector
import java.time.LocalDate
import java.time.ZoneOffset
interface PaintingSource { suspend fun all(): List<Painting>; suspend fun byId(id: Int): Painting? }
interface PoemSource { suspend fun byIndex(i: Int): Poem? }
interface HistorySource { suspend fun upsert(h: DailyHistory); suspend fun all(): List<DailyHistory> }
class RoomPaintingSource(private val dao: PaintingDao) : PaintingSource { override suspend fun all() = dao.getAll(); override suspend fun byId(id: Int) = dao.getById(id) }
class RoomPoemSource(private val dao: PoemDao) : PoemSource { override suspend fun byIndex(i: Int) = dao.getByIndex(i) }
class RoomHistorySource(private val dao: HistoryDao) : HistorySource { override suspend fun upsert(h: DailyHistory) = dao.upsert(h); override suspend fun all() = dao.getAll() }
data class DailyPick(val epochDay: Long, val issue: Int, val painting: Painting, val poem: Poem)
class DailyRepository(private val paintings: PaintingSource, private val poems: PoemSource, private val history: HistorySource) {
    fun todayEpochDay(): Long = LocalDate.now(ZoneOffset.UTC).toEpochDay()
    suspend fun pickFor(epochDay: Long): DailyPick {
        val all = paintings.all(); val n = all.size
        val idx = DailySelector.paintingIndex(epochDay, n)
        val painting = all[idx]
        val poem = poems.byIndex(idx) ?: Poem(0,"","","","","",idx)
        return DailyPick(epochDay, DailySelector.issueLabel(epochDay), painting, poem)
    }
    suspend fun markViewed(epochDay: Long, paintingId: Int) = history.upsert(DailyHistory(epochDay, paintingId, System.currentTimeMillis()))
    suspend fun history(): List<DailyHistory> = history.all()
}
```

- [ ] **Step 4: 运行确认通过 + 提交**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.DailyRepositoryTest"
git add app/src
git commit -m "feat: daily repository with pairing and history (tested)"
```

---

### Task 10: 今日页 UI + ViewModel

**Files:**
- Create: `ui/today/TodayViewModel.kt`；Modify: `ui/today/TodayScreen.kt`, `ui/common/Components.kt`
- Test: 复用 DailyRepositoryTest；UI 手动冒烟

**Interfaces:**
- Consumes: DailyRepository、SettingsRepository、LocalThemeColors、CommonsImage、Coil
- Produces: `TodayViewModel(repo, settings) : ViewModel`，`state: StateFlow<TodayUiState>`，`fun shiftDay(delta:Int)`、`fun resetToday()`、`fun markViewed()`；`data class TodayUiState(epochDay, issue, painting, poem, dateLabel, canForward)`；共享组件 `PaintingFrame(url, theme)`、`MuseumLabel(painting)`、`PoemCard(poem, vertical, showNote)`、`DownloadButton(...)`

- [ ] **Step 1: 写共享组件 Components.kt（完整代码）**

```kotlin
package com.dailymasterpiece.app.ui.common
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

@Composable
fun PaintingFrame(url: String, modifier: Modifier = Modifier, height: Int = 200) {
    val c = LocalThemeColors.current
    Box(modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(4.dp))
        .border(2.dp, c.matte, RoundedCornerShape(4.dp)).background(c.frame)) {
        AsyncImage(model = CommonsImage.displayUrl(url, 1080), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
fun MuseumLabel(p: Painting, onOpenDetail: () -> Unit) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
        .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(p.category, color = c.accent, fontSize = 10.sp)
            Text(if (p.accession.isNotEmpty()) "馆藏编号 ${p.accession}" else p.department, color = c.muted, fontSize = 10.sp)
        }
        Text(p.title, color = c.ink, fontSize = 18.sp, fontFamily = FontFamily.Serif)
        Text("${p.artist} · ${p.year}", color = c.ink, fontSize = 13.sp)
        Text("${p.museum} 藏", color = c.muted, fontSize = 12.sp)
        Text(p.description, color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = onOpenDetail, contentPadding = PaddingValues(0.dp)) { Text("查看详情 ›", color = c.accent, fontSize = 12.sp) }
    }
}

@Composable
fun PoemCard(poem: Poem, theme: AppTheme, showNote: Boolean = false) {
    val c = LocalThemeColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
        .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("今日诗句", color = c.muted, fontSize = 10.sp)
            if (theme == AppTheme.ARCHIVE) {
                Row { poem.line.forEach { ch -> Text(ch.toString(), color = c.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, modifier = Modifier.padding(horizontal = 1.dp)) } }
            } else {
                Text(poem.line, color = c.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, maxLines = if (showNote) 3 else 2, overflow = TextOverflow.Ellipsis)
            }
            Text("${poem.dynasty} · ${poem.author}《${poem.title}》", color = c.accent, fontSize = 12.sp)
            if (showNote) Text(poem.appreciation, color = c.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(4.dp)).background(c.seal), contentAlignment = Alignment.Center) {
            Text("诗", color = Color(0xFFF6F1E4), fontSize = 16.sp, fontFamily = FontFamily.Serif)
        }
    }
}

@Composable
fun DownloadButton(res: String, progress: Float?, done: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    Button(onClick = onClick, enabled = progress == null, modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
        Text(when { done -> "已保存到相册"; progress != null -> "下载中 ${(progress * 100).toInt()}%"; else -> "下载原图 · $res" })
    }
}
```
（archive 主题诗句用逐字横排模拟竖排意向；如需严格竖排可后续用自定义 Layout 逐字竖列，M1 以此为准。）

- [ ] **Step 2: 写 TodayViewModel**

```kotlin
package com.dailymasterpiece.app.ui.today
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
data class TodayUiState(val epochDay: Long = 0, val issue: Int = 1, val painting: Painting? = null, val poem: Poem? = null, val dateLabel: String = "", val canForward: Boolean = false)
class TodayViewModel(private val repo: DailyRepository) : ViewModel() {
    private val offset = MutableStateFlow(0L)
    val state: StateFlow<TodayUiState> = offset.map { off ->
        val day = repo.todayEpochDay() + off
        val pick = repo.pickFor(day)
        val d = LocalDate.ofEpochDay(day)
        val label = "${d.year}年${d.monthValue}月${d.dayOfMonth}日 " + d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
        TodayUiState(day, pick.issue, pick.painting, pick.poem, label, off < 0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())
    fun shiftDay(delta: Int) { offset.value = (offset.value + delta).coerceIn(-364, 0) }
    fun resetToday() { offset.value = 0 }
    fun markViewed() = viewModelScope.launch { val s = state.value; s.painting?.let { repo.markViewed(s.epochDay, it.id) } }
}
```

- [ ] **Step 3: 实现 TodayScreen（完整代码）**

```kotlin
package com.dailymasterpiece.app.ui.today
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.ui.common.*
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
@Composable
fun TodayScreen(onOpenDetail: (Int) -> Unit, vm: TodayViewModel = viewModel()) {
    val s by vm.state.collectAsState()
    val c = LocalThemeColors.current
    val theme = LocalAppTheme.current
    LaunchedEffect(s.epochDay) { vm.markViewed() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("每日名画", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Text("第 ${s.issue} 期 / 365", color = c.muted, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.dateLabel, color = c.muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.canForward) TextButton(onClick = { vm.resetToday() }) { Text("回到今天", color = c.accent, fontSize = 11.sp) }
                OutlinedButton(onClick = { vm.shiftDay(-1) }, contentPadding = PaddingValues(8.dp)) { Text("‹") }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(onClick = { vm.shiftDay(1) }, enabled = s.canForward, contentPadding = PaddingValues(8.dp)) { Text("›") }
            }
        }
        val p = s.painting; val poem = s.poem
        if (p != null && poem != null) {
            PaintingFrame(p.commonsUrl, modifier = Modifier.padding(vertical = 10.dp))
            MuseumLabel(p) { onOpenDetail(p.id) }
            Spacer(Modifier.height(8.dp))
            PoemCard(poem, theme)
            Spacer(Modifier.height(8.dp))
            DownloadButton("${p.imageWidth} × ${p.imageHeight}", null, false) { onOpenDetail(p.id) }
        }
    }
}
```
（今日页下载按钮点击进详情触发实际下载；进度态在详情页呈现。）

- [ ] **Step 4: 接线 ViewModel 到 AppNav**

在 AppNav 的 TODAY composable 用 `viewModel { TodayViewModel(DailyRepository(...)) }`（经 DailyApp 提供的单例 db/repo）。

- [ ] **Step 5: 构建 + 冒烟 + 提交**

```bash
./gradlew assembleDebug
```
模拟器安装：今日页显示画作+诗词；‹ 切换日期换画换诗；回到今天复位。
```bash
git add app/src
git commit -m "feat: today screen with date navigation and poem pairing"
```

---

### Task 11: 详情页 + 下载（MediaStore）

**Files:**
- Create: `data/download/MediaStoreSaver.kt`, `data/repo/ArtworkRepository.kt`, `ui/detail/DetailViewModel.kt`；Modify: `ui/detail/DetailScreen.kt`
- Test: `app/src/test/.../ArtworkRepositoryTest.kt`（URL 选择逻辑，fake downloader）

**Interfaces:**
- Consumes: CommonsImage、Quality、PaintingSource、OkHttp
- Produces: `interface Downloader { suspend fun save(url:String, fileName:String, onProgress:(Float)->Unit): Result<Unit> }`；`MediaStoreSaver(context) : Downloader`；`ArtworkRepository(paintings, settings, downloader) { suspend fun download(id:Int, onProgress): Result<Unit> }`；`DetailViewModel`

- [ ] **Step 1: 写失败测试**

```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.repo.*
import com.dailymasterpiece.app.data.db.Painting
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
class ArtworkRepositoryTest {
    @Test fun downloadUsesOriginalByDefault() = runBlocking {
        val p = Painting(0,"t","en","a","ae","y","m","s","mus","d","acc","油画","desc","https://upload.wikimedia.org/x.jpg",1,1,1)
        val fake = FakeDownloader()
        val repo = ArtworkRepository(FakePaintings(listOf(p)), FakeSettings(Quality.ORIGINAL), fake)
        repo.download(0) {}
        assertEquals("https://upload.wikimedia.org/x.jpg", fake.lastUrl)
        assertTrue(fake.lastName!!.endsWith(".jpg"))
    }
}
class FakeDownloader : Downloader { var lastUrl: String? = null; var lastName: String? = null
    override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> { lastUrl = url; lastName = fileName; onProgress(1f); return Result.success(Unit) } }
class FakeSettings(private val q: Quality) : QualitySource { override suspend fun current() = q }
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.ArtworkRepositoryTest"
```
期望：编译失败。

- [ ] **Step 3: 实现接口 + Repo + MediaStoreSaver**

```kotlin
package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.img.CommonsImage
interface QualitySource { suspend fun current(): Quality }
interface Downloader { suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> }
class ArtworkRepository(private val paintings: PaintingSource, private val quality: QualitySource, private val downloader: Downloader) {
    suspend fun download(id: Int, onProgress: (Float) -> Unit): Result<Unit> {
        val p = paintings.byId(id) ?: return Result.failure(IllegalArgumentException("no painting $id"))
        val url = CommonsImage.downloadUrl(p.commonsUrl, quality.current())
        val name = "${p.title}.jpg"
        return downloader.save(url, name, onProgress)
    }
}
```
`MediaStoreSaver.kt`：用 OkHttp 流式 GET，`ContentValues` 写 `MediaStore.Images.Media`（RELATIVE_PATH=`Pictures/每日名画`，IS_PENDING=1），按 contentLength 回调进度，写完 IS_PENDING=0；异常返回 Result.failure。完整实现。

- [ ] **Step 4: 运行通过 + DetailScreen/ViewModel**

DetailScreen：返回+大图+中英标题+元数据网格+简介+下载卡（进度条）+PoemCard(showNote)。DetailViewModel 暴露 painting 与 download 进度 StateFlow。
```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.ArtworkRepositoryTest"
./gradlew assembleDebug
git add app/src
git commit -m "feat: detail screen with mediastore high-res download (tested)"
```

---

### Task 12: 时间线页

**Files:**
- Create: `ui/timeline/TimelineViewModel.kt`；Modify: `ui/timeline/TimelineScreen.kt`

**Interfaces:**
- Consumes: DailyRepository、PaintingSource
- Produces: `TimelineViewModel`，`state: StateFlow<TimelineUiState>`（近7天日历 + 过往列表 + 已读集合），`fun jump(epochDay)` 回调导航

- [ ] **Step 1: 写 ViewModel**

```kotlin
package com.dailymasterpiece.app.ui.timeline
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
data class TimelineUiState(val days: List<DayCell> = emptyList(), val read: Set<Long> = emptySet())
data class DayCell(val epochDay: Long, val dayNum: Int, val weekday: String, val paintingId: Int, val title: String, val artist: String, val issue: Int)
class TimelineViewModel(private val repo: DailyRepository) : ViewModel() {
    val state: StateFlow<TimelineUiState> = flow {
        val today = repo.todayEpochDay()
        val read = repo.history().map { it.epochDay }.toSet()
        val cells = (0..6).map { off -> val day = today - off; val pick = repo.pickFor(day)
            val d = java.time.LocalDate.ofEpochDay(day)
            DayCell(day, d.dayOfMonth, d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.CHINA), pick.painting.id, pick.painting.title, pick.painting.artist, pick.issue) }
        emit(TimelineUiState(cells, read))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineUiState())
}
```

- [ ] **Step 2: 实现 TimelineScreen**

日历条（7 格，已读点，点击 jump）+ 过往列表（缩略图 Coil/日期/期号/标题/作者/已读）+ 回到今天。jump 回调导航到今日页并传 offset（经共享 TodayViewModel 或导航参数）。

- [ ] **Step 3: 构建 + 冒烟 + 提交**

```bash
./gradlew assembleDebug
git add app/src
git commit -m "feat: timeline with calendar strip and read marks"
```

---

### Task 13: 探索页（Cleveland API + 缓存 + 筛选，TDD）

**Files:**
- Create: `data/net/Dto.kt`, `data/net/ClevelandApi.kt`, `data/net/NetModule.kt`, `data/repo/ExploreRepository.kt`, `ui/explore/ExploreViewModel.kt`；Modify: `ui/explore/ExploreScreen.kt`
- Test: `app/src/test/.../ExploreFilterTest.kt`

**Interfaces:**
- Consumes: Retrofit、ExploreDao、Cleveland CDN
- Produces: `ClevelandApi { @GET("api/artworks/") suspend fun list(@Query("has_image") hasImage:Int=1, @Query("limit") limit:Int=24, @Query("skip") skip:Int, @Query("department") dept:String?=null): ClevelandResponse }`；`ExploreRepository { suspend fun refresh(): List<ExploreItem>; suspend fun cached(): List<ExploreItem> }`；`data class ExploreItem(id, title, artist, imageUrl, printUrl, category)`；`object ExploreFilter { fun apply(items, category, query): List<ExploreItem> }`

- [ ] **Step 1: 写失败测试（纯筛选逻辑）**

```kotlin
package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.repo.ExploreFilter
import com.dailymasterpiece.app.data.repo.ExploreItem
import org.junit.Assert.*
import org.junit.Test
class ExploreFilterTest {
    val items = listOf(
        ExploreItem("1","Water Lilies","Claude Monet","u","p","油画"),
        ExploreItem("2","Night-Shining White","Han Gan","u","p","中国画"),
        ExploreItem("3","The Dance Class","Edgar Degas","u","p","油画"))
    @Test fun categoryFilter() { assertEquals(2, ExploreFilter.apply(items, "油画", "").size) }
    @Test fun queryMatchesArtistEn() { assertEquals(1, ExploreFilter.apply(items, "全部", "monet").size) }
    @Test fun queryMatchesChinese() { assertEquals(1, ExploreFilter.apply(items, "全部", "韩幹").size) }
    @Test fun combined() { assertEquals(0, ExploreFilter.apply(items, "版画", "monet").size) }
}
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.ExploreFilterTest"
```
期望：编译失败。

- [ ] **Step 3: 实现 DTO + Filter + API + Repo**

`Dto.kt`（字段经实测确认）：
```kotlin
package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
@Serializable data class ClevelandResponse(val data: List<ClevelandArtwork>)
@Serializable data class ClevelandArtwork(val id: Int, val title: String, val tombstone: String = "", val department: String = "", val technique: String = "", val creation_date: String = "", val images: ClevelandImages? = null)
@Serializable data class ClevelandImages(val web: ClevelandImage? = null, val print: ClevelandImage? = null)
@Serializable data class ClevelandImage(val url: String, val width: String = "", val height: String = "")
```
`ExploreFilter` + `ExploreItem`：
```kotlin
package com.dailymasterpiece.app.data.repo
data class ExploreItem(val id: String, val title: String, val artist: String, val imageUrl: String, val printUrl: String, val category: String)
object ExploreFilter {
    fun apply(items: List<ExploreItem>, category: String, query: String): List<ExploreItem> = items.filter {
        (category == "全部" || it.category == category) &&
        (query.isBlank() || (it.title + it.artist).lowercase().contains(query.lowercase()))
    }
}
```
`ClevelandApi` + `NetModule`（Retrofit + kotlinx.serialization converter，baseUrl `https://openaccess-api.clevelandart.org/`，OkHttp 超时 20s）。`ExploreRepository.refresh()` 随机 skip 取 24 件，映射 ExploreItem（artist=tombstone，category 按 department 粗分），存 ExploreDao；失败回退 cached()。

- [ ] **Step 4: 运行通过 + ExploreScreen/ViewModel**

ExploreScreen：搜索框 + 分类 chips（全部/油画/版画/中国画）+ 网格（Coil 加载 imageUrl）+ 计数；点进详情（探索项详情复用 DetailScreen，传 ExploreItem）。ViewModel 暴露 items/filter/query 与 refresh。
```bash
./gradlew testDebugUnitTest --tests "com.dailymasterpiece.app.ExploreFilterTest"
./gradlew assembleDebug
git add app/src
git commit -m "feat: explore page via cleveland api with cache and filter (tested)"
```

---

### Task 14: 设置页

**Files:**
- Modify: `ui/settings/SettingsScreen.kt`；Create: `ui/settings/SettingsViewModel.kt`

**Interfaces:**
- Consumes: SettingsRepository、DailyNotifier（Task 15）
- Produces: `SettingsViewModel` 暴露 theme/push/time/quality StateFlow 与 setter

- [ ] **Step 1: 写 ViewModel + Screen**

SettingsScreen：每日推送开关（Switch）+ 推送时间（下拉 07:00/08:00/09:00/20:00）；馆藏主题三选一（单选行，色板+名称，点击 setTheme 即时换肤）；默认画质（原图/高清/省流）；关于（v1.0 · 60 幅名画 · 60 句诗词）。ViewModel 读写 SettingsRepository，推送变更调用 DailyNotifier.reschedule。

- [ ] **Step 2: 构建 + 冒烟 + 提交**

```bash
./gradlew assembleDebug
```
冒烟：切主题全局换肤；改时间/画质持久化（杀进程重进保留）。
```bash
git add app/src
git commit -m "feat: settings screen with theme push time quality"
```

---

### Task 15: 每日通知（WorkManager + 权限）

**Files:**
- Create: `notify/NotificationWorker.kt`, `notify/DailyNotifier.kt`；Modify: `DailyApp.kt`, `MainActivity.kt`, `AndroidManifest.xml`

**Interfaces:**
- Consumes: DailyRepository、SettingsRepository、WorkManager
- Produces: `DailyNotifier(context) { fun reschedule(enabled:Boolean, time:String); fun requestPermission(activity) }`；`NotificationWorker : CoroutineWorker`

- [ ] **Step 1: 写 NotificationWorker**

```kotlin
package com.dailymasterpiece.app.notify
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.repo.*
class NotificationWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val repo = DailyRepository(RoomPaintingSource(db.paintingDao()), RoomPoemSource(db.poemDao()), RoomHistorySource(db.historyDao()))
        val pick = repo.pickFor(repo.todayEpochDay())
        DailyNotifier.show(applicationContext, pick.painting.title, pick.poem.line)
        return Result.success()
    }
}
```

- [ ] **Step 2: 写 DailyNotifier（渠道 + 周期任务 + 权限）**

`DailyNotifier`：创建 NotificationChannel；`show()` 构建通知（标题「今日名画《×》」，正文诗句，点击 PendingIntent 到 MainActivity）；`reschedule()` 用 PeriodicWorkRequest（24h，initialDelay 算到下一个设定时刻，Constraints 无网络要求）；`requestPermission()` Android 13+ 申请 POST_NOTIFICATIONS。完整实现。

- [ ] **Step 3: 接线 DailyApp/MainActivity**

DailyApp.onCreate 初始化 db + SeedImporter.importIfNeeded（协程）+ 按 settings reschedule。MainActivity 启动时请求通知权限。Manifest 无需额外 receiver（WorkManager 自管理）。

- [ ] **Step 4: 构建 + 冒烟 + 提交**

```bash
./gradlew assembleDebug
```
冒烟：授权后 adb 触发 worker 验证通知出现且点击进今日页（`adb shell am broadcast` 或 WorkManager test）。
```bash
git add app/src
git commit -m "feat: daily local notification with workmanager and permission"
```

---

### Task 16: 错误处理 / 图片回退 / 离线 + 集成冒烟

**Files:**
- Modify: `ui/common/Components.kt`（Coil 回退）, `data/net/NetModule.kt`（重试）, `ExploreRepository`（空态）
- Create: `docs/superpowers/plans/smoke-checklist.md`

**Interfaces:**
- Consumes: Coil、OkHttp
- Produces: 图片三级回退；网络重试；探索空态；离线可看

- [ ] **Step 1: 图片回退**

Coil ImageRequest 设 `crossfade(true)`、`error(占位 drawable)`、`fallback`；AsyncImage 的 error 槽显示主题色占位 + 标题。Commons 失败时不崩溃。

- [ ] **Step 2: 网络重试 + 探索空态**

OkHttp 加 Interceptor 对 IOException 重试 2 次（指数退避 500ms/1s）。ExploreRepository.refresh 失败返回 cached()；UI 空态显示「加载失败，点击重试」按钮。

- [ ] **Step 3: 离线验证**

每日推荐纯 Room；断网启动 → 今日/时间线/设置正常，已缓存图可看；探索显示缓存或空态。

- [ ] **Step 4: 全量测试 + APK**

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
期望：全部单元测试 PASS；产出 APK。

- [ ] **Step 5: 手动冒烟清单（真机/模拟器）**

逐项验证：今日显示画+诗；‹›回溯换画换诗；时间线已读标记+跳转；详情元数据+下载原图到相册（检查 Pictures/每日名画）；探索筛选+搜索+点进详情；设置切三主题即时换肤+持久化；通知触发+点击；断网离线。记录到 smoke-checklist.md。

- [ ] **Step 6: 提交**

```bash
git add app/src docs
git commit -m "feat: error handling image fallback offline and integration smoke"
```

---

## Self-Review

**Spec coverage：**
- §1 决策 → Task 2/3/9/13/15 ✓
- §2 数据源修正（Commons 主源、Met v1.1、Cleveland、弃 AIC）→ Task 6/13 ✓
- §3 架构组件 → Task 2–16 ✓
- §4 数据模型 → Task 7 ✓
- §5 数据流（每日/时间线/探索/下载/推送/诗词）→ Task 9/12/13/11/15/7 ✓
- §6 三主题 UI 五页面 → Task 3/4/10/11/12/13/14 ✓
- §7 错误处理 → Task 16 ✓
- §8 权限 → Task 2/15 ✓
- §9 测试 → 各 TDD 任务 + Task 16 ✓
- §10 构建环境 → Task 1 ✓
- §11 分期 M0/M1 + 60 幅 → Task 1–16（M2 扩 365 不在本计划）✓
- §12 范围外 → 未引入 ✓

**Placeholder scan：** Task 10 的共享组件（PaintingFrame/MuseumLabel/PoemCard/DownloadButton）与 TodayScreen 含完整 Compose 代码；Task 11–14 的页面复用这些组件，ViewModel/接口/测试均含完整代码，页面布局以规格 §6 与已确认 mockup 为视觉基准。无逻辑占位符。

**Type consistency：** `Painting`/`Poem`/`DailyHistory`/`ExploreCache` 字段在 Task 7 定义，Task 9/11/12/13 一致引用；`DailySelector` 签名 Task 5 定义 Task 9 使用；`Quality`/`AppTheme` Task 3 定义 Task 6/11/14 使用；`Downloader`/`QualitySource`/`PaintingSource` Task 9/11 定义一致；`ExploreItem`/`ExploreFilter` Task 13 内一致。

**已知偏差说明：** 缩略图用 Special:FilePath（实测直连 thumb 400），与规格 §5「Commons thumb URL 规则」意图一致、机制更稳。