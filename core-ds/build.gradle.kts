import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

data class LibrashaderAbiTarget(
    val abi: String,
    val rustTarget: String,
    val ndkLibTriple: String,
    val clangPrefix: String,
)

android {
    namespace = "me.magnum.melonds"
    compileSdk = libs.versions.compileSdk.get().toInt()
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        manifestPlaceholders["appName"] = "PocketLink DS"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "VERSION_NAME", "\"1.0.0-omni\"")
        buildConfigField("int", "VERSION_CODE", "1")
        ndk {
            abiFilters += "arm64-v8a"
        }
        resValue("bool", "adrenotools_enabled", "false")
        externalNativeBuild {
            cmake {
                cppFlags("-std=c++17 -Wno-write-strings")
                arguments("-DMELONDS_ENABLE_ADRENOTOOLS=0")
            }
        }
        vectorDrawables.useSupportLibrary = true
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
        compose = true
        resValues = true
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            externalNativeBuild {
                cmake {
                    arguments("-DMELONDS_ANDROID_DEBUG_BUILD=0", "-DMELONDS_ENABLE_ADRENOTOOLS=0")
                }
            }
        }
        getByName("debug") {
            externalNativeBuild {
                cmake {
                    arguments("-DMELONDS_ANDROID_DEBUG_BUILD=1", "-DMELONDS_ENABLE_ADRENOTOOLS=0")
                }
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("CMakeLists.txt")
            version = libs.versions.cmake.get()
        }
    }

    sourceSets {
        getByName("androidTest").assets.directories += "$projectDir/schemas"
        getByName("main") {
            kotlin.srcDirs("src/gitHub/java", "src/gitHubProd/java")
            jniLibs.directories += "$buildDir/generated/librashader/jniLibs"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}



val vulkanShaderSources = listOf(
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_InterpSpansShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_BinCombinedShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_CalculateWorkOffsetsShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_SortWorkShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterBaseShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterCompatShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_DepthBlendShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_FinalPassShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_CaptureLineExportShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterShader.vert"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterShader.frag"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsNoColorShader.frag"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsClearShader.frag"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsFinalShader.vert"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsEdgeShader.frag"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsEdgeFogShader.frag"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsFogShader.frag"),
    project.file("src/main/cpp/renderer/VulkanFaithfulShader.comp"),
    project.file("src/main/cpp/renderer/VulkanFaithfulObjScanlineShader.comp"),
    project.file("src/main/cpp/renderer/VulkanRenderer3dNativeProjectionShader.comp"),
    project.file("src/main/cpp/renderer/VulkanSurfacePresenter.vert"),
    project.file("src/main/cpp/renderer/VulkanSurfacePresenter.frag"),
)

val vulkanShaderHeaders = listOf(
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_InterpSpansShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_BinCombinedShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_CalculateWorkOffsetsShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_SortWorkShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterBaseShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_TriRasterCompatShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_DepthBlendShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_FinalPassShader.comp"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_CaptureLineExportShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterShaderVertexData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterDirectShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateToonShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulatePlainShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateOpaqueAlphaToonShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateOpaqueAlphaPlainShaderFragmentData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsNoColorShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsClearShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsFinalShaderVertexData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsEdgeShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsEdgeFogShaderData.h"),
    rootProject.file("melonDS-android-lib/src/GPU3D_Vulkan_GraphicsFogShaderData.h"),
    project.file("src/main/cpp/renderer/VulkanFaithfulShaderData.h"),
    project.file("src/main/cpp/renderer/VulkanFaithfulObjScanlineShaderData.h"),
    project.file("src/main/cpp/renderer/VulkanRenderer3dNativeProjectionShaderData.h"),
    project.file("src/main/cpp/renderer/VulkanSurfacePresenterVertexShaderData.h"),
    project.file("src/main/cpp/renderer/VulkanSurfacePresenterFragmentShaderData.h"),
)

val regenerateVulkanSpirv by tasks.registering(Exec::class) {
    group = "build"
    description = "Regenerates embedded Vulkan SPIR-V headers from Vulkan GLSL sources."
    onlyIf { !System.getProperty("os.name").lowercase().contains("windows") }
    executable = "bash"
    args(rootProject.file("scripts/regenerate_vulkan_spirv.sh").absolutePath)
    workingDir = rootProject.projectDir

    inputs.file(rootProject.file("scripts/regenerate_vulkan_spirv.sh"))
    inputs.files(vulkanShaderSources)
    outputs.files(vulkanShaderHeaders)
}

