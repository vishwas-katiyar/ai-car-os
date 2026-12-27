# AI Car OS — Complete Setup & Showcase Guide

## 1. Start the AI Backend (Laptop)
```bash
cd ai-backend
python -m venv .venv
source .venv/bin/activate   # Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env
# Optional: set GEMINI_API_KEY in .env (blank = offline demo mode)
uvicorn main:app --host 0.0.0.0 --port 8000
```
Quick test:
```bash
python test_backend.py
```

## 2. Build & Install the Android App
1. Open `android-app/` in **Android Studio** and let Gradle sync.
2. Connect your **Samsung Galaxy S24 Ultra** (or **Galaxy J2** running Android 6.0+) with USB Debugging enabled.
3. Click **Run** to build and install the APK.
4. Open **Settings** inside the app:
   - Enter `http://<your-laptop-ip>:8000` and tap **Test Backend Connection**.
   - Tap **Pick from Paired Bluetooth Devices** and select your car stereo.
   - Tap **Grant Overlay Permission** (required on Android 10+ for auto-launch).

## 3. Connect to a Real Car (Android Auto on S24 Ultra)
1. On the S24 Ultra: *Settings → Android Auto → tap Version 10 times → ⋮ menu → Developer settings → check **Unknown sources***.
2. Plug the S24 Ultra into your car via USB (or connect via Wireless Android Auto).
3. **AI Car OS** automatically appears inside the car's Android Auto launcher with Maps, Media controls, AI Preset navigation, and live backend health status.

## 4. Test on Laptop Without a Car (Desktop Head Unit)
1. In Android Studio SDK Manager, install **Android Auto Desktop Head Unit emulator**.
2. On the S24 Ultra, inside Android Auto Developer settings, tap **Start head unit server**.
3. On your laptop run:
   ```bash
   adb forward tcp:5277 tcp:5277
   ./desktop-head-unit
   ```

## 5. 3-Beat Showcase Script
1. **Standalone on Galaxy J2:** Show the dark landscape dashboard, clock, GPS speed, and instant **Demo Preset** or voice actions.
2. **Auto-Launch Moment:** Plug in power or connect car Bluetooth — show **AI Car OS** launching automatically with zero taps.
3. **Real Car Screen (S24 Ultra):** Connect via USB/Wireless Android Auto and trigger *AI: Navigate to Nearest Petrol Pump* and *Next Track* directly from the car display.
