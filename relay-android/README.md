# RELAY

Standalone Android audio-text messaging application using a COFDM audio modem. Application ID: `com.legitbydefault.relay`. Developer label: `LegitByDefault`.

## Build

From this directory:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/RELAY-1.20-debug.apk`.

## Project notes

- The verified feature inventory, test coverage, known limitations, and remaining work are in [PROJECT_AUDIT.md](PROJECT_AUDIT.md).
- Use [DEVICE_TEST_CHECKLIST.md](DEVICE_TEST_CHECKLIST.md) for the phone/radio validation pass.
- GitHub Actions runs unit tests before building and uploading the debug APK.
- CI success does not substitute for testing with the actual Android phone, RA89, and a second compatible modem endpoint.
- REL​AY v1 direct-message and delivery-ACK exchange is implemented in source; two-station over-the-air interoperability still requires device testing.
