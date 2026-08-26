from __future__ import annotations

from datetime import datetime
from enum import StrEnum
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

GeneratedId = Annotated[
    str,
    StringConstraints(pattern=r"^[a-z][a-z0-9_]{1,47}$", min_length=2, max_length=48),
]
MinecraftId = Annotated[
    str,
    StringConstraints(pattern=r"^[a-z0-9_.-]+:[a-z0-9_./-]+$", min_length=3, max_length=128),
]


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid", validate_assignment=True)


class ItemType(StrEnum):
    FOOD = "food"
    GENERIC_ITEM = "generic_item"


class Rarity(StrEnum):
    COMMON = "common"
    UNCOMMON = "uncommon"
    RARE = "rare"
    EPIC = "epic"
    LEGENDARY = "legendary"


class BalanceMode(StrEnum):
    BALANCED = "balanced"
    CREATIVE = "creative"


class HistoryAction(StrEnum):
    GENERATE = "generate"
    DELETE = "delete"
    UNDO = "undo"


class EffectSpec(StrictModel):
    effect_id: MinecraftId
    duration_ticks: int = Field(ge=1, le=72_000)
    amplifier: int = Field(ge=0, le=4)
    probability: float = Field(ge=0.0, le=1.0)


class FoodSpec(StrictModel):
    nutrition: int = Field(ge=0, le=20)
    saturation_modifier: float = Field(ge=0.0, le=2.0)
    eat_duration_ticks: int = Field(ge=4, le=200)
    always_edible: bool = False


class TextureSpec(StrictModel):
    style: Literal["vanilla"] = "vanilla"
    prompt: str = Field(min_length=1, max_length=1000)
    asset_id: GeneratedId


class ItemMetadata(StrictModel):
    original_prompt: str = Field(min_length=1, max_length=1000)
    normalized_prompt: str = Field(min_length=1, max_length=1000)


class GeneratedItemSpec(StrictModel):
    schema_version: Literal[1] = 1
    id: GeneratedId
    type: ItemType
    display_name: str = Field(min_length=1, max_length=80)
    description: str = Field(min_length=1, max_length=400)
    rarity: Rarity = Rarity.COMMON
    stack_size: int = Field(ge=1, le=64)
    tags: list[str] = Field(default_factory=list, max_length=32)
    food: FoodSpec | None = None
    effects: list[EffectSpec] = Field(default_factory=list, max_length=8)
    texture: TextureSpec
    metadata: ItemMetadata

    @model_validator(mode="after")
    def food_matches_type(self) -> GeneratedItemSpec:
        if self.type is ItemType.FOOD and self.food is None:
            raise ValueError("food is required when type is food")
        if self.type is ItemType.GENERIC_ITEM and self.food is not None:
            raise ValueError("food must be null when type is generic_item")
        if self.texture.asset_id != self.id:
            raise ValueError("texture.asset_id must equal id")
        return self


class GeneratedItemDraft(StrictModel):
    """Provider-owned fields. IDs and prompt metadata remain system-owned."""

    type: ItemType
    display_name: str = Field(min_length=1, max_length=80)
    description: str = Field(min_length=1, max_length=400)
    rarity: Rarity = Rarity.COMMON
    stack_size: int = Field(ge=1, le=64)
    tags: list[str] = Field(default_factory=list, max_length=32)
    food: FoodSpec | None = None
    effects: list[EffectSpec] = Field(default_factory=list, max_length=8)
    texture_prompt: str = Field(min_length=1, max_length=1000)

    @model_validator(mode="after")
    def food_matches_type(self) -> GeneratedItemDraft:
        if self.type is ItemType.FOOD and self.food is None:
            raise ValueError("food is required when type is food")
        if self.type is ItemType.GENERIC_ITEM and self.food is not None:
            raise ValueError("food must be null when type is generic_item")
        return self


class GenerationRequest(StrictModel):
    protocol_version: Literal[1] = 1
    request_id: str = Field(min_length=8, max_length=80)
    prompt: str = Field(min_length=1, max_length=1000)
    world_id: GeneratedId


class GenerationUsage(StrictModel):
    input_tokens: int | None = Field(default=None, ge=0)
    output_tokens: int | None = Field(default=None, ge=0)
    total_tokens: int | None = Field(default=None, ge=0)


class GenerationRecord(StrictModel):
    schema_version: Literal[1] = 1
    generation_id: str
    generated_item_id: GeneratedId | None
    original_prompt: str
    normalized_prompt: str
    timestamp: datetime
    item_spec: GeneratedItemSpec | None
    provider: str
    model: str
    usage: GenerationUsage = Field(default_factory=GenerationUsage)
    success: bool
    error_code: str | None = None
    action: HistoryAction = HistoryAction.GENERATE
    undo_of: str | None = None
    texture_backup: str | None = None


class RegistryDocument(StrictModel):
    schema_version: Literal[1] = 1
    items: dict[GeneratedId, GeneratedItemSpec] = Field(default_factory=dict)


class HistoryDocument(StrictModel):
    schema_version: Literal[1] = 1
    records: list[GenerationRecord] = Field(default_factory=list)


class PreparedGeneration(StrictModel):
    schema_version: Literal[1] = 1
    request_id: str = Field(min_length=8, max_length=80)
    world_id: GeneratedId
    item_spec: GeneratedItemSpec
    history_record: GenerationRecord
