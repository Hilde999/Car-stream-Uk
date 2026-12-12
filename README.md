# CarStream UK
Android phone entertainment hub with official broadcaster links, YouTube web player and fallback, direct authorised HTTPS video playback, and a fixed UK radio library for Android Auto. Video is for safely parked phone use only. No video surface or lockout bypass is implemented for Android Auto. Live TV and BBC iPlayer require a UK TV Licence. Some providers require login, supported devices or region. Radio streams and compatibility require testing.

## Build
GitHub Actions builds a debug-signed APK using Java 17, SDK 35, Gradle 8.9 and AGP 8.7.3. Download CarStreamUK-debug from a successful run. Debug signing is for personal testing only; sideloading does not guarantee Android Auto visibility. No release signing key is included. Test on the phone and Android Auto before distribution.
