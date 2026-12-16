# RELAY optical UI maintenance handoff

## Current supplied APK baseline

- Uploaded artifact: `app-debug (1).apk`
- SHA-256: `1f4c8da2c23c286afd99c77efc6f5fcd6cef5bf0248c1af3ebee3c0b0d8b3cb2`
- APK build metadata: Android Gradle Plugin 8.5.2
- The APK contains the optical implementation under `com.ledcomm`, including `MainActivity.kt`, `Receiver.kt`, `Transmitter.kt`, and `ViewerView` symbols.
- This APK is a compiled reference artifact, not editable Android Studio source.

## User-requested changes

1. Increase the RECEIVE viewer's zoom slider size/visibility so it is easier to notice and manipulate. Preserve its zoom behavior and range.
2. Fix the main-screen touch behavior: tapping the black gap between TRANSMIT and the text input must not hide or toggle the input field. The input remains visible.
3. Fix RECEIVE navigation/lifecycle: tapping RECEIVE must show the receive view and keep it there while the receiver is active. Tapping the black receive screen must not accidentally navigate to the main screen or leave the camera active on the main screen. Camera preview belongs only to the receive view/session.
4. Preserve the existing TRANSMIT black-screen interaction while transmitting.
5. After a transmission finishes (successfully or with a handled error/cancel path), automatically return to the main screen and release/stop transmission resources. No manual black-screen tap should be required after completion.
6. Increase the small red status text in the receive viewer by approximately two size increments, keeping it legible and within the viewer bounds.
7. Before producing the release APK, give the APK a deliberate descriptive filename (not `app-debug.apk`), e.g. `RELAY-optical-ui-fixes-v1.apk`. Ensure the artifact name and installed app label are not confused: the request is specifically to rename the APK file.

## Source/build gap to resolve before implementation

The repository's currently published Android Studio source archive is the older `RELAY-Android-Studio-Source.zip` artifact. The uploaded APK contains a `com.ledcomm` optical app implementation, but its corresponding Kotlin/Gradle project source has not yet been located in the repository. Do not attempt to patch compiled DEX or claim a source-level fix from the APK alone.

Before editing/building, add the exact Android Studio project that produced the supplied APK (including Gradle wrapper, app module, Kotlin sources, resources, manifest, and build configuration) to this repository. Then implement the changes above in source, build, inspect the APK contents/name, and record the source commit, build result, and APK SHA-256 here.

## Acceptance checks

- Main screen: repeated taps in the black gap never hide the message input.
- RECEIVE: camera starts only in receive mode; black viewer taps do not exit receive mode; leaving receive mode stops camera preview/session.
- Zoom control: visibly larger touch target/track and thumb; zoom values and camera zoom behavior remain correct.
- Status: red status text is visibly larger without clipping.
- TRANSMIT: existing transmit presentation is preserved; completion automatically returns to main screen.
- Build: installable APK produced from the repository source, with a descriptive renamed APK artifact.
