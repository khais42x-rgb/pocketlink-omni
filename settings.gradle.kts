pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PocketLinkOmni"

// Shell and shared contract
include(":app")
include(":core-common")

// Emulator cores. Each core is an isolated Android library with its own
// native library, its own JNI package and its own Android process.
include(":core-gba")
// Phase 3: include(":core-ds", ":ds-common", ":ds-masterswitch", ":ds-rcheevos-api")
// Phase 4: include(":core-gc")
