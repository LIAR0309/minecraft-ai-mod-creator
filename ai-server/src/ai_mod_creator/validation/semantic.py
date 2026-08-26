from __future__ import annotations

from ai_mod_creator.domain.models import GeneratedItemDraft

# Server-side defense in depth. The Fabric runtime also resolves every effect against
# the live Minecraft registry before applying it.
ALLOWED_EFFECTS = frozenset(
    {
        "minecraft:absorption",
        "minecraft:blindness",
        "minecraft:conduit_power",
        "minecraft:darkness",
        "minecraft:fire_resistance",
        "minecraft:glowing",
        "minecraft:haste",
        "minecraft:health_boost",
        "minecraft:hunger",
        "minecraft:instant_damage",
        "minecraft:instant_health",
        "minecraft:invisibility",
        "minecraft:jump_boost",
        "minecraft:levitation",
        "minecraft:luck",
        "minecraft:mining_fatigue",
        "minecraft:nausea",
        "minecraft:night_vision",
        "minecraft:poison",
        "minecraft:regeneration",
        "minecraft:resistance",
        "minecraft:saturation",
        "minecraft:slow_falling",
        "minecraft:slowness",
        "minecraft:speed",
        "minecraft:strength",
        "minecraft:unluck",
        "minecraft:water_breathing",
        "minecraft:weakness",
        "minecraft:wither",
    }
)


class SemanticValidationError(ValueError):
    code = "SEMANTIC_VALIDATION_FAILED"


class SemanticValidator:
    def validate(self, draft: GeneratedItemDraft) -> GeneratedItemDraft:
        unknown = sorted(
            {
                effect.effect_id
                for effect in draft.effects
                if effect.effect_id not in ALLOWED_EFFECTS
            }
        )
        if unknown:
            raise SemanticValidationError("Unknown Minecraft effect(s): " + ", ".join(unknown))
        return draft