val checkVulkanSpirv by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks whether embedded Vulkan SPIR-V headers are synchronized with GLSL sources."
    onlyIf { !System.getProperty("os.name").lowercase().contains("windows") }
    executable = "bash"
    args(rootProject.file("scripts/regenerate_vulkan_spirv.sh").absolutePath, "--check")
    workingDir = rootProject.projectDir

    inputs.file(rootProject.file("scripts/regenerate_vulkan_spirv.sh"))
    inputs.files(vulkanShaderSources)
    outputs.upToDateWhen { false }
}

val librashaderRepoUrl = "https://github.com/SnowflakePowered/librashader.git"
val librashaderPinnedRevision = "76462c030b75c4f2d56e5386c3d4d7d1128318b8"
val librashaderCargoFeatures = "runtime-opengl,runtime-vulkan,stable"
val librashaderPatchDir = layout.projectDirectory.dir("librashader-patches")
val librashaderSourceDir = layout.buildDirectory.dir("librashader/src")
val librashaderOutputDir = layout.buildDirectory.dir("generated/librashader")
val librashaderSourceRevisionFile = librashaderSourceDir.map { it.file(".melonds-librashader-revision") }
val librashaderRevisionFile = librashaderOutputDir.map { it.file("REVISION") }
val librashaderAbiTargets = listOf(
    LibrashaderAbiTarget(
        abi = "arm64-v8a",
        rustTarget = "aarch64-linux-android",
        ndkLibTriple = "aarch64-linux-android",
        clangPrefix = "aarch64-linux-android",
    ),
)

fun librashaderToolSearchDirs(): List<File> {
    val pathDirs = System.getenv("PATH")
        ?.split(File.pathSeparator)
        ?.filter(String::isNotBlank)
        ?.map(::File)
        ?: emptyList()
    val homeDir = System.getProperty("user.home")?.takeIf(String::isNotBlank)?.let(::File)
    val fallbackDirs = listOfNotNull(
        homeDir?.resolve(".cargo/bin"),
        file("/opt/homebrew/bin"),
        file("/usr/local/bin"),
        file("/usr/bin"),
        file("/bin"),
    )
    return (pathDirs + fallbackDirs).distinctBy { it.absolutePath }
}

fun augmentedLibrashaderPath(): String {
    return librashaderToolSearchDirs().joinToString(File.pathSeparator) { it.absolutePath }
}

fun resolveBuildTool(tool: String): String {
    val envOverride = System.getenv(tool.uppercase())
        ?.takeIf(String::isNotBlank)
        ?.let(::File)
    if (envOverride != null) {
        check(envOverride.isFile && envOverride.canExecute()) {
            "${tool.uppercase()} points to a non-executable file: ${envOverride.absolutePath}"
        }
        return envOverride.absolutePath
    }

    val toolCandidates = if (System.getProperty("os.name").lowercase().contains("windows")) {
        listOf("$tool.exe", "$tool.cmd", "$tool.bat", tool)
    } else {
        listOf(tool)
    }
    val executable = librashaderToolSearchDirs()
        .flatMap { dir -> toolCandidates.map { dir.resolve(it) } }
        .firstOrNull { it.isFile && it.canExecute() }

    check(executable != null) {
        "${tool} is required to build librashader for Android."
    }
    return executable.absolutePath
}

fun runBuildCommand(command: List<String>, workingDir: File? = null) {
    val processBuilder = ProcessBuilder(command)
        .redirectErrorStream(true)
        .inheritIO()
    processBuilder.environment()["PATH"] = augmentedLibrashaderPath()
    if (workingDir != null) {
        processBuilder.directory(workingDir)
    }

    val exitCode = processBuilder.start().waitFor()
    check(exitCode == 0) { "Command failed with exit code ${exitCode}: ${command.joinToString(" ")}" }
}

fun resolveAndroidNdkHome(): File {
    val explicitNdkHome = listOf("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT")
        .mapNotNull { System.getenv(it)?.takeIf(String::isNotBlank) }
        .firstOrNull()
    if (explicitNdkHome != null) {
        val ndkHome = file(explicitNdkHome)
        check(ndkHome.isDirectory) { "Android NDK not found at ${ndkHome.absolutePath}" }
        return ndkHome
    }

    val androidHome = System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
    if (!androidHome.isNullOrBlank()) {
        val ndkHome = file(androidHome).resolve("ndk")
            .listFiles()
            ?.filter(File::isDirectory)
            ?.sortedBy(File::getName)
            ?.lastOrNull()
        if (ndkHome != null) {
            return ndkHome
        }
    }

    error("Android NDK not found.")
}

