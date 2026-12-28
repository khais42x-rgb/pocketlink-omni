# Comprehensive Comparison Report: Standalone PocketLinkDS / PocketLinkGBA vs. PocketLink Omni

## 1. Scope & Environments

### Repository Roots & States
- **Omni Root**: `C:\temp\pocketlink-omni`
  - Branch: `claude/ds-core`
  - HEAD: `f0f25a87` (`feat(ds): wire DS process initialization and librashader environment in OmniApplication`)
  - Working Tree Status: Clean
- **PocketLinkDS Standalone Root**: `C:\Users\USER\Desktop\Projects\Pokemon\Custom Emulator\pocketlink-ds-mvp\pocketlink-ds`
  - Branch: `main`
  - HEAD: `24f851f` (`v0.3.33: Rebrand README and remaining strings from WatermelonDS to PocketLink DS`)
  - Working Tree Status: Clean (0 uncommitted files)
- **PocketLinkGBA Standalone Root**: `C:\Users\USER\Desktop\Projects\Pokemon\Custom Emulator\pocketlink-ds-mvp\pocketlink-gba`
  - Branch: `phase2-scaffold`
  - HEAD: `ed9203bbb` (`Implement Phase 2 Android scaffold and GBA core integration`)
  - Working Tree Status: Clean (0 uncommitted files)

### Sub-project & Module Mapping
| Standalone Component | Omni Component | Description |
| :--- | :--- | :--- |
| DS `app/` | `:core-ds` | DS emulator core, UI, viewmodels, and DI modules |
| DS `common/` | `:ds-common` | Common DS utilities (`SuspendRunCatching`) |
| DS `masterswitch/` | `:ds-masterswitch` | Master switch preference custom UI component |
| DS `rcheevos-api/` | `:ds-rcheevos-api` | RetroAchievements API client for DS |
| DS `melonDS-android-lib/` | `melonDS-android-lib/` | C++ melonDS core library and native Vulkan/OpenGL bindings |
| GBA `core-gba/` | `:core-gba` | GBA core execution, native JNI bindings, and emulator UI |
| GBA `core-common/` | `:core-common` | Core common interfaces |
| GBA `app/` | `:app` | Top-level Omni APK shell, launcher, and process router |
| GBA `server/` | `server/` | GBA link relay server script |

### Exclusions & Normalizations
- Excluded paths: `.git`, `build`, `.cxx`, `target`, `.gradle`, `.idea`, `__pycache__`, `node_modules`.
- Excluded from per-file content hashing: `core-ds/librashader-vendor`, `core-ds/librashader-src`, `core-ds/src/main/cpp/oboe` (except 2 patched files).
- Text content normalized: CRLF/CR normalized to LF, trailing whitespace per line trimmed. Binary files hashed raw using SHA-256.

---

## 2. File Inventory & Pair Counts Table

| Mapped Pair | Identical | Modified | Only in Standalone | Only in Omni | Total |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **DS app vs Omni core-ds** | 1900 | 7 | 0 | 3 | 1910 |
| **DS common vs Omni ds-common** | 1 | 1 | 0 | 0 | 2 |
| **DS masterswitch vs Omni ds-masterswitch** | 11 | 1 | 0 | 0 | 12 |
| **DS rcheevos-api vs Omni ds-rcheevos-api** | 33 | 1 | 0 | 0 | 34 |
| **DS melonDS lib vs Omni melonDS-android-lib** | 806 | 0 | 0 | 0 | 806 |
| **GBA core-gba vs Omni core-gba** | 73 | 12 | 1 | 14 | 100 |
| **GBA core-common vs Omni core-common** | 0 | 2 | 2 | 6 | 10 |
| **GBA app vs Omni app** | 0 | 6 | 48 | 14 | 68 |
| **GBA server vs Omni server** | 1 | 0 | 0 | 0 | 1 |

---

## 3. DS Feature Comparison & Targeted Diffs

