# Deploy AI Car OS Backend to the Cloud (Works Anywhere on Mobile Data)

Your `ai-backend/` folder now includes `render.yaml`, `Procfile`, and `Dockerfile`.

## Option 1: Render (Free & Easiest)
1. Push your `ai-car-os` repo to GitHub (make sure `ai-backend/.env` is **not** pushed).
2. Go to [render.com](https://render.com) → **New → Web Service** → connect your GitHub repo.
3. Set:
   - **Root Directory:** `ai-backend`
   - **Build Command:** `pip install -r requirements.txt`
   - **Start Command:** `uvicorn main:app --host 0.0.0.0 --port $PORT`
4. Under **Environment Variables**, add:
   - `GEMINI_API_KEY` = your Google AI Studio key
   - `GEMINI_MODEL` = `gemini-2.0-flash`
5. Deploy and copy your live HTTPS URL (e.g. `https://ai-car-os-backend.onrender.com`).
6. Open **AI Car OS → Settings** on your phone, paste that HTTPS URL, and tap **Test Backend Connection**!

## Option 2: Docker (Fly.io / Cloud Run / Railway)
Build directly from `ai-backend/Dockerfile`, pass `GEMINI_API_KEY` as a secret environment variable, and expose port `8000`.
