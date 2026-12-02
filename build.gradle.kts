plugins {
    // AGP 9 ships built-in Kotlin support: org.jetbrains.kotlin.android is
    // gone, but the compose and serialization compiler plugins still ride on KGP.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}