fun androidNdkHostTag(): String {
    val osName = System.getProperty("os.name").lowercase()
    return when {
        osName.contains("linux") -> "linux-x86_64"
        osName.contains("mac") -> "darwin-x86_64"
        osName.contains("windows") -> "windows-x86_64"
        else -> error("Unsupported Android NDK host OS: ${System.getProperty("os.name")}")
    }
}

val isWindowsHost = System.getProperty("os.name").lowercase().contains("windows")

fun rustTargetEnvKey(rustTarget: String): String {
    return rustTarget.uppercase().replace("-", "_")
}

val prepareLibrashaderSource by tasks.registering {
    group = "build"
    description = "Checks out the pinned librashader source revision."

    inputs.property("librashaderRepoUrl", librashaderRepoUrl)
    inputs.property("librashaderPinnedRevision", librashaderPinnedRevision)
    inputs.dir(librashaderPatchDir)
    outputs.file(librashaderSourceRevisionFile)

    doLast {
        val git = resolveBuildTool("git")
        resolveBuildTool("cargo")
        resolveBuildTool("rustup")

        val sourceDir = librashaderSourceDir.get().asFile
        if (!sourceDir.resolve(".git").isDirectory) {
            if (sourceDir.exists()) {
                sourceDir.deleteRecursively()
            }
            runBuildCommand(listOf(git, "clone", librashaderRepoUrl, sourceDir.absolutePath))
        }

        runBuildCommand(listOf(git, "-C", sourceDir.absolutePath, "fetch", "--depth=1", "origin", librashaderPinnedRevision))
        runBuildCommand(listOf(git, "-C", sourceDir.absolutePath, "checkout", "--force", "--detach", librashaderPinnedRevision))

        val patches = librashaderPatchDir.asFile
            .listFiles { file -> file.isFile && file.name.endsWith(".patch") }
            ?.sortedBy { it.name }
            .orEmpty()
        patches.forEach { patch ->
            logger.lifecycle("Applying librashader patch ${patch.name}")
            runBuildCommand(listOf(git, "-C", sourceDir.absolutePath, "apply", patch.absolutePath))
        }

        librashaderSourceRevisionFile.get().asFile.writeText("${librashaderPinnedRevision}\n")
    }
}

val copyLibrashaderHeaders by tasks.registering(Copy::class) {
    group = "build"
    description = "Copies generated librashader C API headers."
    dependsOn(prepareLibrashaderSource)

    from(librashaderSourceDir.map { it.file("include/librashader.h") })
    from(librashaderSourceDir.map { it.file("include/librashader_ld.h") })
    into(librashaderOutputDir.map { it.dir("include") })
}

val writeLibrashaderRevision by tasks.registering {
    group = "build"
    description = "Writes the pinned librashader revision used by the Android build."

    inputs.property("librashaderPinnedRevision", librashaderPinnedRevision)
    outputs.file(librashaderRevisionFile)

    doLast {
        librashaderRevisionFile.get().asFile.writeText("${librashaderPinnedRevision}\n")
    }
}

