from __future__ import annotations

from typing import Any


def migrate_document(raw: dict[str, Any]) -> tuple[dict[str, Any], bool]:
    """Upgrade the only pre-release document shape (implicit schema v0) to v1."""
    if "schema_version" in raw:
        return raw, False
    migrated = dict(raw)
    migrated["schema_version"] = 1
    return migrated, True
