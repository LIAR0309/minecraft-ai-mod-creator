from __future__ import annotations

from typing import Any, Literal

from pydantic import Field

from ai_mod_creator.domain.models import GeneratedItemSpec, StrictModel


class ProgressEvent(StrictModel):
    protocol_version: Literal[1] = 1
    type: Literal["progress"] = "progress"
    request_id: str
    stage: str
    progress: int = Field(ge=0, le=100)
    message: str


class CompletedEvent(StrictModel):
    protocol_version: Literal[1] = 1
    type: Literal["completed"] = "completed"
    request_id: str
    generated_item: GeneratedItemSpec
    texture_url: str


class ErrorEvent(StrictModel):
    protocol_version: Literal[1] = 1
    type: Literal["error"] = "error"
    request_id: str
    code: str
    message: str
    details: dict[str, Any] = Field(default_factory=dict)
