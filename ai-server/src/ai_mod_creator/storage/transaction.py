from __future__ import annotations

import json
import re
import shutil
from pathlib import Path

from ai_mod_creator.domain.models import (
    GeneratedItemSpec,
    GenerationRecord,
    PreparedGeneration,
)
from ai_mod_creator.storage.atomic import atomic_write_bytes, atomic_write_json
from ai_mod_creator.storage.repository import WorldRepository


class GenerationTransaction:
    def __init__(self, staging_root: Path, request_id: str) -> None:
        if re.fullmatch(r"[A-Za-z0-9_-]{8,80}", request_id) is None:
            raise ValueError("Request ID is not safe")
        self.staging_root = staging_root.resolve()
        self.path = (staging_root / request_id).resolve()
        if staging_root.resolve() not in self.path.parents:
            raise ValueError("Transaction path escaped staging root")
        self._prepared = False

    def __enter__(self) -> GenerationTransaction:
        self.path.mkdir(parents=True, exist_ok=False)
        return self

    def stage(
        self,
        item: GeneratedItemSpec,
        texture: bytes,
        *,
        world_id: str,
        record: GenerationRecord,
    ) -> None:
        atomic_write_json(self.path / "item.json", item.model_dump(mode="json"))
        atomic_write_bytes(self.path / "texture.png", texture)

        manifest = PreparedGeneration(
            request_id=self.path.name,
            world_id=world_id,
            item_spec=item,
            history_record=record,
        )
        atomic_write_json(self.path / "manifest.json", manifest.model_dump(mode="json"))

    def mark_prepared(self) -> None:
        self._prepared = True

    def __exit__(self, exc_type, exc, traceback) -> None:  # type: ignore[no-untyped-def]
        if not self._prepared:
            shutil.rmtree(self.path, ignore_errors=True)

    @classmethod
    def load(cls, staging_root: Path, request_id: str) -> tuple[PreparedGeneration, bytes]:
        transaction = cls(staging_root, request_id)
        try:
            manifest = PreparedGeneration.model_validate_json(
                (transaction.path / "manifest.json").read_text(encoding="utf-8")
            )
            texture = (transaction.path / "texture.png").read_bytes()
        except (OSError, json.JSONDecodeError, ValueError) as error:
            raise FileNotFoundError("Prepared generation was not found or is invalid") from error
        return manifest, texture

    @classmethod
    def commit_prepared(
        cls, staging_root: Path, data_root: Path, request_id: str
    ) -> GeneratedItemSpec:
        transaction = cls(staging_root, request_id)
        manifest, texture = cls.load(staging_root, request_id)
        repository = WorldRepository(data_root, manifest.world_id)
        repository.commit_generation(manifest.item_spec, texture, manifest.history_record)
        shutil.rmtree(transaction.path, ignore_errors=True)
        return manifest.item_spec

    @classmethod
    def abort_prepared(cls, staging_root: Path, request_id: str) -> None:
        transaction = cls(staging_root, request_id)
        shutil.rmtree(transaction.path, ignore_errors=True)

    @classmethod
    def texture_path(cls, staging_root: Path, request_id: str) -> Path:
        transaction = cls(staging_root, request_id)
        path = (transaction.path / "texture.png").resolve()
        if transaction.path not in path.parents:
            raise ValueError("Texture path escaped staging")
        return path
