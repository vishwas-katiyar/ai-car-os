from typing import Literal, Optional
from pydantic import BaseModel, Field


class CommandContext(BaseModel):
    device: str = "android_phone"
    session_id: str = "default"
    lat: Optional[float] = None
    lng: Optional[float] = None
    current_speed_kmh: int = 0


class CommandRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=500)
    context: CommandContext = Field(default_factory=CommandContext)


ActionType = Literal["navigate", "youtube", "browser", "media", "call", "system", "answer"]


class CommandResponse(BaseModel):
    action: ActionType
    target: Optional[str] = None
    value: Optional[str] = None
    speech: str
    mode: str = "gemini"
    debug_error: Optional[str] = None
