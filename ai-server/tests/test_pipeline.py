from pathlib import Path

import pytest
from conftest import FakeLLM, FakeTexture

from ai_mod_creator.domain.models import GenerationRequest
from ai_mod_creator.generation.pipeline import GenerationPipeline
from ai_mod_creator.storage.repository import WorldRepository
from ai_mod_creator.storage.transaction import GenerationTransaction
from ai_mod_creator.textures.processor import TextureProcessor
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidator


@pytest.mark.asyncio
async def test_curry_vertical_pipeline(tmp_path: Path, curry_draft, png_bytes):
    events = []

    async def progress(stage, percent, message):
        events.append((stage, percent, message))

    pipeline = GenerationPipeline(
        llm=FakeLLM(curry_draft),
        textures=FakeTexture(png_bytes),
        balance=BalanceEngine(),
        semantic=SemanticValidator(),
        processor=TextureProcessor(),
        data_root=tmp_path / "data",
        staging_root=tmp_path / "staging",
    )
    item = await pipeline.generate(
        GenerationRequest(
            request_id="request-123456",
            prompt="  カレーを追加して  ",
            world_id="world_test",
        ),
        progress,
    )
    assert item.id.startswith("curry_")
    assert item.food.nutrition == 8
    assert item.effects[0].effect_id == "minecraft:speed"
    assert [event[0] for event in events] == [
        "interpreting",
        "validating",
        "generating_texture",
        "staging",
        "ready_for_reload",
    ]
    repository = WorldRepository(tmp_path / "data", "world_test")
    assert item.id not in repository.load_registry().items
    GenerationTransaction.commit_prepared(
        tmp_path / "staging", tmp_path / "data", "request-123456"
    )
    assert repository.load_registry().items[item.id] == item
    history = repository.load_history()
    assert history.records[-1].success is True


@pytest.mark.asyncio
async def test_disconnect_before_reload_aborts_prepared_generation(
    tmp_path: Path, curry_draft, png_bytes
):
    async def disconnected(stage, percent, message):
        if stage == "ready_for_reload":
            raise RuntimeError("client disconnected")

    pipeline = GenerationPipeline(
        llm=FakeLLM(curry_draft),
        textures=FakeTexture(png_bytes),
        balance=BalanceEngine(),
        semantic=SemanticValidator(),
        processor=TextureProcessor(),
        data_root=tmp_path / "data",
        staging_root=tmp_path / "staging",
    )
    with pytest.raises(RuntimeError, match="client disconnected"):
        await pipeline.generate(
            GenerationRequest(
                request_id="request-cancelled",
                prompt="カレーを追加して",
                world_id="world_test",
            ),
            disconnected,
        )
    assert not (tmp_path / "staging" / "request-cancelled").exists()
    repository = WorldRepository(tmp_path / "data", "world_test")
    assert not repository.load_registry().items
    assert repository.load_history().records[-1].success is False
