# Clean Release Signing & Play Protect Fix

This clean build (`v1.0.0`, `versionCode 6`) removes the permissions that trigger Google Play Protect heuristics (`NotificationListenerService`, `SYSTEM_ALERT_WINDOW`, and cleartext HTTP) and bakes in your hosted HTTPS backend: `https://ai-car-os.vercel.app`.

## Optional: Add a Permanent Release Keystore (GitHub Secrets)
Run once on your laptop:
```bash
keytool -genkey -v -keystore ai-car-os-release.jks -alias aicaros -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 ai-car-os-release.jks > keystore.b64   # macOS: base64 -i ai-car-os-release.jks > keystore.b64
```
(Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("ai-car-os-release.jks")) | Set-Content keystore.b64`)

Add these 4 secrets in **GitHub → Repo Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64` = contents of `keystore.b64`
- `KEYSTORE_PASSWORD` = your keystore password
- `KEY_ALIAS` = `aicaros`
- `KEY_PASSWORD` = your key password

**Delete `keystore.b64` after adding the secret, and never commit `.jks` or `.b64` files to Git!**

Next push to `main` automatically outputs both:
- `ai-car-os-release-apk` (`app-release.apk` — consistent signature forever!)
- `ai-car-os-release-aab` (`app-release.aab` — ready to upload to Google Play Internal Testing)
