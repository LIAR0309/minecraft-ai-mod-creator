from __future__ import annotations

import re


class UnsupportedGenerationType(ValueError):
    code = "UNSUPPORTED_GENERATION_TYPE"

    def __init__(self, generation_type: str) -> None:
        self.generation_type = generation_type
        super().__init__(f"Generation type is not available in the MVP: {generation_type}")


UNSUPPORTED_PATTERNS: tuple[tuple[str, re.Pattern[str]], ...] = (
    ("mob", re.compile(r"(?:\bmob\b|モブ|ペンギン|クリーパー|ゾンビ)", re.IGNORECASE)),
    ("block", re.compile(r"(?:\bblock\b|ブロック)", re.IGNORECASE)),
    ("weapon", re.compile(r"(?:\bweapon\b|\bsword\b|武器|剣|刀)", re.IGNORECASE)),
    ("armor", re.compile(r"(?:\barmor\b|防具|鎧)", re.IGNORECASE)),
    ("dimension", re.compile(r"(?:\bdimension\b|ディメンション|次元)", re.IGNORECASE)),
)


def reject_unsupported_intent(prompt: str) -> None:
    for generation_type, pattern in UNSUPPORTED_PATTERNS:
        if pattern.search(prompt):
            raise UnsupportedGenerationType(generation_type)

