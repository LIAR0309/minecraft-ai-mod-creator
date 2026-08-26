from __future__ import annotations

import json
from pathlib import Path

from pydantic import TypeAdapter

from ai_mod_creator.api.protocol import CompletedEvent, ErrorEvent, ProgressEvent
from ai_mod_creator.domain.models import FoodSpec, GeneratedItemSpec, GenerationRequest


def main() -> None:
    output = Path(__file__).resolve().parents[2] / "schemas"
    output.mkdir(parents=True, exist_ok=True)
    schemas = {
        "generated-item.schema.json": GeneratedItemSpec.model_json_schema(),
        "food.schema.json": FoodSpec.model_json_schema(),
        "protocol.schema.json": TypeAdapter(
            GenerationRequest | ProgressEvent | CompletedEvent | ErrorEvent
        ).json_schema(),
    }
    for name, schema in schemas.items():
        (output / name).write_text(
            json.dumps(schema, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )


if __name__ == "__main__":
    main()

