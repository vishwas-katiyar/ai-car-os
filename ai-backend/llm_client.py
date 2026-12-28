from collections import defaultdict, deque
import json
import os
import re
import httpx
from schemas import CommandContext, CommandResponse

SYSTEM_PROMPT = (
    "You are an in-car AI co-pilot. Return ONLY valid JSON with keys: "
    '"action" (one of: navigate, youtube, browser, media, call, system, answer), '
    '"target" (string or null), "value" (string or null), '
    '"speech" (1 crisp, helpful sentence, max 22 words, safe while driving). '
    'Rules: For navigation/places/routes use action="navigate" and target=place name. '
    'For YouTube use action="youtube" and target=search query or null. '
    'For web search/browser use action="browser" and target=url or search query. '
    'For playback use action="media" and value in ["play","pause","next","previous"]. '
    'For calls use action="call" and target=name or number. '
    'For volume/brightness use action="system", target in ["volume","brightness"], '
    'value in ["up","down","mute"]. For all general questions (weather, facts, chat, advice) '
    'use action="answer" and give the direct answer in speech.'
)

_SESSION_HISTORY: dict[str, deque] = defaultdict(lambda: deque(maxlen=12))
LAST_ERROR: str | None = None
LAST_ACTIVE_MODEL: str | None = None


def _record_turn(session_id: str, user_text: str, res: CommandResponse) -> None:
    hist = _SESSION_HISTORY[session_id]
    hist.append({"role": "user", "text": user_text})
    hist.append({"role": "assistant", "text": res.speech})


def _format_context(text: str, context: CommandContext) -> str:
    loc = (
        f"lat={context.lat:.5f}, lng={context.lng:.5f}"
        if (context.lat is not None and context.lng is not None)
        else "unavailable"
    )
    hist = list(_SESSION_HISTORY[context.session_id])
    hist_lines = "\n".join(f"{h['role']}: {h['text']}" for h in hist[-6:])
    parts = [f"Device: {context.device}, Speed: {context.current_speed_kmh} km/h, GPS: {loc}"]
    if hist_lines:
        parts.append(f"Recent history:\n{hist_lines}")
    parts.append(f"User said: {text}")
    return "\n\n".join(parts)


def _offline_fallback(text: str, reason: str) -> CommandResponse:
    q = text.strip().lower()
    if "browser" in q or q.startswith("search "):
        q_clean = re.sub(r"^(open\s+browser|browser|search)\s*", "", text.strip(), flags=re.I).strip()
        return CommandResponse(
            action="browser", target=q_clean or "https://www.google.com",
            speech="Opening browser.", mode="offline_fallback", debug_error=reason
        )
    if "youtube" in q:
        search = re.sub(r"^(open|play|search|show)\s+(youtube|on youtube)?\s*", "", text.strip(), flags=re.I).strip()
        target = None if search.lower() in ("", "youtube", "app") else search
        msg = f"Opening YouTube for {target}." if target else "Opening YouTube."
        return CommandResponse(
            action="youtube", target=target, speech=msg, mode="offline_fallback", debug_error=reason
        )
    if any(w in q for w in ("navigate", "directions to", "take me to", "go to", "route to")):
        target = re.sub(r"^(navigate|directions|take me|go|route)\s+(to\s+)?", "", text.strip(), flags=re.I).strip()
        dest = target or "nearest petrol pump"
        return CommandResponse(
            action="navigate", target=dest, speech=f"Routing to {dest}.", mode="offline_fallback", debug_error=reason
        )
    if "next" in q and any(w in q for w in ("song", "track", "music")):
        return CommandResponse(action="media", value="next", speech="Skipping to the next track.", mode="offline_fallback", debug_error=reason)
    if any(w in q for w in ("previous", "prev", "last song")):
        return CommandResponse(action="media", value="previous", speech="Going to the previous track.", mode="offline_fallback", debug_error=reason)
    if "pause" in q or "stop music" in q:
        return CommandResponse(action="media", value="pause", speech="Pausing playback.", mode="offline_fallback", debug_error=reason)
    if "play" in q or "resume" in q:
        return CommandResponse(action="media", value="play", speech="Resuming playback.", mode="offline_fallback", debug_error=reason)
    if q.startswith("call ") or q.startswith("dial "):
        who = re.sub(r"^(call|dial)\s+", "", text.strip(), flags=re.I).strip()
        return CommandResponse(action="call", target=who, speech=f"Opening dialer for {who}.", mode="offline_fallback", debug_error=reason)
    if "volume" in q:
        if "mute" in q:
            return CommandResponse(action="system", target="volume", value="mute", speech="Muting media volume.", mode="offline_fallback", debug_error=reason)
        if any(w in q for w in ("up", "louder", "increase")):
            return CommandResponse(action="system", target="volume", value="up", speech="Turning volume up.", mode="offline_fallback", debug_error=reason)
        return CommandResponse(action="system", target="volume", value="down", speech="Turning volume down.", mode="offline_fallback", debug_error=reason)
    return CommandResponse(
        action="answer",
        speech=f"AI fallback active: {reason}",
        mode="offline_fallback",
        debug_error=reason,
    )


