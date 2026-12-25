# Natki Mobile

Companion mobile music player for [Natki](https://github.com/kan-ckm/Natki), built for Android (with future iOS support).

## Architecture

- **UI & Platform (Android):** Kotlin + Jetpack Compose + AndroidX Media3 (`ExoPlayer` / `MediaSessionService`) + WorkManager + Coil
- **Core Logic (shared Rust):** `natki-core` bridged via UniFFI (`natki-ffi`, compiled with `cargo-ndk`)
- **Desktop Companion Sync:** **Natki Link v2** (mDNS LAN discovery, ECDH P-256 + HMAC-SHA256 authenticated sync & Range streaming)

## Status

Early scaffolding (**Phase 0** — setting up the `natki-ffi` bridge and Android MVP foundation).

## License

GNU General Public License v3.0 — see [LICENSE](./LICENSE).
