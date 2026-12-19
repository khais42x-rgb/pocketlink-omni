# PocketLink Omni
Unified GBA + DS + GameCube/Wii Android Emulator

One Android app with a shared game library that opens each game in the right emulator core:

| Files | Core | Source | Status |
|---|---|---|---|
| `.gba` `.agb` `.gbc` `.gb` (and `.zip` containing them) | `:core-gba` | PocketLink GBA (aGBA / mGBA 0.11.0) with the RFU / Union Room wireless link | Phase 2 |
| `.nds` `.ndz` | `:core-ds` | PocketLink DS (melonDS Android) | Phase 3 |
| `.iso` `.rvz` `.gcz` `.gcm` `.wbfs` `.wia` `.ciso` `.wad` | `:core-gc` | Dolphin | Phase 4 |

Each core is an isolated Android library with its own native library, its own JNI package and its
own Android process. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Building

Requirements: JDK 21, Android SDK platform 37, NDK `30.0.15729638`, CMake `3.31.6`
(Android Studio's SDK Manager can install all three).

```sh
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk` (arm64-v8a only).

Every push to a `claude/**` branch is built by GitHub Actions
(`.github/workflows/android-build.yml`), which also checks the verbatim GBA link files and that
each native library exports only JNI entry points. The APK is attached to the run as an artifact.

## Online GBA link

The relay server is unchanged from PocketLink GBA:

```sh
python server/gba_relay_server.py
```

## Rules

- Work happens on `claude/<phase-name>` branches; nothing is pushed directly to `main`.
- The GBA link files listed in `core-gba/verbatim.sha256` must stay byte-identical; the build fails otherwise.
- Never commit ROMs, BIOS or firmware dumps, save files, APKs or keystores. Users supply their own legally obtained games.

## Licence

GPL-3.0 for the combined app (see [LICENSE](LICENSE)). Parts keep their own licences:
see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
