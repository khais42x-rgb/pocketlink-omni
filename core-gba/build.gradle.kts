import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}

android {
    // Kept as aGBA's namespace so R, BuildConfig and the JNI class
    // dev.neofodere.agba.core.NativeCore keep their original names.
    namespace = "dev.neofodere.agba"
    compileSdk = libs.versions.compileSdk.get().toInt()
    val approvedNdk = libs.versions.ndk.get()
    val fallbackNdk = "28.0.13004108"
    val sdkPath = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: "C:/Users/USER/AppData/Local/Android/Sdk"
    ndkVersion = if (file("$sdkPath/ndk/$approvedNdk").exists()) approvedNdk else fallbackNdk

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
        ndk {
            abiFilters += "arm64-v8a"
        }
        // aGBA's Settings screen shows these; library BuildConfig has no version fields of its own.
        buildConfigField("String", "VERSION_NAME", "\"${libs.versions.versionName.get()}\"")
        buildConfigField("int", "VERSION_CODE", "1")
        resValue("string", "build_number", "0")
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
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

    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlin.coroutines)
}

// ---------------------------------------------------------------------------
// verifyVerbatim: the working GBA RFU / Union Room link code must stay
// byte-identical to pocketlink-gba-claudes-version @ 827ea81.
// The list of files and hashes is core-gba/verbatim.sha256 (sha256sum format,
// paths relative to the repository root). Runs before every build.
// ---------------------------------------------------------------------------
val verbatimManifest = layout.projectDirectory.file("verbatim.sha256").asFile
val repositoryRoot = rootProject.layout.projectDirectory.asFile

val verifyVerbatim by tasks.registering {
    group = "verification"
    description = "Fails the build if a verbatim-guarded GBA link file has changed."
    inputs.file(verbatimManifest)
    val guardedFiles = verbatimManifest.readLines()
        .map(String::trim)
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line -> line.split(Regex("\\s+"), limit = 2) }
        .map { (hash, path) -> hash.lowercase() to repositoryRoot.resolve(path.removePrefix("*")) }
    inputs.files(guardedFiles.map { it.second })
    doLast {
        val problems = guardedFiles.mapNotNull { (expected, file) ->
            when {
                !file.isFile -> "missing: ${file.relativeTo(repositoryRoot)}"
                else -> {
                    val actual = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                        .joinToString("") { "%02x".format(it) }
                    if (actual == expected) null
                    else "changed: ${file.relativeTo(repositoryRoot)} (expected $expected, found $actual)"
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Verbatim GBA link files do not match core-gba/verbatim.sha256:\n  " +
                    problems.joinToString("\n  ") +
                    "\nThese files must stay identical to pocketlink-gba-claudes-version@827ea81.",
            )
        }
        logger.lifecycle("verifyVerbatim: ${guardedFiles.size} guarded files match.")
    }
}

tasks.named("preBuild") {
    dependsOn(verifyVerbatim)
}
