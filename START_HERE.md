# START HERE — Build & Run AI Car OS Using VS Code + GitHub Actions (No Android Studio)

Follow these steps in order. You do **not** need to install Android Studio.

---

## Step 1: Unzip & Open in VS Code
1. Unzip `ai-car-os-ready.zip`.
2. Open **VS Code** → **File → Open Folder...** → select the `ai-car-os` folder.
3. (Optional) Install these extensions from the VS Code Extensions tab (`Ctrl+Shift+X`):
   - **GitHub Actions** (`github.vscode-github-actions`)
   - **Python** (`ms-python.python`)
   - **Kotlin** (`fwcd.kotlin`)
   - **XML** (`redhat.vscode-xml`)

---

## Step 2: Run the AI Backend on Your Laptop
1. Open the VS Code terminal (`Ctrl+~`).
2. Run:
   ```bash
   cd ai-backend
   python -m venv .venv
   # Windows:
   .venv\Scripts\activate
   # macOS / Linux:
   source .venv/bin/activate

   pip install -r requirements.txt
   copy .env.example .env    # macOS/Linux: cp .env.example .env
   uvicorn main:app --host 0.0.0.0 --port 8000
   ```
3. Leave `GEMINI_API_KEY` blank in `.env` for **built-in offline demo mode** (works immediately with no API key!).
4. Verify in your browser or phone browser (on the **same Wi-Fi / hotspot**):
   ```text
   http://<your-laptop-ip>:8000/health
   ```
   You should see: `{"status":"ok","version":"1.0.0","mode":"offline_fallback"}`
   - To find `<your-laptop-ip>`: run `ipconfig` (Windows, look for IPv4) or `hostname -I` / `ifconfig` (macOS/Linux).

---

## Step 3: Build the APK in the Cloud (GitHub Actions)
1. Create a new repository on [GitHub](https://github.com/new) named `ai-car-os`.
2. In the VS Code terminal (from the **root** `ai-car-os` folder, not inside `ai-backend/`):
   ```bash
   git init
   git add .
   git commit -m "Initial AI Car OS commit"
   git branch -M main
   git remote add origin https://github.com/<your-username>/ai-car-os.git
   git push -u origin main
   ```
   *(Check that `.github/workflows/build-apk.yml` was pushed too!)*
3. Open your repo on GitHub → click the **Actions** tab.
4. Click **Build AI Car OS APK** and wait ~3–4 minutes for the green checkmark.
   - *(If it doesn't start automatically, click **Run workflow**.)*
5. Click the finished run → under **Artifacts**, download **`ai-car-os-debug-apk`**.
6. Unzip it to get **`app-debug.apk`**.

---

## Step 4: Install the APK on Your Phones
1. Copy `app-debug.apk` to your **Samsung Galaxy S24 Ultra** (and your **Galaxy J2** if it runs Android 6.0+).
2. Tap `app-debug.apk` on the phone to install.
   - If prompted, allow **Install unknown apps** for your file manager.
3. Open **AI Car OS** and allow **Location** and **Microphone** permissions when asked.

---

## Step 5: Connect the App to Your Laptop Backend
1. Make sure your phone and laptop are on the **same Wi-Fi network** (or your phone's hotspot).
2. Inside **AI Car OS**, tap **SETTINGS**.
3. In **AI Backend URL**, enter `http://<your-laptop-ip>:8000` (no trailing slash).
4. Tap **Test Backend Connection** — you should see `Connected: API OK`.
5. Tap **Pick from Paired Bluetooth Devices** and select your car stereo.
6. Tap **Grant Overlay Permission** (required on Android 10+ so auto-launch works smoothly).
7. Tap **Save & Return to Dashboard**.
8. Test right away by tapping **Demo: Petrol Pump** or **TAP TO TALK**!

---

## Step 6: Connect Your S24 Ultra to Your Car (Android Auto)
1. On your **S24 Ultra**:
   - Open **Settings → Android Auto** (search "Android Auto" in Settings).
   - Scroll down and tap **Version** **10 times** until Developer Mode unlocks.
   - Tap the **⋮ menu** (top-right) → **Developer settings**.
   - Check **Unknown sources**.
2. Plug the **S24 Ultra** into your car via USB (or connect via Wireless Android Auto).
3. Open the app drawer on your car screen — **AI Car OS** will appear automatically with Maps, Media controls, AI Petrol Pump navigation, and backend status!

---

## Step 7: Optional Upgrades Later
- **Turn on real AI (Gemini Flash):** Put your key in `ai-backend/.env` under `GEMINI_API_KEY=...` and restart `uvicorn`.
- **Use AI Car OS as default Home Launcher (J2 / Android head unit):** Uncomment the two `CATEGORY_HOME` lines inside `android-app/app/src/main/AndroidManifest.xml`, push to GitHub, and download the updated APK.
- **If GitHub Actions fails:** Open the red step log, copy the error message, and paste it back into chat to fix it immediately.
