from __future__ import annotations

from dataclasses import dataclass

from ai_mod_creator.domain.models import (
    BalanceMode,
    EffectSpec,
    GeneratedItemDraft,
    ItemType,
    Rarity,
)


@dataclass(frozen=True, slots=True)
class TierLimits:
    nutrition: int
    effects: int
    amplifier: int
    duration_ticks: int
    saturation_modifier: float


BALANCED_LIMITS: dict[Rarity, TierLimits] = {
    Rarity.COMMON: TierLimits(8, 1, 0, 200, 0.8),
    Rarity.UNCOMMON: TierLimits(10, 1, 1, 400, 1.0),
    Rarity.RARE: TierLimits(14, 2, 1, 600, 1.2),
    Rarity.EPIC: TierLimits(18, 2, 2, 1_200, 1.5),
    Rarity.LEGENDARY: TierLimits(20, 3, 3, 2_400, 2.0),
}


class BalanceEngine:
    def __init__(self, mode: BalanceMode = BalanceMode.BALANCED) -> None:
        self.mode = mode

    def apply(self, draft: GeneratedItemDraft) -> GeneratedItemDraft:
        if self.mode is BalanceMode.CREATIVE:
            return draft.model_copy(deep=True)
        limit = BALANCED_LIMITS[draft.rarity]
        effects = [
            EffectSpec(
                effect_id=effect.effect_id,
                duration_ticks=min(effect.duration_ticks, limit.duration_ticks),
                amplifier=min(effect.amplifier, limit.amplifier),
                probability=effect.probability,
            )
            for effect in draft.effects[: limit.effects]
        ]
        food = draft.food
        if draft.type is ItemType.FOOD and food is not None:
            food = food.model_copy(
                update={
                    "nutrition": min(food.nutrition, limit.nutrition),
                    "saturation_modifier": min(
                        food.saturation_modifier, limit.saturation_modifier
                    ),
                }
            )
        return draft.model_copy(update={"effects": effects, "food": food}, deep=True)

