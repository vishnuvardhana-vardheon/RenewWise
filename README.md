# RenewWise

Android app that tracks vehicle renewal dates (insurance, PUC, fitness, permit, road tax) and sends reminders before they expire. Works offline; no ads, no account.

## Build locally
Needs JDK 17 and the Android SDK (Android Studio installs both).

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease bundleRelease
```

Release builds need an upload key. Set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` as environment variables, or put them in `keystore.properties` (git-ignored).

## CI
`.github/workflows/android.yml` runs unit tests, builds a signed APK and an AAB, and uploads both as workflow artifacts. Pushes to `main` also upload the AAB to Play internal testing once the `PLAY_SERVICE_ACCOUNT_JSON` secret is set.

Secrets used: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and optionally `PLAY_SERVICE_ACCOUNT_JSON`.

## Docs
- [PRIVACY.md](PRIVACY.md): privacy policy draft
- [STORE_LISTING.md](STORE_LISTING.md): Play Store listing draft
