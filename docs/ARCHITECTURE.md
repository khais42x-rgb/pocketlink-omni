# PocketLink Omni architecture

Approved in the Phase 1 plan (20 December 2026).

## Modules

```
:app --> :core-common
  |--> :core-gba --> :core-common
  |--> :core-ds  --> :core-common, :ds-common, :ds-masterswitch, :ds-rcheevos-api   (Phase 3)
  `--> :core-gc  --> :core-common                                                  (Phase 4)
```

No core depends on another core. `:core-common` has no native code.

| Module | Native libraries | JNI package | Process |
|---|---|---|---|
| `:core-gba` | `libagba.so` | `dev.neofodere.agba.core` | `:gba` |
| `:core-ds` | `libmelonDS-android-frontend.so`, `liblibrashader.so`, `libc++_shared.so` | `me.magnum.melonds.*` | `:ds` |
| `:core-gc` | `libmain.so` | `org.dolphinemu.dolphinemu.*` | `:gc` |

## Directory layout

```
app/            :app  Compose shell: library, ROM folder scanner, router
core-common/    :core-common  EmulatorCore API; native/exports.map (export whitelist)
core-gba/       :core-gba  aGBA as a library (cpp, Kotlin, res), verbatim.sha256
cores/mgba/     mGBA 0.11.0 as trimmed by aGBA (vendored, MPL-2.0)
cores/melonds/  melonDS-android-lib (Phase 3)
cores/dolphin/  Dolphin git submodule (Phase 4)
server/         gba_relay_server.py (verbatim)
```

## The EmulatorCore contract

`core-common/src/main/java/com/khais42x/pocketlink/omni/core/EmulatorCore.kt`

- `id`: `CoreId.GBA`, `DS` or `GC`
- `extensions`: file types the core opens
- `capabilities`: save states, rewind, cheats, local link, online link
- `launchIntent(context, request)`: the Intent that starts the core

Cores are found with `java.util.ServiceLoader` (`META-INF/services/...EmulatorCore` in each core
module), so `:app` never references core internals and never loads a core's native library.
`RomRouter` maps file extensions to cores and looks inside `.zip` files.

Each core keeps its original Kotlin package names, because its native library's JNI function names
are tied to them. The shared contract is therefore in Kotlin, not in JNI.

## Toolchain

| Item | Value |
|---|---|
| Gradle | 9.7.1 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.4.10 |
| compileSdk / targetSdk / minSdk | 37 / 37 / 26 |
| NDK | 30.0.15729638 for every module (per-module fallback allowed if a core breaks) |
| CMake | 3.31.6 (CMake 4 rejects the DS build's `cmake_minimum_required(VERSION 3.4.1)`; Dolphin needs 3.25+) |
| Language standard | per target: mGBA C11, aGBA C++17, melonDS C++17, Dolphin C++23 |
| C++ runtime | static per core; `libc++_shared.so` only for librashader (Phase 3), from the same NDK |
| Java | 21; core library desugaring on in `:app` (Dolphin needs it) |
| ABIs | arm64-v8a only |

Versions live in `gradle/libs.versions.toml`.

## Symbol isolation

1. One shared library per core, with its third-party code linked statically inside it.
2. Export whitelist: `core-common/native/exports.map` exports only `Java_*` and `JNI_On*`;
   cores also link with `-Wl,--exclude-libs,ALL` and build with hidden visibility. CI checks every
   `.so` in the APK with `llvm-nm -D --defined-only`.
3. One Android process per core, so duplicate copies of mGBA, enet, zstd and rcheevos, and the
   SIGSEGV handlers of the melonDS JIT and Dolphin fastmem, never share an address space.
4. No duplicate `.so` file names: AGP's duplicate check stays on, with no blanket `pickFirst`.
   adrenotools is built for Dolphin only (`-DMELONDS_ENABLE_ADRENOTOOLS=0` for DS).
5. One Application class (`OmniApplication`) that runs only the start-up for the process it is in.
6. Shell resources use the `omni_` prefix. Before Phase 3, check DS and GBA resource names for
   collisions (library resources with the same name silently override each other).

## Phases

1. Read-only inspection and plan (done).
2. `:app`, `:core-common`, `:core-gba`, `verifyVerbatim`, CI (this branch).
3. `:core-ds` (PocketLink DS, adrenotools off, freebios kept).
4. `:core-gc` (Dolphin submodule in `cores/dolphin`, shallow, pinned; only Android Externals fetched).
5. GBA <-> GameCube link bridge: add upstream mGBA's `src/gba/sio/dolphin.c` to `:core-gba` as a new
   file and connect the `:gba` and `:gc` processes over a local socket.
