# Parked Mini Game Diagnostic

An honest, minimal **parked mini-game** diagnostic APK — "Target Rush":
tap the moving target as many times as you can in 30 seconds. Hits shrink
and speed up the target and build a combo; misses cost 3 points. Best
score is kept on the device. It is a real game and says so:

- `android:appCategory="game"` in the manifest
- `android.intent.category.CAR_LAUNCHER` launcher entry (plus normal `LAUNCHER`),
  which is how a parked game declares Android Auto support
- **No** `distractionOptimized` meta-data — it must not be usable while driving,
  and a car system should block or suspend it when driving restrictions apply
- **No video, no web view, no internet permission** (the build script fails
  if any of those creep in)
- Pauses itself in `onPause()` and on window-focus loss; resume is manual
- On-screen diagnostics: package, app category, `FEATURE_AUTOMOTIVE`,
  car UI mode, device, SDK level and display size

## Get the APK

GitHub Actions builds a debug-signed APK on every push to `main`:

1. Open the **Actions** tab of this repository.
2. Open the latest successful **Build APK** run.
3. Download the `parked-mini-game-diagnostic-apk` artifact (APK + badging +
   manifest dump + SHA-256).

Local build (Android SDK + JDK 17 required):

```bash
bash build.sh   # writes dist/parked-mini-game-diagnostic-debug.apk
```

The build uses the SDK build tools directly (aapt2, javac, d8, zipalign,
apksigner) — no Gradle and no third-party dependencies. The APK is
debug-signed for sideload testing only; it is not a Play Store build.

## Notes and limits

- Package: `com.ricardosaraujo.parkedminigamediagnostic`, minSdk 26, targetSdk 35.
- Games are a parked-app category for both Android Automotive OS and
  Android Auto (phone projection), subject to each system's policy and
  version. Whether a given head unit lists or launches it depends on that
  OEM's parked-app / UX-restriction policy.
- This app does not try to bypass any driving restriction — that is the
  point of the diagnostic.
