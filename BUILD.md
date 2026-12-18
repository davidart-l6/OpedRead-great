# Building OpedRead

Requirements: JDK 17, Python 3.10 or later, Android SDK Platform 36 and Build Tools 36.0.0. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. The project uses Gradle 8.13, Android Gradle Plugin 8.13.2 and Java 8 source compatibility. Release APKs target ARM64.

## Build and test

```powershell
python tools/prepare-runtime.py
.\gradlew.bat clean assembleDebug testDebugUnitTest
.\gradlew.bat assembleRelease
```

On Linux or macOS, use `python3` and `./gradlew`. The initial build needs access to Gradle, Google Maven, Maven Central and four pinned GitHub release archives. `tools/runtime-lock.json` records SHA-256 hashes for archives, nested AARs, JARs and ARM64 files. The build checks native files against these hashes.

The runtime preparation tools and CI workflow are included. A clean build of this distribution has not yet been independently verified.

## Offline builds

After a successful online build, retain `local-dependencies/downloads`, the dependency and wrapper caches in `GRADLE_USER_HOME`, and the required Android SDK. With the preparation script and cached archives available:

```powershell
python tools/prepare-runtime.py --offline
.\gradlew.bat --offline clean assembleDebug testDebugUnitTest assembleRelease
```

Run `connectedDebugAndroidTest` with a compatible device.

## Comparing release builds

Build from a clean checkout of the same commit with the same toolchain, locked dependencies and signing key. The APK records its Git revision. A source archive without Git history lacks that revision. The APK omits the optional randomized Play SDK dependency metadata. Use `Get-FileHash -Algorithm SHA256` on both signed outputs to compare the full files.

## Release signing

Release APKs are unsigned by default. Set the following environment variables to enable v2/v3 signing during `assembleRelease`. Keep credentials outside the repository.

| Variable | Purpose |
| --- | --- |
| `OPEDREAD_SIGN_STORE` | Keystore path |
| `OPEDREAD_SIGN_ALIAS` | Key alias |
| `OPEDREAD_SIGN_STORE_PASSWORD` | Keystore password |
| `OPEDREAD_SIGN_KEY_PASSWORD` | Key password |

Output: `app/build/outputs/apk/release/`. Verify signing with `apksigner verify --verbose --print-certs`. Check native packaging:

```powershell
python tools/audit-native-apk.py app/build/outputs/apk/release/app-release-unsigned.apk
zipalign -c -P 16 4 app/build/outputs/apk/release/app-release-unsigned.apk
```
