# Third-party sources

## gl4es (renderer)

- Project: https://github.com/ptitSeb/gl4es, license MIT
- Pinned version: **v1.1.6**, commit `c9895df34cd466c23bc60c2bd3db3d87e98fcbe7`

Two ways to provide it:

1. **Automatic:** do nothing. `native/CMakeLists.txt` fetches the pinned commit from GitHub at build time.
2. **Local copy:** unzip the official release into `third_party/gl4es/` so that `third_party/gl4es/CMakeLists.txt` exists. Delete its `traces/` folder first (about 45 MB of test data you do not need).

Keep the upstream `LICENSE` file with the sources.
