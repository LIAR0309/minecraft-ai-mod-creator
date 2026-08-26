from __future__ import annotations

import json
import re
import shutil
from datetime import UTC, datetime
from pathlib import Path
from typing import TypeVar

from pydantic import ValidationError

from ai_mod_creator.domain.models import (
    GeneratedItemSpec,
    GenerationRecord,
    GenerationUsage,
    HistoryAction,
    HistoryDocument,
    RegistryDocument,
)
from ai_mod_creator.storage.atomic import atomic_write_json
from ai_mod_creator.storage.migrations import migrate_document


class StorageError(RuntimeError):
    code = "STORAGE_ERROR"


class UnsupportedSchemaVersion(StorageError):
    code = "UNSUPPORTED_SCHEMA_VERSION"


Document = TypeVar("Document", RegistryDocument, HistoryDocument)


class WorldRepository:
    def __init__(self, data_root: Path, world_id: str) -> None:
        if re.fullmatch(r"[a-z][a-z0-9_]{1,47}", world_id) is None:
            raise StorageError("World ID must be a safe lowercase ASCII identifier")
        self.root = (data_root / world_id).resolve()
        expected_root = data_root.resolve()
        if expected_root not in self.root.parents:
            raise StorageError("World path escaped the data root")
        self.registry_path = self.root / "registry.json"
        self.history_path = self.root / "history.json"
        self.assets_path = self.root / "assets" / "textures" / "item"
        self.backups_path = self.root / "backups"

    def texture_path(self, item_id: str) -> Path:
        if re.fullmatch(r"[a-z][a-z0-9_]{1,47}", item_id) is None:
            raise StorageError("Item ID must be a safe lowercase ASCII identifier")
        path = (self.assets_path / f"{item_id}.png").resolve()
        if self.assets_path.resolve() not in path.parents:
            raise StorageError("Texture path escaped the world asset root")
        return path

    def load_registry(self) -> RegistryDocument:
        return self._load(self.registry_path, RegistryDocument(), RegistryDocument)

    def load_history(self) -> HistoryDocument:
        return self._load(self.history_path, HistoryDocument(), HistoryDocument)

    def commit_item(self, item: GeneratedItemSpec, texture: bytes) -> None:
        registry = self.load_registry()
        if item.id in registry.items:
            raise StorageError(f"Generated item already exists: {item.id}")
        registry.items[item.id] = item
        self._backup(self.registry_path)
        atomic_write_json(self.registry_path, registry.model_dump(mode="json"))
        from ai_mod_creator.storage.atomic import atomic_write_bytes

        atomic_write_bytes(self.texture_path(item.id), texture)

    def commit_generation(
        self,
        item: GeneratedItemSpec,
        texture: bytes,
        record: GenerationRecord,
    ) -> None:
        registry = self.load_registry()
        history = self.load_history()
        if item.id in registry.items:
            raise StorageError(f"Generated item already exists: {item.id}")
        registry.items[item.id] = item
        history.records.append(record)

        self._commit_documents_and_texture(registry, history, item.id, texture)

    def append_history(self, record: GenerationRecord) -> None:
        history = self.load_history()
        history.records.append(record)
        self._backup(self.history_path)
        atomic_write_json(self.history_path, history.model_dump(mode="json"))

    def delete_item(self, item_id: str) -> GeneratedItemSpec:
        registry = self.load_registry()
        item = registry.items.pop(item_id, None)
        if item is None:
            raise StorageError(f"Generated item does not exist: {item_id}")
        self._backup(self.registry_path)
        atomic_write_json(self.registry_path, registry.model_dump(mode="json"))
        self.texture_path(item_id).unlink(missing_ok=True)
        return item

    def delete_with_history(self, item_id: str) -> GeneratedItemSpec:
        registry = self.load_registry()
        history = self.load_history()
        item = registry.items.pop(item_id, None)
        if item is None:
            raise StorageError(f"Generated item does not exist: {item_id}")
        texture_path = self.texture_path(item_id)
        if not texture_path.is_file():
            raise StorageError(f"Texture for generated item does not exist: {item_id}")
        generation_id = f"delete-{datetime.now(UTC).strftime('%Y%m%dT%H%M%S%fZ')}"
        backup_name = f"deleted-{generation_id}-{item_id}.png"
        texture = texture_path.read_bytes()
        history.records.append(
            GenerationRecord(
                generation_id=generation_id,
                generated_item_id=item_id,
                original_prompt=f"/aic delete {item_id}",
                normalized_prompt=f"/aic delete {item_id}",
                timestamp=datetime.now(UTC),
                item_spec=item,
                provider="system",
                model="management-v1",
                usage=GenerationUsage(),
                success=True,
                action=HistoryAction.DELETE,
                texture_backup=backup_name,
            )
        )
        self.backups_path.mkdir(parents=True, exist_ok=True)
        from ai_mod_creator.storage.atomic import atomic_write_bytes

        atomic_write_bytes(self.backups_path / backup_name, texture)
        self._commit_documents_and_texture(registry, history, item.id, None)
        return item

    def undo_last(self) -> tuple[str, GeneratedItemSpec]:
        registry = self.load_registry()
        history = self.load_history()
        already_undone = {
            record.undo_of
            for record in history.records
            if record.action is HistoryAction.UNDO and record.undo_of is not None
        }
        target = next(
            (
                record
                for record in reversed(history.records)
                if record.success
                and record.action in {HistoryAction.GENERATE, HistoryAction.DELETE}
                and record.generation_id not in already_undone
            ),
            None,
        )
        if target is None or target.item_spec is None or target.generated_item_id is None:
            raise StorageError("There is no generation or deletion to undo")

        item = target.item_spec
        if target.action is HistoryAction.GENERATE:
            if registry.items.pop(item.id, None) is None:
                raise StorageError("The generated item is already absent")
            restored_texture = None
            result = "removed"
        else:
            if item.id in registry.items:
                raise StorageError("The deleted item is already present")
            if target.texture_backup is None:
                raise StorageError("Deleted texture backup is unavailable")
            backup = (self.backups_path / target.texture_backup).resolve()
            if self.backups_path.resolve() not in backup.parents or not backup.is_file():
                raise StorageError("Deleted texture backup is unavailable")
            registry.items[item.id] = item
            restored_texture = backup.read_bytes()
            result = "restored"

        history.records.append(
            GenerationRecord(
                generation_id=f"undo-{datetime.now(UTC).strftime('%Y%m%dT%H%M%S%fZ')}",
                generated_item_id=item.id,
                original_prompt="/aic undo",
                normalized_prompt="/aic undo",
                timestamp=datetime.now(UTC),
                item_spec=item,
                provider="system",
                model="management-v1",
                usage=GenerationUsage(),
                success=True,
                action=HistoryAction.UNDO,
                undo_of=target.generation_id,
            )
        )
        self._commit_documents_and_texture(
            registry, history, item.id, restored_texture
        )
        return result, item

    def _commit_documents_and_texture(
        self,
        registry: RegistryDocument,
        history: HistoryDocument,
        item_id: str,
        texture: bytes | None,
    ) -> None:
        from ai_mod_creator.storage.atomic import atomic_write_bytes

        paths = (self.registry_path, self.history_path, self.texture_path(item_id))
        previous = {path: path.read_bytes() if path.exists() else None for path in paths}
        try:
            self._backup(self.registry_path)
            self._backup(self.history_path)
            atomic_write_json(self.registry_path, registry.model_dump(mode="json"))
            atomic_write_json(self.history_path, history.model_dump(mode="json"))
            if texture is None:
                self.texture_path(item_id).unlink(missing_ok=True)
            else:
                atomic_write_bytes(self.texture_path(item_id), texture)
        except Exception:
            for path, contents in previous.items():
                if contents is None:
                    path.unlink(missing_ok=True)
                else:
                    atomic_write_bytes(path, contents)
            raise

    def _load(
        self, path: Path, default: Document, model: type[Document]
    ) -> Document:
        if not path.exists():
            return default
        try:
            raw = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as error:
            raise StorageError(f"Could not read {path.name}") from error
        raw, migrated = migrate_document(raw)
        if raw.get("schema_version") != 1:
            raise UnsupportedSchemaVersion(f"Unsupported schema version in {path.name}")
        try:
            document = model.model_validate(raw)
        except ValidationError as error:
            raise StorageError(f"Invalid data in {path.name}") from error
        if migrated:
            self._backup(path)
            atomic_write_json(path, document.model_dump(mode="json"))
        return document

    def _backup(self, path: Path) -> None:
        if not path.exists():
            return
        self.backups_path.mkdir(parents=True, exist_ok=True)
        timestamp = datetime.now(UTC).strftime("%Y%m%dT%H%M%S%fZ")
        shutil.copy2(path, self.backups_path / f"{path.stem}-{timestamp}{path.suffix}")
