import json
import os
import re
import httpx
from schemas import CommandContext, CommandResponse

SYSTEM_PROMPT = (
    "You are an in-car voice assistant. Return ONLY valid JSON with keys: "
    '"action" (one of: navigate, media, call, system, answer), '
    '"target" (string or null), "value" (string or null), '
    '"speech" (1 short sentence, max 20 words, safe for driving). '
    'Rules: For navigation use action="navigate" and target=destination. '
    'For playback use action="media" and value in ["play","pause","next","previous"]. '
    'For phone calls use action="call" and target=name or number. '
    'For volume/brightness use action="system", target in ["volume","brightness"], '
    'value in ["up","down","mute"]. Otherwise use action="answer".'
)


def _offline_fallback(text: str) -> CommandResponse:
    q = text.strip().lower()
    if any(w in q for w in ("navigate", "directions to", "take me to", "go to", "route to")):
        target = re.sub(r"^(navigate|directions|take me|go|route)\s+(to\s+)?", "", text.strip(), flags=re.I).strip()
        dest = target or "nearest petrol pump"
        return CommandResponse(action="navigate", target=dest, speech=f"Navigating to {dest}.")
    if "next" in q and any(w in q for w in ("song", "track", "music")):
        return CommandResponse(action="media", value="next", speech="Skipping to the next track.")
    if any(w in q for w in ("previous", "prev", "last song")):
        return CommandResponse(action="media", value="previous", speech="Going to the previous track.")
    if "pause" in q or "stop music" in q:
        return CommandResponse(action="media", value="pause", speech="Pausing playback.")
    if "play" in q or "resume" in q:
        return CommandResponse(action="media", value="play", speech="Resuming playback.")
    if q.startswith("call ") or q.startswith("dial "):
        who = re.sub(r"^(call|dial)\s+", "", text.strip(), flags=re.I).strip()
        return CommandResponse(action="call", target=who, speech=f"Opening dialer for {who}.")
    if "volume" in q:
        if "mute" in q:
            return CommandResponse(action="system", target="volume", value="mute", speech="Muting media volume.")
        if any(w in q for w in ("up", "louder", "increase")):
            return CommandResponse(action="system", target="volume", value="up", speech="Turning volume up.")
        return CommandResponse(action="system", target="volume", value="down", speech="Turning volume down.")
    if "brightness" in q:
        val = "up" if any(w in q for w in ("up", "brighter", "increase")) else "down"
        return CommandResponse(action="system", target="brightness", value=val, speech=f"Adjusting brightness {val}.")
    return CommandResponse(
        action="answer",
        speech="Offline demo mode active. Try navigate, play, pause, next, volume, or call.",
    )


def _extract_json(raw: str) -> CommandResponse:
    cleaned = re.sub(r"^```(?:json)?|```$", "", raw.strip(), flags=re.I).strip()
    return CommandResponse(**json.loads(cleaned))


async def _call_gemini(text: str, context: CommandContext, api_key: str) -> CommandResponse:
    model = os.getenv("GEMINI_MODEL", "gemini-2.0-flash").strip()
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={api_key}"
    prompt = f"{SYSTEM_PROMPT}\nUser said: {text}\nDevice: {context.device}, Speed: {context.current_speed_kmh} km/h"
    payload = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {"temperature": 0.1, "responseMimeType": "application/json"},
    }
    async with httpx.AsyncClient(timeout=12.0) as client:
        resp = await client.post(url, json=payload)
        resp.raise_for_status()
        data = resp.json()
        raw = data["candidates"][0]["content"]["parts"][0]["text"]
        return _extract_json(raw)


async def _call_openai_compat(text: str, context: CommandContext, api_key: str) -> CommandResponse:
    api_url = os.getenv("LLM_API_URL", "https://api.openai.com/v1/chat/completions").strip()
    model = os.getenv("LLM_MODEL", "gpt-4o-mini").strip()
    payload = {
        "model": model,
        "temperature": 0.1,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {
                "role": "user",
                "content": f"User said: {text}\nDevice: {context.device}, Speed: {context.current_speed_kmh} km/h",
            },
        ],
    }
    async with httpx.AsyncClient(timeout=12.0) as client:
        resp = await client.post(
            api_url,
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
            json=payload,
        )
        resp.raise_for_status()
        data = resp.json()
        raw = data["choices"][0]["message"]["content"]
        return _extract_json(raw)


async def interpret_command(text: str, context: CommandContext) -> CommandResponse:
    gemini_key = os.getenv("GEMINI_API_KEY", "").strip()
    openai_key = os.getenv("LLM_API_KEY", "").strip()
    try:
        if gemini_key:
            return await _call_gemini(text, context, gemini_key)
        if openai_key:
            return await _call_openai_compat(text, context, openai_key)
    except Exception:
        pass
    return _offline_fallback(text)
