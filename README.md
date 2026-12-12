# CarStream UK
Android phone entertainment hub with official broadcaster links, YouTube web player and fallback, direct authorised HTTPS video playback, and a fixed UK radio library for Android Auto. Video is for safely parked phone use only. No video surface or lockout bypass is implemented for Android Auto. Live TV and BBC iPlayer require a UK TV Licence. Some providers require login, supported devices or region. Radio streams and compatibility require testing.

## Build
GitHub Actions builds a debug-signed APK using Java 17, SDK 35, Gradle 8.9 and AGP 8.7.3. Download CarStreamUK-debug from a successful run. Debug signing is for personal testing only; sideloading does not guarantee Android Auto visibility. No release signing key is included. Test on the phone and Android Auto before distribution.

## v0.2 vehicle tools
Parked-phone ANPR proof of concept: choose a cropped photo of an owned or authorised vehicle and use bundled on-device ML Kit text recognition to suggest current UK-format registrations. No live camera, background capture, location logging, vehicle tracking, police database, sharing, or retention. Accuracy and Android device compatibility not yet tested. Existing radio service unchanged. APK debug keys can differ across hosted builds; if Android reports a signature mismatch, uninstall the old test app before installing the new one.
