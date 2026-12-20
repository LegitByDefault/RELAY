# RELAY

Standalone Android audio-text messaging application using a COFDM audio modem.

- **Canonical Android Studio project:** [`relay-android/`](relay-android/)
- **Application ID:** `com.legitbydefault.relay`
- **Developer label:** LegitByDefault
- **Version:** 1.20

## Build and test

From `relay-android/`:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is named `RELAY-1.20-debug.apk`. GitHub Actions runs the regression tests, builds the APK, and uploads it as a workflow artifact.

See [the project audit](relay-android/PROJECT_AUDIT.md) for implemented features, test coverage, remaining work, and known limitations. Use the [device-test checklist](relay-android/DEVICE_TEST_CHECKLIST.md) for phone/radio validation. CI builds do not constitute a hardware test on a phone or radio.
