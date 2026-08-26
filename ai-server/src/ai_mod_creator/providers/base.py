from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol

from ai_mod_creator.domain.models import GeneratedItemDraft, GenerationUsage


@dataclass(frozen=True, slots=True)
class ProviderResult:
    draft: GeneratedItemDraft
    provider: str
    model: str
    usage: GenerationUsage


class LLMProvider(Protocol):
    name: str
    model: str

    async def generate_item(self, prompt: str) -> ProviderResult: ...


class TextureProvider(Protocol):
    name: str
    model: str

    async def generate_texture(self, prompt: str) -> bytes: ...

