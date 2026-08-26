from __future__ import annotations

from ai_mod_creator.domain.models import RegistryDocument

_VARIATION_MARKERS = (
    "別バージョン",
    "別のバージョン",
    "もう1種類",
    "もう一種類",
    "別種類",
    "another version",
    "different version",
    "variant",
)


class DuplicateGenerationError(ValueError):
    code = "DUPLICATE_GENERATION"


def reject_duplicate_prompt(normalized_prompt: str, registry: RegistryDocument) -> None:
    lowered = normalized_prompt.casefold()
    if any(marker.casefold() in lowered for marker in _VARIATION_MARKERS):
        return
    for item in registry.items.values():
        if item.metadata.normalized_prompt.casefold() == lowered:
            raise DuplicateGenerationError(
                f"似たアイテム『{item.display_name}』が既に存在します。"
            )
