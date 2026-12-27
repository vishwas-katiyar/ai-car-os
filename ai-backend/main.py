import os
from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from llm_client import interpret_command
from schemas import CommandRequest, CommandResponse

load_dotenv()

app = FastAPI(title="AI Car OS Backend", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health")
async def health():
    if os.getenv("GEMINI_API_KEY", "").strip():
        mode = "gemini"
    elif os.getenv("LLM_API_KEY", "").strip():
        mode = "openai_compatible"
    else:
        mode = "offline_fallback"
    return {"status": "ok", "version": "1.0.0", "mode": mode}


@app.post("/v1/command", response_model=CommandResponse)
async def command(req: CommandRequest):
    return await interpret_command(req.text, req.context)
