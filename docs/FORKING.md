# Forking Blanc Core

Blanc Core is meant to be the base of your own launcher.

## Layout

| Part | What it is | Touch it when |
|---|---|---|
| `core/` (Kotlin/JVM) | versions, libraries, assets, loaders, Java/LWJGL download, launch arguments, accounts | you change what/how things install or launch |
| `app/` (Android) | the screens (`MainActivity`), game screen + touch controls (`GameActivity`, `ControlsOverlay`), bridge to the native engine (`PojavRuntime`) | you change the UI or controls |
| `native/` | CMake build of `libpojavexec` (Amethyst, LGPL-3.0), `androidnsbypass` and gl4es (MIT) | you change the engine |

## Make it yours

1. **App id and name:** `applicationId` in `app/build.gradle.kts` and `android:label` in `app/src/main/AndroidManifest.xml`. Do not use "Minecraft" or Mojang's logos in the name or icon.
2. **Signing:** `app/blanc-debug.p12.b64` is a public debug key. Make your own key for releases and never commit it.
3. **Where downloads come from:** `DefaultRuntime.kt` (Java and LWJGL, pinned with SHA-1).
4. **UI:** everything is plain Android views in `MainActivity.kt`; replace it with Compose or XML whenever you like. The launcher logic is in `BlancLauncher`, so the UI stays thin.

## Accounts

Only offline profiles exist (`AccountStore`). A Microsoft account type can be added later. What it needs (checked in Dec 2026):

- your **own** Azure app registration (public client, device-code flow, personal accounts);
- **Mojang approval** of that app/client ID (form: https://aka.ms/mce-reviewappid). Without it Minecraft Services answers `Invalid app registration` (HTTP 403);
- never reuse another launcher's client ID.

The flow is: device code -> Microsoft token -> Xbox Live -> XSTS -> `login_with_xbox` -> ownership check -> profile. Then `Account(username, uuid, accessToken, userType = "msa")` goes straight into the launch arguments; `LaunchCommandBuilder` already fills `auth_access_token` and `user_type`.

## Licenses you inherit

- Amethyst/PojavLauncher native code and LWJGL pieces: **LGPL-3.0**. Keep your fork's source public, keep the license files and credits.
- gl4es: MIT. OpenJDK: GPLv2 + Classpath Exception.
- Minecraft itself is never included; players download it from Mojang.
