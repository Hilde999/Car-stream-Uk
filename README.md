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
