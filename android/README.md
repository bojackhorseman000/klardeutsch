# KlarDeutsch Android
A self-contained Android WebView wrapper around the original PWA. The build bundles the original HTML, manifest and icons, replaces the web speech API with a native Android German TTS bridge, and uses the Android document picker for JSON exports. Microphone permission is requested when recording. The root PWA stays unchanged.

Build from the repository root with JDK 17 and Android SDK platform 35 / build tools 35.0.0: `bash android/build-apk.sh`. Output: `android/build/KlarDeutsch.apk`.

The APK is sideloadable (Android 6+); German voice availability and microphone support depend on the device's TTS and Android System WebView. The automated build signs with a disposable key, so later builds may require uninstalling the old APK first; configure a persistent private signing key before publishing upgrades.
