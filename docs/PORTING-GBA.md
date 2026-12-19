# How PocketLink GBA was ported into `:core-gba`

Source: `khais42x-rgb/pocketlink-gba-claudes-version` at commit `827ea81`
("Snapshot: PocketLink GBA RFU/trade working baseline"). The original repository was not changed.

## Copied byte for byte

| From | To |
|---|---|
| `mgba/` | `cores/mgba/` (plus `LICENSE`, the MPL-2.0 text) |
| `app/src/main/cpp/*` except `CMakeLists.txt` | `core-gba/src/main/cpp/` |
| `app/src/main/java/` | `core-gba/src/main/java/` (except the three files listed below) |
| `app/src/main/res/`, `app/src/main/assets/` | `core-gba/src/main/res/`, `core-gba/src/main/assets/` |
| `server/gba_relay_server.py` | `server/gba_relay_server.py` |

`RfuAdapter.h`, `RfuAdapter.cpp`, `LinkTransport.h`, `LinkTransport.cpp` and
`server/gba_relay_server.py` are hash-guarded by `core-gba/verbatim.sha256`. The `verifyVerbatim`
Gradle task runs before every `:core-gba` build and fails if any of them changes; CI also runs
`sha256sum --check core-gba/verbatim.sha256`. The `w0` steady-UNI checks and the sequence/ACK logic
are untouched. `Bridge.cpp`, `Emulator.cpp/.h`, `LocalLinkDriver.cpp/.h` and `AudioOutput.cpp/.h`
are also unchanged.

## Changed (build files)

- `core-gba/src/main/cpp/CMakeLists.txt`: `MGBA_ROOT` now points to `cores/mgba`; added hidden
  visibility, `-Wl,--exclude-libs,ALL` and the `core-common/native/exports.map` version script.
  Source list, compile flags and the `-z max-page-size=16384` link flag are unchanged.
  Also force-includes `<mutex>` for `libagba`: `RfuAdapter.h` uses `std::mutex` / `std::lock_guard`
  without including `<mutex>` (NDK r28's libc++ provided it indirectly through `<functional>`), and
  newer libc++ versions drop such indirect includes. The guarded header itself is not touched.
- `core-gba/build.gradle.kts`: Android library (was an application). Namespace stays
  `dev.neofodere.agba`. NDK r30 and CMake 3.31.6 (were r28 and 3.22.1). `BuildConfig.VERSION_NAME`
  and `VERSION_CODE` are now `buildConfigField`s, because library modules do not generate them.
- `core-gba/src/main/AndroidManifest.xml`: no Application class and no launcher entry; every activity
  runs in the `:gba` process and sets `Theme.Agba` itself; adds `GbaLaunchActivity`.
- `core-gba/consumer-rules.pro`: aGBA's `proguard-rules.pro`, as consumer rules.

## Changed (Kotlin, three files)

1. `dev/neofodere/agba/AgbaApp.kt`: was the `Application`; now a per-process holder with the same
   members (`settings`, `library`, `cheats`, `states`, `themeMode`) plus `getString(...)`, so
   `Context.app` and every call site keep working.
2. `dev/neofodere/agba/library/LibraryViewModel.kt`: `application as AgbaApp` became
   `AgbaApp.get(application)`.
3. `dev/neofodere/agba/data/LibraryRepository.kt`: added `upsert(game)`, which records one game
   picked in the Omni library exactly as aGBA's folder scan would.

## Added

- `com/khais42x/pocketlink/omni/gba/GbaCore.kt`: the `EmulatorCore` implementation.
- `com/khais42x/pocketlink/omni/gba/GbaLaunchActivity.kt`: in the `:gba` process, registers the game
  with aGBA's library and opens aGBA's unchanged `EmulatorActivity`. Save files, states, cheats,
  settings and the RFU / Union Room link therefore behave as in aGBA; link settings are in aGBA's
  Settings screen, reachable from its in-game menu.
- `META-INF/services/com.khais42x.pocketlink.omni.core.EmulatorCore`.

## Not carried over

- `CLAUDE.md` (a leftover task prompt from an earlier session).
- `.github/workflows/release.yml`, `Makefile` and the signing set-up (aGBA release tooling).
- `gradle/gradle-daemon-jvm.properties` (Omni runs Gradle on JDK 21).
- `res/` at the repository root (README images).