def _extract_json(raw: str, mode: str) -> CommandResponse:
    cleaned = re.sub(r"^```(?:json)?|```$", "", raw.strip(), flags=re.I).strip()
    data = json.loads(cleaned)
    # Force valid action even if model improvises
    allowed = {"navigate", "youtube", "browser", "media", "call", "system", "answer"}
    if data.get("action") not in allowed:
        data["action"] = "answer"
    if not data.get("speech"):
        data["speech"] = "Done."
    data["mode"] = mode
    data["debug_error"] = None
    return CommandResponse(**data)


async def _call_gemini(user_prompt: str, api_key: str) -> CommandResponse:
    global LAST_ACTIVE_MODEL
    configured = os.getenv("GEMINI_MODEL", "gemini-2.0-flash").strip().strip('"').strip("'") or "gemini-2.0-flash"
    candidates = []
    for m in [configured, "gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-flash"]:
        if m and m not in candidates:
            candidates.append(m)

    last_exc = "Unknown Gemini error"
    async with httpx.AsyncClient(timeout=15.0) as client:
        for model in candidates:
            url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={api_key}"
            payload = {
                "contents": [{"parts": [{"text": f"{SYSTEM_PROMPT}\n\n{user_prompt}"}]}],
                "generationConfig": {"temperature": 0.2, "responseMimeType": "application/json"},
            }
            resp = await client.post(url, json=payload)
            if resp.status_code == 404:
                last_exc = f"Model {model} not found (404)"
                continue
            if resp.status_code >= 400:
                snippet = resp.text[:160].replace("\n", " ")
                raise RuntimeError(f"Gemini HTTP {resp.status_code}: {snippet}")
            data = resp.json()
            raw = data["candidates"][0]["content"]["parts"][0]["text"]
            LAST_ACTIVE_MODEL = model
            return _extract_json(raw, f"gemini:{model}")
    raise RuntimeError(last_exc)


async def _call_openai_compat(user_prompt: str, api_key: str) -> CommandResponse:
    api_url = os.getenv("LLM_API_URL", "https://api.openai.com/v1/chat/completions").strip()
    model = os.getenv("LLM_MODEL", "gpt-4o-mini").strip()
    payload = {
        "model": model,
        "temperature": 0.2,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": user_prompt},
        ],
    }
    async with httpx.AsyncClient(timeout=15.0) as client:
        resp = await client.post(
            api_url,
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
            json=payload,
        )
        if resp.status_code >= 400:
            snippet = resp.text[:160].replace("\n", " ")
            raise RuntimeError(f"LLM HTTP {resp.status_code}: {snippet}")
        data = resp.json()
        raw = data["choices"][0]["message"]["content"]
        return _extract_json(raw, f"openai:{model}")


async def interpret_command(text: str, context: CommandContext) -> CommandResponse:
    global LAST_ERROR
    user_prompt = _format_context(text, context)
    gemini_key = os.getenv("GEMINI_API_KEY", "").strip().strip('"').strip("'")
    openai_key = os.getenv("LLM_API_KEY", "").strip()

    if not gemini_key and not openai_key:
        LAST_ERROR = "No GEMINI_API_KEY or LLM_API_KEY set in environment variables."
        res = _offline_fallback(text, LAST_ERROR)
        _record_turn(context.session_id, text, res)
        return res

    try:
        if gemini_key:
            res = await _call_gemini(user_prompt, gemini_key)
        else:
            res = await _call_openai_compat(user_prompt, openai_key)
        LAST_ERROR = None
    except Exception as exc:
        LAST_ERROR = str(exc)[:220]
        res = _offline_fallback(text, LAST_ERROR)

    _record_turn(context.session_id, text, res)
    return res
