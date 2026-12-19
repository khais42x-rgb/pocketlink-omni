# Working rules for PocketLink Omni

- Work on `claude/<phase-name>` branches. Never push directly to `main`.
- Never edit the files listed in `core-gba/verbatim.sha256` (the GBA RFU / Union Room link code and
  the relay server). They must stay byte-identical to `pocketlink-gba-claudes-version@827ea81`;
  `verifyVerbatim` and CI fail the build otherwise.
- Keep each emulator core isolated: its own Gradle module, its own native library, its own JNI
  package and its own Android process. Never merge cores into one CMake target.
- Never commit ROMs, BIOS or firmware dumps, save files, APKs or keystores.
- Record every change to ported code in `docs/PORTING-*.md`.
- Architecture and phase plan: `docs/ARCHITECTURE.md`.
