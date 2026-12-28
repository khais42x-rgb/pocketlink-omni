# Vendored librashader

## Provenance
- Source: [SnowflakePowered/librashader](https://github.com/SnowflakePowered/librashader.git)
- Pinned Revision: `76462c030b75c4f2d56e5386c3d4d7d1128318b8`
- Applied Patches: `0001-gles-history-copy.patch`, `0002-vk-history-format.patch` pre-applied to this vendored source tree.

## Vendoring Instructions
To re-vendor crates for offline builds:
```bash
cargo install cargo-vendor-filterer
cargo vendor-filterer --platform=aarch64-linux-android --keep-dep-kinds=no-dev --manifest-path librashader-capi/Cargo.toml ../librashader-vendor
```