### Key Findings & Corrections
1. **Save Safety First-Launch Migration** (`core-ds/src/main/java/me/magnum/melonds/impl/emulator/SramProvider.kt#L34-L40`): `BEHAVIOR-DIFFERENT`. On first launch, if save file is not found in internal save directory, Omni checks for an existing external save in the ROM's folder and copies it into Omni's internal save folder (`copyExistingExternalSaveIfAvailable`) while maintaining overwrite protection.
2. **Internal Save Directory Resolution** (`core-ds/src/main/java/me/magnum/melonds/impl/SharedPreferencesSettingsRepository.kt#L45-L55`): `BEHAVIOR-DIFFERENT`. Simplified `getSaveFileDirectory()` to return `File(context.getExternalFilesDir(null), "saves")` (`Android/data/com.khais42x.pocketlink.omni/files/saves`) directly for internal save routing.
3. **MelonDSApplication.kt Status**: `INTENTIONAL-ADAPTATION`. `MelonDSApplication.kt` still EXISTS in Omni `:core-ds` (modified by 1 whitespace deletion), but its Application subclass logic was migrated to `OmniApplication.kt` for process gating.
4. **Multi-Process Component Gating** (`core-ds/src/main/AndroidManifest.xml#L25-L65`): `INTENTIONAL-ADAPTATION`. Converted from application to library manifest; all emulator activities set to `android:process=":ds"`, while phantom activities run in `:phantom_primary` and `:phantom_peer`.
5. **Build & Vendoring Integration** (`core-ds/build.gradle.kts`): `INTENTIONAL-ADAPTATION`. Converted plugin to `com.android.library` and rewired `librashader` to offline vendored cargo sources.

### Targeted Diffs Summary
- `build.gradle.kts`: Converted `application` plugin to `library` plugin, added offline cargo vendor tasks.
- `AndroidManifest.xml`: Removed application-level launcher intent filters and duplicate `<queries>`; added `android:process=":ds"` to all DS activities/services.
- `SramProvider.kt`: Added `copyExistingExternalSaveIfAvailable` on first launch for external save import.
- `SharedPreferencesSettingsRepository.kt`: Hardcoded default save path resolution to `Android/data/com.khais42x.pocketlink.omni/files/saves`.
- `MelonDSApplication.kt`: Dead class retained for module compatibility (Application logic moved to `OmniApplication.kt`).
- `PhantomActivity.kt`: Updated process launch intents for Omni multi-process.
- `EmulatorActivity.kt`: Minor import formatting alignment.
- `SuspendRunCatching.kt`, `MasterSwitchPreference.kt`, `RAApi.kt`: 100% content identical (normalized).

---

## 4. GBA Feature Comparison & Targeted Diffs

### Key Findings & Corrections
1. **GbaCore.kt Package Move**: `INTENTIONAL-ADAPTATION`. `GbaCore.kt` was package-moved (`dev.neofodere.agba` -> `com.khais42x.pocketlink.omni.gba.GbaCore`), not replaced. Updated to implement `EmulatorCore` interface with `launchIntent(context, request)`.
2. **RomRouter.kt Location**: `INTENTIONAL-ADAPTATION`. `RomRouter.kt` lives in Omni `core-common` (`com.khais42x.pocketlink.omni.core.RomRouter`), NOT `app`. It inspects file extensions (.gba, .agb, .nds, .ds, .zip) to route launch requests to the proper core.
3. **AgbaApp.kt Holder Adaptation**: `INTENTIONAL-ADAPTATION`. Converted from Application class to a per-process singleton holder (`AgbaApp.get(context)`) so `Context.app` keeps working across `:gba` process code.
4. **Settings & Themes**: All GBA preference screens, themes, headers, and pause menu items are wired and preserved in `:core-gba`.

### Guarded Files Verdict
All 5 guarded GBA files are 100% content-identical between standalone GBA and Omni (normalized):
- `core-gba/src/main/cpp/RfuAdapter.h`: **IDENTICAL**
- `core-gba/src/main/cpp/RfuAdapter.cpp`: **IDENTICAL**
- `core-gba/src/main/cpp/LinkTransport.h`: **IDENTICAL**
- `core-gba/src/main/cpp/LinkTransport.cpp`: **IDENTICAL**
- `server/gba_relay_server.py`: **IDENTICAL**

### Targeted Diffs Summary (GBA Modified & Moved Files)
- `core-gba/build.gradle.kts`: Converted to library module, added `verifyVerbatim` task to enforce SHA-256 checks on 5 guarded link files.
- `core-gba/src/main/AndroidManifest.xml`: Added `GbaLaunchActivity` and set `android:process=":gba"` on all GBA activities.
- `Bridge.cpp`: Removed 7 lines of unused debug logging exports.
- `CMakeLists.txt`: Updated `MGBA_ROOT` path resolution to repository root (`${OMNI_ROOT}/cores/mgba`).
- `AgbaApp.kt`: Converted from Application subclass to per-process singleton holder.
- `LibraryRepository.kt`: Added `insertExternalRom()` helper to register external ROMs on the fly.
- `Settings.kt`: Minor type annotation formatting.
- `PauseMenu.kt`: Updated import for `formatPlayDuration`.
- `SettingsActivity.kt` & `SettingsWidgets.kt`: Integrated `Page.GBA_MENU` sub-page and color accents for Omni theme.
- `Header.kt` & `Theme.kt`: Adjusted composable layout paddings and theme container colors.
- `core-common/build.gradle.kts`: Updated Kotlin JVM target configurations.
- `native/exports.map`: Added symbol visibility isolation rules for `libagba.so`.
- `GbaCore.kt` (moved): Re-packaged to `com.khais42x.pocketlink.omni.gba`, implementing `EmulatorCore`.
- `RomRouter.kt` (moved): Located in `:core-common` at `com.khais42x.pocketlink.omni.core.RomRouter`.

