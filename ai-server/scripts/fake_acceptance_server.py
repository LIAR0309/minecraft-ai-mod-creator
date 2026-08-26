"""Development-only deterministic sidecar for manual Minecraft protocol acceptance."""

from __future__ import annotations

from io import BytesIO

import uvicorn
from PIL import Image, ImageDraw

from ai_mod_creator.api.app import create_app
from ai_mod_creator.config.settings import Settings
from ai_mod_creator.domain.models import (
    FoodSpec,
    GeneratedItemDraft,
    GenerationUsage,
    Rarity,
)
from ai_mod_creator.generation.pipeline import GenerationPipeline
from ai_mod_creator.providers.base import ProviderResult
from ai_mod_creator.textures.processor import TextureProcessor
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidator


class AcceptanceLLM:
    name = "acceptance-fake"
    model = "fixed-curry-v1"

    async def generate_item(self, prompt: str) -> ProviderResult:
        return ProviderResult(
            draft=GeneratedItemDraft(
                type="food",
                display_name="カレー",
                description="食べると10秒間足が速くなる、香り豊かなカレー。",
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
                texture_prompt="A bowl of curry and rice",
            ),
            provider=self.name,
            model=self.model,
            usage=GenerationUsage(),
        )


class AcceptanceTexture:
    name = "acceptance-fake"
    model = "drawn-curry-v1"

    async def generate_texture(self, prompt: str) -> bytes:
        image = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
        draw = ImageDraw.Draw(image)
        draw.ellipse(
            (12, 42, 116, 112),
            fill=(222, 222, 210, 255),
            outline=(80, 65, 50, 255),
            width=5,
        )
        draw.pieslice((22, 50, 106, 102), 0, 180, fill=(154, 72, 25, 255))
        draw.pieslice((22, 50, 106, 102), 180, 360, fill=(244, 238, 201, 255))
        stream = BytesIO()
        image.save(stream, "PNG")
        return stream.getvalue()


def main() -> None:
    settings = Settings(
        llm_provider="local",
        texture_provider="local",
        data_dir="acceptance-data",
        staging_dir="acceptance-staging",
    )

    def pipeline() -> GenerationPipeline:
        return GenerationPipeline(
            llm=AcceptanceLLM(),
            textures=AcceptanceTexture(),
            balance=BalanceEngine(),
            semantic=SemanticValidator(),
            processor=TextureProcessor(),
            data_root=settings.data_dir,
            staging_root=settings.staging_dir,
        )

    uvicorn.run(create_app(settings, pipeline), host="127.0.0.1", port=8765)


if __name__ == "__main__":
    main()
