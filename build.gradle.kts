plugins {
    // AGP 9 ships built-in Kotlin support: org.jetbrains.kotlin.android is
    // gone, but the compose and serialization compiler plugins still ride on KGP.
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.14" apply false
}