val copyLibrashaderAbiArtifacts = librashaderAbiTargets.map { abiTarget ->
    val capitalizedAbi = abiTarget.abi
        .split('-', '_')
        .joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
    val installRustTarget = tasks.register<Exec>("installLibrashader${capitalizedAbi}RustTarget") {
        group = "build"
        description = "Installs Rust target ${abiTarget.rustTarget} for librashader."
        dependsOn(prepareLibrashaderSource)

        commandLine(resolveBuildTool("rustup"), "target", "add", abiTarget.rustTarget)
        environment("PATH", augmentedLibrashaderPath())
    }
    val compileLibrashader = tasks.register<Exec>("compileLibrashader${capitalizedAbi}") {
        group = "build"
        description = "Compiles librashader for ${abiTarget.abi}."
        dependsOn(prepareLibrashaderSource, installRustTarget)

        val hostTag = androidNdkHostTag()
        val targetEnvKey = rustTargetEnvKey(abiTarget.rustTarget)
        val ndkHome = resolveAndroidNdkHome()
        val toolchain = ndkHome.resolve("toolchains/llvm/prebuilt/${hostTag}/bin")
        val clangSuffix = if (isWindowsHost) ".cmd" else ""
        val exeSuffix = if (isWindowsHost) ".exe" else ""
        val minSdk = libs.versions.minSdk.get().toInt()
        val clang = toolchain.resolve("${abiTarget.clangPrefix}${minSdk}-clang${clangSuffix}")
        val clangCpp = toolchain.resolve("${abiTarget.clangPrefix}${minSdk}-clang++${clangSuffix}")
        val llvmAr = toolchain.resolve("llvm-ar${exeSuffix}")

        inputs.property("librashaderPinnedRevision", librashaderPinnedRevision)
        inputs.property("librashaderCargoFeatures", librashaderCargoFeatures)
        inputs.dir(librashaderPatchDir)
        outputs.file(librashaderSourceDir.map {
            it.file("target/${abiTarget.rustTarget}/optimized/liblibrashader_capi.so")
        })

        workingDir = librashaderSourceDir.get().asFile
        commandLine(
            resolveBuildTool("cargo"),
            "+stable",
            "build",
            "--package",
            "librashader-capi",
            "--profile",
            "optimized",
            "--target",
            abiTarget.rustTarget,
            "--no-default-features",
            "--features",
            librashaderCargoFeatures,
        )
        environment("CC_${abiTarget.rustTarget.replace("-", "_")}", clang.absolutePath)
        environment("CXX_${abiTarget.rustTarget.replace("-", "_")}", clangCpp.absolutePath)
        environment("AR_${abiTarget.rustTarget.replace("-", "_")}", llvmAr.absolutePath)
        environment("CARGO_TARGET_${targetEnvKey}_LINKER", clang.absolutePath)
        environment("CARGO_TARGET_${targetEnvKey}_RUSTFLAGS", "-C link-arg=-Wl,-soname,liblibrashader.so")
        environment("PATH", augmentedLibrashaderPath())

        doFirst {
            check(toolchain.isDirectory) { "Android NDK LLVM toolchain not found at ${toolchain.absolutePath}" }
            check(clang.isFile) { "Android NDK clang not found at ${clang.absolutePath}" }
            check(clangCpp.isFile) { "Android NDK clang++ not found at ${clangCpp.absolutePath}" }
            check(llvmAr.isFile) { "Android NDK llvm-ar not found at ${llvmAr.absolutePath}" }
        }
    }

    tasks.register<Copy>("copyLibrashader${capitalizedAbi}Artifacts") {
        group = "build"
        description = "Copies librashader artifacts for ${abiTarget.abi}."
        dependsOn(compileLibrashader)

        val hostTag = androidNdkHostTag()
        val ndkHome = resolveAndroidNdkHome()

        from(librashaderSourceDir.map {
            it.file("target/${abiTarget.rustTarget}/optimized/liblibrashader_capi.so")
        }) {
            rename { "liblibrashader.so" }
        }
        from(
            ndkHome.resolve(
                "toolchains/llvm/prebuilt/${hostTag}/sysroot/usr/lib/${abiTarget.ndkLibTriple}/libc++_shared.so",
            ),
        )
        into(librashaderOutputDir.map { it.dir("jniLibs/${abiTarget.abi}") })
    }
}

val buildLibrashaderAndroid by tasks.registering {
    group = "build"
    description = "Builds the pinned librashader Vulkan C API for Android ABIs."
    dependsOn(copyLibrashaderHeaders)
    dependsOn(writeLibrashaderRevision)
    dependsOn(copyLibrashaderAbiArtifacts)

    inputs.property("librashaderPinnedRevision", librashaderPinnedRevision)
    outputs.dir(layout.buildDirectory.dir("generated/librashader"))
}

tasks.named("preBuild").configure {
    dependsOn(regenerateVulkanSpirv)
    dependsOn(buildLibrashaderAndroid)
}

tasks.matching {
    it.name.startsWith("configureCMake") || it.name.startsWith("externalNativeBuild")
}.configureEach {
    dependsOn(buildLibrashaderAndroid)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    implementation(project(":ds-masterswitch"))
    implementation(project(":ds-rcheevos-api"))
    implementation(project(":ds-common"))
    implementation(project(":core-common"))

    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.room)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.rxjava)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.startup)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.window)
    implementation(libs.androidx.work)
    implementation(libs.android.material)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.adaptive)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.navigation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)

    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil)
    implementation(libs.gson)
    implementation(libs.hilt)
    implementation(libs.kotlin.parcelize.runtime)
    implementation(libs.kotlin.serialization)
    implementation(libs.kotlin.serialization.protobuf)
    implementation(libs.androidx.security.crypto)
    implementation(libs.kotlinx.coroutines.rx)
    implementation(libs.picasso)
    implementation(libs.markwon)
    implementation(libs.markwon.imagepicasso)
    implementation(libs.markwon.linkify)
    implementation(libs.commons.compress)
    implementation(libs.xz)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx)

    constraints {
        ksp(libs.kotlin.metadata.jvm)
    }
    ksp(libs.hilt.compiler)
    ksp(libs.hilt.compiler.android)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
