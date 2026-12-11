# Runtime pack: Java

## Checked archives (arm64 is what real phones need)

| Archive | Java | Arch | Usable? |
|---|---|---|---|
| jre17-android-arm64 | 17.0.19 | aarch64 | **Yes** (checked below) |
| jre17-android-arm | 17 | 32-bit ARM | No, app ships arm64-v8a only |
| jre17-android-x86 | 17 | x86 | Emulator only |
| jre21-android-arm | 21.0.1 | 32-bit ARM | No |
| jre21-android-x86_64 | 21.0.1 | x86_64 | Emulator only |
| **jre21-android-arm64** | 21 | aarch64 | **Missing** |
| jre8 (any arch) | 8 | - | Not provided |

**Minecraft 1.20.5 and newer (including 1.21.x) need Java 21**, so `jre21-android-arm64` is required for them. Get it from the same place as the other archives.

## What was verified in jre17-android-arm64

- `libjvm.so` and `libjli.so` are ELF aarch64 and link against Android's `libc.so` / `libdl.so` / `libm.so` (bionic, not glibc).
- Layout matches `RuntimeLayout`: `lib/server/libjvm.so`, `lib/libjli.so`, `lib/modules`, `release`.
- `release` says `OS_ARCH=aarch64`, `JAVA_VERSION=17.0.19`; modules include java.base, java.desktop, jdk.unsupported, jdk.zipfs and more.
- The only symlinks are license files under `legal/`; the installer skips symlinks.
- SHA-1 of the archive: `2eba66a232014ef3f0aa3b4ca0905d1f105ef027`

Not verified: where the build came from (`IMPLEMENTOR` is `N/A`, built by a CI runner), and that it actually starts on a device.

## How to use

1. Create a GitHub Release (e.g. tag `runtime-v1`) in your repo and upload the archive(s) as assets.
2. Copy `runtime-manifest.example.json`, fix the URLs, add one entry per Java version (`dest` must be `java-17`, `java-21`), host it (a release asset or a raw file), and paste its URL in the app's "Runtime manifest URL" field.
3. The app downloads, verifies the SHA-1, and extracts into `<files>/blanc/runtime/java-<major>`.

Compute a SHA-1 with `sha1sum <file>`.

## Java version choice

`GameLauncher` uses the smallest *installed* Java that is at least what the version asks for. Without Java 8, old versions (up to 1.16.x) run on Java 17, which works for most vanilla setups but not for old Forge.

## License

OpenJDK is GPLv2 with the Classpath Exception. If you redistribute the JRE, ship its license files (they are in `legal/`) and make the corresponding source available.
