import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

/** What Meta/Android/build-engine.sh packages, for each ABI that it was run for. */
val engineDirectory = rootProject.layout.projectDirectory.dir("engine")
val engineAbis = listOf("arm64-v8a", "x86_64").filter { engineDirectory.dir(it).asFile.isDirectory }

/** A setting of the build machine, which the release workflow gives. */
fun environment(name: String): String? = providers.environmentVariable(name).orNull?.takeIf(String::isNotEmpty)

android {
    namespace = "io.github.joynix28.browser"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.joynix28.browser"
        minSdk = 31
        targetSdk = 37
        versionCode = environment("ANDROID_VERSION_CODE")?.toInt() ?: 1
        versionName = environment("ANDROID_VERSION_NAME") ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    splits {
        abi {
            // An APK for each ABI, which is half as large, and one for all of them.
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("release") {
            // NB: The test key is public, so it only shows that an update comes from the same sources as the browser that
            //     is installed. Documentation/Android/Releasing.md describes how to sign with a key of your own.
            val keystore = environment("ANDROID_KEYSTORE_FILE")
            storeFile = if (keystore != null) file(keystore) else rootProject.file("signing/test.keystore")
            storePassword = environment("ANDROID_KEYSTORE_PASSWORD") ?: "android"
            keyAlias = environment("ANDROID_KEY_ALIAS") ?: "test"
            keyPassword = environment("ANDROID_KEY_PASSWORD") ?: "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs["release"]
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs["release"]
        }
    }

    sourceSets["main"].apply {
        engineAbis.forEach { abi -> jniLibs.directories.add(engineDirectory.dir("$abi/jniLibs").asFile.path) }
        // The resources of the engine are the same for every ABI.
        engineAbis.firstOrNull()?.let { abi -> assets.directories.add(engineDirectory.dir("$abi/assets").asFile.path) }
    }

    packaging {
        // The processes of the engine are programs, which the system can only start from files of their own.
        jniLibs.useLegacyPackaging = true
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = true
        textReport = true
        // The versions of the libraries are updated on purpose, and not because a build found newer ones.
        disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.maxHeapSize = "2g"
            test.systemProperty("robolectric.graphicsMode", "NATIVE")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
        optIn.addAll(
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.compose.ui.test.manifest)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
}
