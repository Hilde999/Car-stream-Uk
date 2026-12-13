# CarStream 2.0 — navigation-first rebuild
Native Kotlin Android source on carstream-v2. Existing main, carstream-compat and carpal-mvp are preserved. Uses Google Navigation SDK 7.7.0 and Places SDK 4.3.1 with actual map fragment, destination search, route calculation, start/end guidance and voice instructions. No mock map or simulated GPS. This is a navigation alpha, not a complete app.

## Setup
Create a billing-enabled Google Cloud project; enable Navigation SDK and Places API (New). Restrict an Android API key to package uk.co.carstream.next and the signing certificate SHA-1. Set GitHub Actions secret MAPS_API_KEY or private local Gradle property/environment variable of the same name. Never commit credentials. Android API keys are extractable from APKs; restrict APIs, signing identity and quotas. Without the key navigation is disabled with an explicit setup message. Stable signing is required for subsequent updates.

## Acceptance gates
Compile and lint; verify real map and precise location on phone, UK address and business search, route calculation/cancellation, turn-by-turn, ETA, spoken instructions and off-route rerouting. Check permission denial, network loss, app closure, rotation and battery use. Do not rely on unvalidated guidance as sole navigation. Add full Google attribution and third-party notices before distribution. Device testing and Google Cloud provisioning are not available in this session. Media3, authorised ANPR and Android Auto are separate future milestones after navigation testing.
