# How to Get AI Car OS Working Seamlessly on Your Car Screen

There are **3 real, proven ways** depending on your car and whether you want Google's Android Auto templates or your exact custom Liquid Glass UI.

---

## Way 1: Stock Factory Car (Android Auto) — Google Play Internal Testing
*Why this is needed:* Modern Android Auto (16.9 / 17.x+) hides sideloaded `CarAppService` apps installed from a file manager even when `Unknown sources` is ON. Installing via **Play Internal Testing** gives the app a genuine Play Store install record so it appears seamlessly in `Customize launcher` and on your car screen.

### One-Time Setup
1. Generate a permanent release keystore on your laptop:
   ```bash
   keytool -genkey -v -keystore ai-car-os-release.jks -alias aicaros -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Base64-encode it (do **NOT** commit `.jks` or `.b64` to Git!):
   - **macOS:** `base64 -i ai-car-os-release.jks > keystore.b64`
   - **Linux:** `base64 -w 0 ai-car-os-release.jks > keystore.b64`
   - **Windows PowerShell:** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("ai-car-os-release.jks")) | Set-Content keystore.b64`
3. Add 4 secrets in **GitHub → Repo Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64` (contents of `keystore.b64`)
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS` (`aicaros`)
   - `KEY_PASSWORD`
4. Push this `v14` folder to `main`. GitHub Actions automatically builds **`app-release.aab`** and **`app-release.apk`**.
5. In **Google Play Console**:
   - Create app → **Setup → Advanced settings → Release types** → add **Android Auto** form factor.
   - Go to **Testing → Internal testing** → upload **`app-release.aab`** → add your Gmail as a tester.
   - Open the **tester opt-in link** on your **S24 Ultra** and install from the Play Store.
6. Connect your **S24 Ultra** to your car → **AI Car OS** appears automatically in the car launcher with **zero Play Protect warnings**.

---

## Way 2: Exact Custom Liquid Glass UI on a Factory Car Screen — Android AI Box / Aftermarket Head Unit
Even with Play Internal Testing, stock Android Auto only lets apps render Google's native `androidx.car.app` templates (no custom WebView/Liquid Glass canvas).
- If your car has an **aftermarket Android head unit** (Android 10–13): copy `app-release.apk` onto a USB drive → install directly on the stereo → connect stereo to your phone's hotspot.
- If your car has a **factory stereo with wired Android Auto / CarPlay**: plug a wireless **Android AI Box** into the car's USB port. It runs full Android on your factory screen—install `app-release.apk` directly on it for the **100% custom Liquid Glass UI, 3D map, turn-by-turn voice, Browser, and YouTube**.

---

## Way 3: Zero Extra Cost, Works Right Now — Phone Mount + Split-Screen
- Mount the **S24 Ultra** in landscape, connect Bluetooth to the car stereo, and run **AI Car OS v14** directly (or save a Samsung **Edge Panel App Pair** with Google Maps on 60% + AI Car OS on 40%).
