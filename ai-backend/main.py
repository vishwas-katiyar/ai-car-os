import os
from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from llm_client import _SESSION_HISTORY, interpret_command
from schemas import CommandRequest, CommandResponse

load_dotenv()

app = FastAPI(title="AI Car OS Backend", version="2.0.0")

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
    return {"status": "ok", "version": "2.0.0", "mode": mode}


@app.post("/v1/command", response_model=CommandResponse)
async def command(req: CommandRequest):
    return await interpret_command(req.text, req.context)


@app.post("/v1/reset/{session_id}")
async def reset_session(session_id: str):
    _SESSION_HISTORY.pop(session_id, None)
    return {"status": "cleared", "session_id": session_id}