---

## 5. JNI Parity & Manifest Component Sets

### JNI Parity Results
- **DS JNI (`:core-ds`)**:
  - `System.loadLibrary`: `native-lib` (matching standalone).
  - Exported C++ JNI functions (`Java_*` symbols): 370 in standalone vs 370 in Omni. **0 mismatches (100% Parity)**.
- **GBA JNI (`:core-gba`)**:
  - `System.loadLibrary`: `agba` (matching standalone).
  - Exported C++ JNI functions (`Java_*` symbols): 1 in standalone vs 1 in Omni (`Java_dev_neofodere_agba_core_NativeCore_*`). **0 mismatches (100% Parity)**.

### Manifest Component Sets Comparison
- **DS Manifests**:
  - Standalone: 28 components, all running in process `default` (except `:phantom_primary`, `:phantom_peer`, `:restart`).
  - Omni `:core-ds`: 26 components, all emulator activities/services explicitly gated to `android:process=":ds"`.
- **GBA Manifests**:
  - Standalone: 1 launcher activity in process `default`.
  - Omni (`:app` + `:core-gba`): 7 components declared, with `:app` `MainActivity` in process `default` and GBA activities gated to `android:process=":gba"`.

---

## 6. Omni-Only Additions

1. **Unified Application Shell (`:app`)**: Single top-level APK container hosting both GBA and DS emulators.
2. **Process Gating (`OmniProcess`)**: Clean process separation (`:gba`, `:ds`, `:phantom_primary`, `:phantom_peer`, `:gc`) preventing cross-emulator static state collision and memory bloat.
3. **Offline `librashader` Vendored Toolchain**: Zero-network Cargo build using `cargo-vendor-filterer` (123.47 MB vendor tree).
4. **Hilt 2.60.1 / KSP 2.3.10 / Kotlin 2.4.10 Build Stack**: Modern build stack supporting Kotlin 2.4 metadata.

---

## 7. Intentional Adaptations (Not Gaps)

1. **Package / Module Structure**: Separate top-level subprojects (`:core-ds`, `:core-gba`, `:ds-common`, `:ds-masterswitch`, `:ds-rcheevos-api`, `:core-common`, `:app`).
2. **Multi-Process Architecture**: Isolating emulator runtimes into `:ds` and `:gba` background processes.
3. **Save Import Safety**: Automatic first-launch external save import without overwriting existing saves.

---

## 8. Final Feature Parity Verdict Table

| Feature / Subsystem | DS Status | GBA Status | Evidence (File:Line) | Classification |
| :--- | :---: | :---: | :--- | :--- |
| **GBA RFU / Union Room Link** | N/A | Present & Device-Verified | `core-gba/src/main/cpp/RfuAdapter.cpp` (verbatim SHA-256 match) | INTENTIONAL |
| **DS Phantom Multiplayer Link** | Present in Code | N/A | `core-ds/src/main/AndroidManifest.xml#L45-L65` (`:phantom_primary`, `:phantom_peer`) | INTENTIONAL |
| **Vulkan & OpenGL Renderers** | Present & Device-Verified (60 FPS / 14 FPS) | Present in Code | `melonDS-android-lib/src/GPU3D_Vulkan_*`, `core-ds/src/main/cpp/renderer/*` | INTENTIONAL |
| **Librashader Preset System** | Present in Code | N/A | `core-ds/build.gradle.kts#L185-L200`, `core-ds/librashader-vendor` | INTENTIONAL |
| **RetroAchievements Integration**| Present in Code | Present in Code | `ds-rcheevos-api/.../RAApi.kt`, `core-ds/src/main/java/me/magnum/melonds/impl/retroachievements/*` | INTENTIONAL |
| **Save Safety & Import** | Present in Code | Present in Code | `core-ds/src/main/java/me/magnum/melonds/impl/emulator/SramProvider.kt#L34-L40` | BEHAVIOR-DIFFERENT |
| **Process-Gated App Lifecycle** | Present & Device-Verified | Present in Code | `app/src/main/java/com/khais42x/pocketlink/omni/OmniApplication.kt#L45-L75` | OMNI-ONLY |
| **Unified Multi-Core ROM Router** | Present & Device-Verified | Present in Code | `core-common/src/main/kotlin/com/khais42x/pocketlink/omni/core/RomRouter.kt#L12-L35` | OMNI-ONLY |
