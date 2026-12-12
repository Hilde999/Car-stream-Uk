# CarPal — private motoring social network

Independent mobile-first web MVP, working name (not trademark-cleared). This development branch does not replace CarStream UK main. No production service or Android APK yet.

## Run
Python 3.11+:
    python -m venv .venv
    source .venv/bin/activate
    pip install -r requirements.txt
    python app.py

Open http://127.0.0.1:8000 in two separate browser profiles. Create different accounts, search exact usernames, request and accept friendship, add vehicles, exchange text and voice notes. Camera-based number plate harvesting is not part of CarPal. The map uses OpenStreetMap tiles via Leaflet. Voice and geolocation require a compatible secure browser origin (localhost is allowed for development).

## Deploy only after review
Use a persistent SQLite volume, HTTPS reverse proxy, unique stable SECRET_KEY and HTTPS=1. For example:
    gunicorn --workers 1 --threads 4 --bind 0.0.0.0:8000 app:app
Do not expose Flask's dev server publicly. Map tile service usage must follow its policy; obtain production mapping infrastructure. Current authentication uses password hashing, cookie sessions, CSRF token, basic throttling; no email verification, MFA, password reset, moderation or account deletion UI yet. Voice notes are stored as blobs limited to 1MB, not end-to-end encrypted. For pilot use only. Add retention/deletion policies, storage quotas, abuse reports, load/security testing and age policy before launch.

Private friend graph, direct text/voice messages, garages visible to accepted friends, blocking and removal, explicitly consented per-friend expiring foreground phone location (latest position only, hidden after 90 seconds stale), no background location, no third-party tracking. Sharing expires and stops on page hide where the browser supports it; stale or expired coordinates are not returned. No vehicle GPS hardware. No live calls, push notifications, convoy groups, Android Auto, turn-by-turn navigation, or public social feed yet. UI polls every five seconds; no real-time socket transport. Voice notes up to 30 seconds. 


## Android v0.2
The separate Android application (package uk.co.carpal.app) embeds the same responsive web frontend from a user-configured HTTPS origin; it is not a fully native rewrite. It supports permission prompts for microphone and foreground location, denies other WebView permission requests, blocks top-level navigation to other origins, and stops sharing/recording when the app is paused on a best-effort basis. Server-side expiry/staleness remains enforced. No background location, Android Auto, or voice calls yet. The GitHub Actions workflow on carpal-mvp builds an installable debug APK. Download the artifact ZIP and extract app-debug.apk. CI debug signing keys may change between builds; uninstalling loses local connection settings.

The first screen asks for the HTTPS server address. No live server is created by installing this APK. All friends must connect to the same deployed backend. Do not enter credentials into an untrusted server. The backend needs a persistent volume and a reverse proxy providing valid HTTPS.
Docker deployment example (local test only):
    docker build -t carpal .
    docker volume create carpal-data
    docker run --rm -p 127.0.0.1:8000:8000 -v carpal-data:/data -e HTTPS=0 -e SECRET_KEY=REPLACE_WITH_A_RANDOM_SECRET carpal
For public hosting, set HTTPS=1, a securely generated stable SECRET_KEY, persistent storage, and a trusted TLS proxy. Add production authentication, abuse moderation, encryption/retention controls and security review before exposing to general users. The mobile app requires real HTTPS even for pilot deployment.
