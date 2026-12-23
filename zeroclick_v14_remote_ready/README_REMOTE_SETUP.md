# ZeroClick V1.4 Remote Research Setup (authenticated)

This update keeps the project limited to manually triggered, fixed synthetic scenarios. It does not exploit devices, monitor messages, collect personal data, or run in the background.

## Security changes
- The dashboard and dashboard event APIs require HTTP Basic authentication.
- The Android event endpoint requires an individual Bearer token per device.
- The Android app rejects non-HTTPS remote URLs (HTTP is allowed only for emulator loopback testing).
- No SMS, notifications, contacts, files, location, microphone, or camera permissions/data are used.
- Do not commit secrets, APKs, local.properties, virtual environments, or database files.

## 1. Deploy the backend to Render
1. Create a private GitHub repository.
2. Upload the contents of the `zeroclick_v14_android` project folder. Do not upload `.venv`, `.idea`, `build`, `local.properties`, `.env`, or `events.db`.
3. In Render, create a new Blueprint and connect that repository. Select `backend/render.yaml` as the Blueprint file if asked.
4. Configure these environment variables for the web service:
   - `ADMIN_USERNAME`: choose a unique admin username.
   - `ADMIN_PASSWORD`: use a long, unique password (at least 20 characters).
   - `DEVICE_TOKENS`: JSON object mapping each unique random token to a device label. Example format:
     `{"RANDOM_TOKEN_FOR_YOUR_PHONE":"owner-vivo","RANDOM_TOKEN_FOR_FRIEND":"friend-phone"}`
5. Deploy. Copy the HTTPS service URL, such as `https://your-service.onrender.com`.

Generate two separate tokens on your laptop (run twice in PowerShell):
```powershell
py -c "import secrets; print(secrets.token_urlsafe(32))"
```
Keep the tokens private. Put the token-to-label JSON in Render's `DEVICE_TOKENS` environment variable. Give each person only their own token. Never paste tokens or the admin password into chat or commit them to GitHub.

## 2. Admin dashboard
Open the HTTPS service URL in your browser. The browser will request the Basic Auth username/password. Use `ADMIN_USERNAME` and `ADMIN_PASSWORD`. The dashboard and its event list are admin-only.

## 3. Build the updated Android APK
1. Open the `android` folder in Android Studio.
2. Let Gradle sync finish.
3. Build > Build Bundle(s) / APK(s) > Build APK(s), or run:
   `.\gradlew.bat :app:assembleDebug`
4. APK output:
   `androidppuild\outputspk\debugpp-debug.apk`

## 4. Configure each phone
1. Install the newly built APK on each authorized phone. The old APK does not have the token field and will not authenticate to this backend.
2. Enter the Render HTTPS URL in Dashboard server URL.
3. Enter that phone's individual token in Device access token.
4. Tap Test dashboard connection. Expected result: HTTP 200.
5. Tap a synthetic scenario. Expected result: HTTP 201.
6. Refresh the authenticated dashboard to see the event under that phone's label.

## Data persistence warning
This starter Render configuration uses a local SQLite database. On a free ephemeral service, data can be lost when the instance restarts or redeploys. Treat this deployment as a connectivity prototype, not a permanent research archive. Before collecting research data, add persistent managed storage (for example, PostgreSQL) and test backups/retention.

## Safety and deployment rules
- Use only the two consenting test devices and the fixed synthetic scenario buttons.
- Do not expose the old unauthenticated V1.4 server or forward port 5000 from your router.
- Do not deploy secrets in source code or inside a public Git repository.
- Use HTTPS only for remote traffic. The health endpoint is public and returns status only.
- The app is a synthetic telemetry demonstrator, not an antivirus or a real zero-click exploit detector.
