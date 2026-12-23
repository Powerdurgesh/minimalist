# ZeroClick Android Research Monitor

This project is a consent-based synthetic security telemetry demonstration. The Android app sends only one of four manually selected scenario identifiers. It does not perform device exploitation, background monitoring, or personal-data collection.

For authenticated remote deployment, follow **README_REMOTE_SETUP.md**.

Project layout:
- `backend/`: Flask API and dashboard; Render deployment manifest is `backend/render.yaml`.
- `android/`: Android Studio Kotlin application.

Do not expose the original V1.4 unauthenticated backend to the public internet. Use the updated authenticated backend and HTTPS for remote use.
