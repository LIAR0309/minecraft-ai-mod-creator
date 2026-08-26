from __future__ import annotations

from io import BytesIO

import pytest
from PIL import Image

from ai_mod_creator.domain.models import (
    FoodSpec,
    GeneratedItemDraft,
    GenerationUsage,
    ItemType,
    Rarity,
)
from ai_mod_creator.providers.base import ProviderResult


@pytest.fixture
def curry_draft() -> GeneratedItemDraft:
    return GeneratedItemDraft(
        type=ItemType.FOOD,
        display_name="カレー",
        description="スパイスの香りが食欲をそそる温かいカレー。",
        rarity=Rarity.COMMON,
        stack_size=16,
        food=FoodSpec(
            nutrition=8,
            saturation_modifier=0.8,
            eat_duration_ticks=32,
            always_edible=False,
        ),
        effects=[
            {
                "effect_id": "minecraft:speed",
                "duration_ticks": 200,
                "amplifier": 0,
                "probability": 1.0,
            }
        ],
        texture_prompt="A warm bowl of Japanese curry with rice",
    )


@pytest.fixture
def png_bytes() -> bytes:
    image = Image.new("RGBA", (64, 48), (0, 0, 0, 0))
    for x in range(10, 54):
        for y in range(8, 42):
            image.putpixel((x, y), (190, 90, 25, 255))
    stream = BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


class FakeLLM:
    name = "fake"
    model = "fake-item-v1"

    def __init__(self, draft: GeneratedItemDraft) -> None:
        self.draft = draft

    async def generate_item(self, prompt: str) -> ProviderResult:
        return ProviderResult(
            draft=self.draft,
            provider=self.name,
            model=self.model,
            usage=GenerationUsage(input_tokens=10, output_tokens=20, total_tokens=30),
        )


class FakeTexture:
    name = "fake"
    model = "fake-texture-v1"

    def __init__(self, image: bytes) -> None:
        self.image = image

    async def generate_texture(self, prompt: str) -> bytes:
        return self.image

