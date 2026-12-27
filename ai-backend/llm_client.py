from collections import defaultdict, deque
import json
import os
import re
import httpx
from schemas import CommandContext, CommandResponse

SYSTEM_PROMPT = (
    "You are an in-car voice assistant. Return ONLY valid JSON with keys: "
    '"action" (one of: navigate, youtube, browser, media, call, system, answer), '
    '"target" (string or null), "value" (string or null), '
    '"speech" (1 short sentence, max 20 words, safe for driving). '
    'Rules: For navigation use action="navigate" and target=destination. '
    'For YouTube requests use action="youtube" and target=search query or null. '
    'For web browser/search use action="browser" and target=url or search query. '
    'For playback use action="media" and value in ["play","pause","next","previous"]. '
    'For phone calls use action="call" and target=name or number. '
    'For volume/brightness use action="system", target in ["volume","brightness"], '
    'value in ["up","down","mute"]. Otherwise use action="answer". '
    'Use conversation history and GPS coordinates when provided.'
)

# Rolling in-memory conversation history per session (last 6 turns = 12 messages)
_SESSION_HISTORY: dict[str, deque] = defaultdict(lambda: deque(maxlen=12))


def _record_turn(session_id: str, user_text: str, res: CommandResponse) -> None:
    hist = _SESSION_HISTORY[session_id]
    hist.append({"role": "user", "text": user_text})
    hist.append({"role": "assistant", "text": res.speech})


def _format_context(text: str, context: CommandContext) -> str:
    loc = f"lat={context.lat:.5f}, lng={context.lng:.5f}" if (context.lat is not None and context.lng is not None) else "unavailable"
    hist = list(_SESSION_HISTORY[context.session_id])
    hist_lines = "\n".join(f"{h['role']}: {h['text']}" for h in hist[-6:])
    parts = [f"Device: {context.device}, Speed: {context.current_speed_kmh} km/h, GPS: {loc}"]
    if hist_lines:
        parts.append(f"Recent history:\n{hist_lines}")
    parts.append(f"User said: {text}")
    return "\n\n".join(parts)


def _offline_fallback(text: str) -> CommandResponse:
    q = text.strip().lower()
    if "browser" in q or q.startswith("search "):
        q_clean = re.sub(r"^(open\s+browser|browser|search)\s*", "", text.strip(), flags=re.I).strip()
        return CommandResponse(action="browser", target=q_clean or "https://www.google.com", speech="Opening browser.")
    if "youtube" in q:
        search = re.sub(r"^(open|play|search|show)\s+(youtube|on youtube)?\s*", "", text.strip(), flags=re.I).strip()
        target = None if search.lower() in ("", "youtube", "app") else search
        msg = f"Opening YouTube for {target}." if target else "Opening YouTube."
        return CommandResponse(action="youtube", target=target, speech=msg)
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
        speech="Offline demo mode active. Try navigate, youtube, browser, play, pause, next, volume, or call.",
    )


def _extract_json(raw: str) -> CommandResponse:
    cleaned = re.sub(r"^```(?:json)?|```$", "", raw.strip(), flags=re.I).strip()
    return CommandResponse(**json.loads(cleaned))


async def _call_gemini(user_prompt: str, api_key: str) -> CommandResponse:
    model = os.getenv("GEMINI_MODEL", "gemini-2.0-flash").strip()
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={api_key}"
    payload = {
        "contents": [{"parts": [{"text": f"{SYSTEM_PROMPT}\n\n{user_prompt}"}]}],
        "generationConfig": {"temperature": 0.1, "responseMimeType": "application/json"},
    }
    async with httpx.AsyncClient(timeout=12.0) as client:
        resp = await client.post(url, json=payload)
        resp.raise_for_status()
        data = resp.json()
        raw = data["candidates"][0]["content"]["parts"][0]["text"]
        return _extract_json(raw)


async def _call_openai_compat(user_prompt: str, api_key: str) -> CommandResponse:
    api_url = os.getenv("LLM_API_URL", "https://api.openai.com/v1/chat/completions").strip()
    model = os.getenv("LLM_MODEL", "gpt-4o-mini").strip()
    payload = {
        "model": model,
        "temperature": 0.1,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": user_prompt},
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
    user_prompt = _format_context(text, context)
    gemini_key = os.getenv("GEMINI_API_KEY", "").strip()
    openai_key = os.getenv("LLM_API_KEY", "").strip()
    res = None
    try:
        if gemini_key:
            res = await _call_gemini(user_prompt, gemini_key)
        elif openai_key:
            res = await _call_openai_compat(user_prompt, openai_key)
    except Exception:
        res = None
    if res is None:
        res = _offline_fallback(text)
    _record_turn(context.session_id, text, res)
    return res
