from __future__ import annotations

import re
import secrets
import unicodedata

_KNOWN_SLUGS = {"カレー": "curry", "おにぎり": "rice_ball", "りんご": "apple"}


def create_generated_id(display_name: str) -> str:
    base = _KNOWN_SLUGS.get(display_name.strip()) or _ascii_slug(display_name)
    suffix = secrets.token_hex(3)
    base = base[: 48 - len(suffix) - 1].rstrip("_") or "item"
    return f"{base}_{suffix}"


def _ascii_slug(value: str) -> str:
    normalized = unicodedata.normalize("NFKD", value).encode("ascii", "ignore").decode()
    slug = re.sub(r"[^a-z0-9]+", "_", normalized.lower()).strip("_")
    if not slug or not slug[0].isalpha():
        return "item"
    return slug


def normalize_prompt(prompt: str) -> str:
    return " ".join(prompt.replace("\u3000", " ").strip().split())

