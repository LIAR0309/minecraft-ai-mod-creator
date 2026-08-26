import json
from pathlib import Path

import pytest

import ai_mod_creator.storage.repository as repository_module
from ai_mod_creator.domain.models import (
    GeneratedItemSpec,
    ItemMetadata,
    TextureSpec,
)
from ai_mod_creator.storage.repository import (
    StorageError,
    UnsupportedSchemaVersion,
    WorldRepository,
)


def item_from_draft(curry_draft) -> GeneratedItemSpec:
    return GeneratedItemSpec(
        id="curry_a41e67",
        type=curry_draft.type,
        display_name=curry_draft.display_name,
        description=curry_draft.description,
        rarity=curry_draft.rarity,
        stack_size=curry_draft.stack_size,
        tags=curry_draft.tags,
        food=curry_draft.food,
        effects=curry_draft.effects,
        texture=TextureSpec(prompt=curry_draft.texture_prompt, asset_id="curry_a41e67"),
        metadata=ItemMetadata(
            original_prompt="カレーを追加して", normalized_prompt="カレーを追加して"
        ),
    )


def test_registry_persists_atomically(tmp_path: Path, curry_draft, png_bytes):
    repository = WorldRepository(tmp_path, "world_test")
    item = item_from_draft(curry_draft)
    repository.commit_item(item, png_bytes)
    loaded = repository.load_registry()
    assert loaded.items[item.id] == item
    assert (repository.assets_path / f"{item.id}.png").read_bytes() == png_bytes
    assert not list(repository.root.rglob(".*.tmp"))


def test_delete_then_undo_restores_item_and_texture(tmp_path: Path, curry_draft, png_bytes):
    repository = WorldRepository(tmp_path, "world_test")
    item = item_from_draft(curry_draft)
    repository.commit_item(item, png_bytes)

    deleted = repository.delete_with_history(item.id)
    assert deleted == item
    assert item.id not in repository.load_registry().items
    assert not repository.texture_path(item.id).exists()

    action, restored = repository.undo_last()
    assert action == "restored"
    assert restored == item
    assert repository.load_registry().items[item.id] == item
    assert repository.texture_path(item.id).read_bytes() == png_bytes


def test_delete_rolls_back_all_formal_files_on_write_failure(
    tmp_path: Path, curry_draft, png_bytes, monkeypatch
):
    repository = WorldRepository(tmp_path, "world_test")
    item = item_from_draft(curry_draft)
    repository.commit_item(item, png_bytes)
    original_write = repository_module.atomic_write_json

    def fail_history(path, value):
        if path == repository.history_path:
            raise OSError("simulated history write failure")
        original_write(path, value)

    monkeypatch.setattr(repository_module, "atomic_write_json", fail_history)
    with pytest.raises(OSError, match="simulated"):
        repository.delete_with_history(item.id)

    assert repository.load_registry().items[item.id] == item
    assert repository.texture_path(item.id).read_bytes() == png_bytes


def test_unknown_future_schema_is_not_loaded(tmp_path: Path):
    repository = WorldRepository(tmp_path, "world_test")
    repository.root.mkdir(parents=True)
    repository.registry_path.write_text(
        json.dumps({"schema_version": 999, "items": {}}), encoding="utf-8"
    )
    with pytest.raises(UnsupportedSchemaVersion):
        repository.load_registry()


def test_implicit_v0_registry_is_migrated_and_backed_up(tmp_path: Path):
    repository = WorldRepository(tmp_path, "world_test")
    repository.root.mkdir(parents=True)
    repository.registry_path.write_text('{"items": {}}', encoding="utf-8")

    loaded = repository.load_registry()

    assert loaded.schema_version == 1
    assert json.loads(repository.registry_path.read_text(encoding="utf-8"))[
        "schema_version"
    ] == 1
    assert list(repository.backups_path.glob("registry-*.json"))


@pytest.mark.parametrize("world_id", ["../escape", "a/b", "..\\escape"])
def test_world_id_path_traversal_is_rejected(tmp_path: Path, world_id: str):
    with pytest.raises(StorageError):
        WorldRepository(tmp_path, world_id)
