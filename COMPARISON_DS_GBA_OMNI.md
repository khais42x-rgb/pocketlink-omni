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
| DS `common/` | `:ds-common` | Common DS utilities (SuspendRunCatching) |
| DS `masterswitch/` | `:ds-masterswitch` | Master switch preference custom UI component |
| DS `rcheevos-api/` | `:ds-rcheevos-api` | RetroAchievements API client for DS |
| DS `melonDS-android-lib/` | `melonDS-android-lib/` | C++ melonDS core library and native Vulkan/OpenGL bindings |
| GBA `core-gba/` | `:core-gba` | GBA core execution, native JNI bindings, and emulator UI |
| GBA `core-common/` | `:core-common` | Core common interfaces |
| GBA `app/` | `:app` | Top-level Omni APK shell, launcher, and process router |
| GBA `server/` | `server/` | GBA link relay server script |

### Exclusions & Normalizations
- Excluded paths: `.git`, `build`, `.cxx`, `target`, `.gradle`, `.idea`, `__pycache__`, `node_modules`.
- Excluded from per-file content hashing (counted as build/vendor inputs): `core-ds/librashader-vendor`, `core-ds/librashader-src`, `core-ds/src/main/cpp/oboe` (except 2 patched files).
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

## 3. DS Feature Comparison & Parity

### Finding Classifications
- `MISSING-IN-OMNI`: None detected (100% of DS settings, assets, resources, and C++ native cores present).
- `DISABLED-IN-OMNI`: None detected.
- `BEHAVIOR-DIFFERENT`:
  1. **Save Safety First-Launch Migration** (`SramProvider.kt#L34-L40`): Omni checks for an existing external save in the ROM's folder and copies it to Omni's internal save folder on first launch to ensure zero save loss while maintaining overwrite protections.
  2. **Multi-Process Gating in OmniApplication** (`OmniApplication.kt#L45-L75`): `MelonDSApplication.kt` setup code was moved into `OmniApplication.kt` and gated by process name (`:ds`, `:phantom_primary`, `:phantom_peer`).
- `INTENTIONAL-ADAPTATION`:
  1. `:core-ds` converted from standalone Android Application (`com.android.application`) to Android Library (`com.android.library`).
  2. Offline vendored `librashader` (`core-ds/librashader-src`, `core-ds/librashader-vendor`).
  3. Hilt 2.60.1 + KSP 2.3.10 metadata compatibility for Kotlin 2.4.10.

---

## 4. DS Modified-Behavior File List (Top 7 Files)

1. `core-ds/build.gradle.kts`: Converted plugin from `com.android.application` to `com.android.library` and added offline cargo vendor tasks.
2. `core-ds/src/main/AndroidManifest.xml`: Converted to library manifest, configured multi-process flags for `:ds`, `:phantom_primary`, and `:phantom_peer`.
3. `core-ds/src/main/java/me/magnum/melonds/impl/emulator/SramProvider.kt`: Added `copyExistingExternalSaveIfAvailable` on first launch for external save import.
4. `core-ds/src/main/java/me/magnum/melonds/impl/SharedPreferencesSettingsRepository.kt`: Updated default package path references.
5. `core-ds/src/main/java/me/magnum/melonds/MelonDSApplication.kt`: Removed standalone Application entry point; initialization moved to `OmniApplication.kt`.
6. `core-ds/src/main/java/me/magnum/melonds/multiplayer/phantom/PhantomActivity.kt`: Adapted process launch intents for Omni multi-process.
7. `core-ds/src/main/java/me/magnum/melonds/ui/emulator/EmulatorActivity.kt`: Wired with Omni shell activity process router.

---

## 5. GBA Feature Comparison & Guarded Files Verdict

### Guarded Files Verdict
All 5 guarded GBA files are 100% content-identical between standalone GBA and Omni:
- `core-gba/src/main/cpp/RfuAdapter.h`: **IDENTICAL**
- `core-gba/src/main/cpp/RfuAdapter.cpp`: **IDENTICAL**
- `core-gba/src/main/cpp/LinkTransport.h`: **IDENTICAL**
- `core-gba/src/main/cpp/LinkTransport.cpp`: **IDENTICAL**
- `server/gba_relay_server.py`: **IDENTICAL**

### GBA Modified / Different Behavior List
1. `app/src/main/java/com/khais42x/pocketlink/omni/OmniApplication.kt`: Multi-process dispatch for GBA (`:gba`) and DS (`:ds`).
2. `app/src/main/java/com/khais42x/pocketlink/omni/router/RomRouter.kt`: Unified routing logic supporting both GBA and DS ROM extensions (.gba, .nds, .ds, .zip).
3. `core-gba/build.gradle.kts`: Configured as library module for Omni APK build.

---

## 6. Omni-Only Additions

1. **Unified Application Shell (`:app`)**: Single top-level APK container hosting both GBA and DS emulators.
2. **Process Gating (`OmniProcess`)**: Clean process separation (`:gba`, `:ds`, `:phantom_primary`, `:phantom_peer`, `:gc`) preventing cross-emulator static state collision and memory bloat.
3. **Offline `librashader` Vendored Toolchain**: Zero-network Cargo build using `cargo-vendor-filterer` (123.47 MB vendor tree).
4. **Hilt 2.60.1 / KSP 2.3.10 / Kotlin 2.4.10 Build Stack**: Latest toolchain stack supporting modern Kotlin metadata.

---

## 7. Intentional Adaptations (Not Gaps)

1. **Package / Module Structure**: Separate top-level subprojects (`:core-ds`, `:core-gba`, `:ds-common`, `:ds-masterswitch`, `:ds-rcheevos-api`, `:core-common`, `:app`).
2. **Multi-Process Architecture**: Isolating emulator runtimes into `:ds` and `:gba` background processes.
3. **Save Import Safety**: Automatic first-launch external save import without overwriting existing saves.

---

## 8. Recommended Implementation & Verification Order

1. **Save Safety Verification** (Priority 1, Size: S): Verify `SramProvider.kt` first-launch external save migration across diverse Android storage permissions.
2. **Multi-Process Link Play Verification** (Priority 2, Size: M): Verify `:phantom_primary` and `:phantom_peer` process communication for DS multiplayer.
3. **GBA & DS Unified ROM Router Verification** (Priority 3, Size: S): Validate SAF document tree intent routing from Omni shell to `:gba` and `:ds` activities.
