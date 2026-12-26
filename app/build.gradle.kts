import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.khais42x.pocketlink.omni"
    compileSdk = libs.versions.compileSdk.get().toInt()
    // Same NDK as the cores, so packaging and symbol stripping use one toolchain.
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "com.khais42x.pocketlink.omni"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0-phase2"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // No release keystore in the repository. Local release builds are
            // debug-signed for testing only and must not be distributed.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        // Needed by Dolphin's Kotlin code in Phase 4; harmless before then.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core-gba"))

    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlin.coroutines)
    implementation(libs.commons.compress)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlin.coroutines)

    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
