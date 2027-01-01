plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

buildscript {
    dependencies {
        // The Android plugin brings a Kotlin of its own, which is older than the one that the plugins above are for.
        classpath(libs.kotlin.gradle.plugin)
    }
}
