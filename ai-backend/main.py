import os
from dotenv import load_dotenv
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
import llm_client
from schemas import CommandRequest, CommandResponse

load_dotenv()

app = FastAPI(title="AI Car OS Backend", version="3.0.0")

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
        "version": "3.0.0",
        "status": "ok",
        "health_url": "/health",
        "models_url": "/v1/models",
        "command_url": "/v1/command",
    }


@app.get("/health")
async def health():
    has_gemini = bool(llm_client._clean_env("GEMINI_API_KEY"))
    has_openai = bool(llm_client._clean_env("LLM_API_KEY"))
    mode = "gemini" if has_gemini else ("openai_compatible" if has_openai else "offline_fallback")
    return {
        "status": "ok",
        "version": "3.0.0",
        "mode": mode,
        "has_gemini_key": has_gemini,
        "has_openai_key": has_openai,
        "gemini_model": llm_client.LAST_ACTIVE_MODEL or llm_client._clean_env("GEMINI_MODEL", "gemini-3.5-flash-lite"),
        "last_error": llm_client.LAST_ERROR,
    }


@app.get("/v1/models")
async def models():
    key = llm_client._clean_env("GEMINI_API_KEY")
    if not key:
        return {"error": "No GEMINI_API_KEY set", "models": []}
    try:
        return {"models": await llm_client.list_available_gemini_models(key)}
    except Exception as exc:
        return {"error": str(exc)[:220], "models": []}


@app.post("/v1/command", response_model=CommandResponse)
async def command(req: CommandRequest):
    return await llm_client.interpret_command(req.text, req.context)


@app.post("/v1/reset/{session_id}")
async def reset_session(session_id: str):
    llm_client._SESSION_HISTORY.pop(session_id, None)
    return {"status": "cleared", "session_id": session_id}
