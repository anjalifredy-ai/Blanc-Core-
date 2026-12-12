# Testing without a PC

You do not need Android Studio. GitHub builds the APK for you.

## 1. Add the build workflow (one time, from the GitHub website)

The connection used by Claude cannot create files under `.github/workflows`, so add it yourself:

1. Open the repo in a browser (desktop-site mode helps on a phone), switch to branch `phase-2`.
2. Add file -> Create new file. Name it exactly `.github/workflows/build.yml`.
3. Paste the contents of `docs/build.yml.example`. Commit to `phase-2`.

## 2. Get the APK

1. Actions tab -> the **Build APK** run (it starts on every push to `phase-2`; you can also press *Run workflow*).
2. When it is green, open the run and download the artifact **blanc-core-debug-apk** (a zip containing the APK).
3. Unzip, install the APK (allow "install unknown apps").

If the run is red: open the failed step, copy the error text, and send it to Claude to fix. The code has never been compiled before this, so expect a few rounds.

## 3. What you can test today

| Step | Expected |
|---|---|
| App opens | Simple screen with buttons |
| 2. Install game | Downloads the chosen Minecraft version (needs internet, uses a few hundred MB) |
| 1. Install bundled runtime | Works only if you committed `jre17-android-arm64_tar.xz` into `app/src/main/assets/runtime/` before the build |
| 3. Play, then 4. Show last game log | Reads `logs/latest.log`. Today it will stop with an error (missing LWJGL / GLFW layer). That error text is useful: send it to Claude |

The game will **not** draw yet. Real rendering needs the GLFW layer and Android LWJGL natives (see `docs/CORE_STATUS.md`).
