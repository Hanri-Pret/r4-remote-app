# R4 Remote (Android)

Control an Arduino Uno R4 WiFi over MQTT (EMQX) from anywhere, with optional history from Supabase.

**Get the app:** open the [Releases](../../releases) page on your phone and tap `R4Remote.apk`.

**Set it up:** open `setup/make-qr.html` (in the main R4 Remote folder) on a computer, fill in the broker details, and scan the code in the app.

## Building

GitHub Actions builds the APK on every upload (`.github/workflows/build.yml`) and publishes it on the Releases page. Signing uses two repository secrets, `SIGNING_KEYSTORE` and `SIGNING_PASSWORD`. Without them, the build uses a temporary key, and a later build can't then be installed over it as an update.

To build locally instead, open this folder in Android Studio and run it.

- Kotlin + Jetpack Compose, min Android 8.0
- MQTT: Eclipse Paho over TLS (port 8883), with the server certificate and host name checked
- Settings encrypted with an Android Keystore AES-256-GCM key
- QR scanning: Google code scanner (no camera permission needed)
- Optional app lock: fingerprint, face or screen lock (androidx.biometric)
