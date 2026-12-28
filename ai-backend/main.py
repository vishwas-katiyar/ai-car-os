import os
from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
import llm_client
from schemas import CommandRequest, CommandResponse

load_dotenv()

app = FastAPI(title="AI Car OS Backend", version="2.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/")
async def root():
    return {
        "service": "AI Car OS Backend",
        "status": "ok",
        "health_url": "/health",
        "command_url": "/v1/command",
    }


@app.get("/health")
async def health():
    has_gemini = bool(os.getenv("GEMINI_API_KEY", "").strip())
    has_openai = bool(os.getenv("LLM_API_KEY", "").strip())
    if has_gemini:
        mode = "gemini"
    elif has_openai:
        mode = "openai_compatible"
    else:
        mode = "offline_fallback"
    return {
        "status": "ok",
        "version": "2.0.0",
        "mode": mode,
        "has_gemini_key": has_gemini,
        "has_openai_key": has_openai,
        "gemini_model": llm_client.LAST_ACTIVE_MODEL or os.getenv("GEMINI_MODEL", "gemini-2.5-flash"),
        "last_error": llm_client.LAST_ERROR,
    }


@app.post("/v1/command", response_model=CommandResponse)
async def command(req: CommandRequest):
    return await llm_client.interpret_command(req.text, req.context)


@app.post("/v1/reset/{session_id}")
async def reset_session(session_id: str):
    llm_client._SESSION_HISTORY.pop(session_id, None)
    return {"status": "cleared", "session_id": session_id}
