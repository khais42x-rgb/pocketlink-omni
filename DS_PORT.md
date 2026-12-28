# PocketLink DS Port to Omni (`:core-ds`)

## Progress Overview
- [x] Branch setup: `claude/ds-core` created from `claude/phase3-combine` (2e0a5af).
- [x] Initial file copies: `:core-ds`, `:ds-common`, `:ds-masterswitch`, `:ds-rcheevos-api`, `melonDS-android-lib`, `scripts`.
- [x] Gradle build configuration & dependencies setup.
- [x] Process architecture & `OmniApplication` DS initialization (`:ds`, `:phantom_primary`, `:phantom_peer`).
- [x] Save safety implementation & path redirection.
- [x] ROM launch wiring from Omni shell to DS core (`DsCore` registered via ServiceLoader).
- [x] Unit tests for path & save safety rules (`SaveSafetyTest`).
- [ ] Verification & ADB deployment.

## How a ROM Tapped in Omni Reaches DS Emulator
1. User taps a `.nds` or `.ndz` game in Omni's library screen (`LibraryScreen.kt`).
2. `MainActivity.kt` calls `RomRouter.coreFor(extension)` which routes `.nds`/`.ndz` to `CoreId.DS`.
3. `CoreRegistry.find(CoreId.DS)` finds `DsCore` (registered in `:core-ds` via ServiceLoader).
4. `DsCore.launchIntent(context, launchRequest)` constructs an `Intent` targeting `me.magnum.melonds.ui.emulator.EmulatorActivity` with Intent data set to `launchRequest.rom`.
5. `EmulatorActivity` (running in process `:ds`) starts up, resolves `LaunchArgs.fromIntent(intent)`, and passes the ROM Uri to `AndroidEmulatorManager.loadRom(...)`.
6. `AndroidEmulatorManager` calls `SramProvider.getSramForRom(rom)`.
7. `SramProvider` checks for an existing internal save in `context.getExternalFilesDir(null)/saves/`. If missing, it copies any existing `.sav`/`.srm` file from the ROM's parent folder into the internal save directory without modifying or deleting the original.
8. `MelonEmulator.loadRom` opens the ROM and internal save file in process `:ds`, booting the game.

## Edits to Copied Code
- `settings.gradle.kts`: Added `:core-ds`, `:ds-common`, `:ds-masterswitch`, `:ds-rcheevos-api`.
- `gradle/libs.versions.toml`: Added Hilt, KSP, Room, and DS AndroidX dependencies.
- `build.gradle.kts`: Added Hilt, Serialization, and KSP plugin aliases.
- `app/build.gradle.kts`: Added `:core-ds`, `:ds-common`, `:ds-masterswitch`, `:ds-rcheevos-api` dependencies and Hilt plugins.
- `app/src/main/java/com/khais42x/pocketlink/omni/OmniApplication.kt`: Ported `MelonDSApplication` startup logic into process `:ds`, `:phantom_primary`, and `:phantom_peer`. Annotated with `@HiltAndroidApp` and `Configuration.Provider`.
- `core-ds/build.gradle.kts`: Updated namespace to `me.magnum.melonds`, removed application plugins and flavors, set `ndk` abiFilters to `arm64-v8a`, disabled adrenotools, configured librashader build tasks for `arm64-v8a`.
- `core-ds/src/main/AndroidManifest.xml`: Configured process attributes (`:ds`, `:phantom_primary`, `:phantom_peer`), removed launcher activity aliases.
- `core-ds/src/main/java/com/khais42x/pocketlink/omni/ds/DsCore.kt`: Implemented `EmulatorCore` for DS.
- `core-ds/src/main/resources/META-INF/services/com.khais42x.pocketlink.omni.core.EmulatorCore`: Registered `DsCore`.
- `core-ds/src/main/java/me/magnum/melonds/impl/SharedPreferencesSettingsRepository.kt`: Redirected save file directory, save state directory, screenshot directory to app-internal paths (`context.getExternalFilesDir(null)`). Forced `saveNextToRomFile()` to `false`.
- `core-ds/src/main/java/me/magnum/melonds/impl/emulator/SramProvider.kt`: Implemented first-launch copy rule (copies existing save from ROM directory to Omni internal save directory, never overwrites or modifies original).
- `core-ds/src/main/java/me/magnum/melonds/impl/SettingsBackupManager.kt`: Blocked external user folder mirror writes and stale mirror deletions.
- `core-ds/src/main/java/me/magnum/melonds/impl/AndroidDSiNandManager.kt` & `AndroidEmulatorManager.kt`: Disabled DSiWare/NAND writes.
- `core-ds/src/test/java/me/magnum/melonds/impl/SaveSafetyTest.kt`: Added unit tests for path & copy safety rules.

## Write Paths and Blocking/Redirection Status
- **Save File / SRAM Directory**: Redirected in `SharedPreferencesSettingsRepository` to `context.getExternalFilesDir(null)/saves/`. `saveNextToRomFile()` returns `false`.
- **First-Launch Save Copy**: Handled in `SramProvider.kt`. Copies `.sav`/`.srm` from ROM folder to app save folder if missing; original file is untouched and never overwritten.
- **Save States Directory**: Redirected in `SharedPreferencesSettingsRepository` to `context.getExternalFilesDir(null)/savestates/`.
- **Save File Import / Creation**: `RomSaveFileManager` imports into `getSaveFileDirectory(rom)` which points to internal storage.
- **Save State Screenshots**: Saved to `context.getExternalFilesDir(null)/savestates/screenshots/`.
- **GBA-Slot Save**: Path redirected to internal app saves.
- **Phantom Saves**: Created in `context.cacheDir` or internal app directory.
- **Settings Backup Mirror**: External mirror writes and external deletions disabled in `SettingsBackupManager`.
- **DSiWare / NAND Writes**: Disabled in `AndroidDSiNandManager` and `AndroidEmulatorManager`.

## Build Log
- Build #1: Pending...
