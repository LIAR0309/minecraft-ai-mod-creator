from pathlib import Path

from conftest import FakeLLM, FakeTexture
from fastapi.testclient import TestClient

from ai_mod_creator.api.app import create_app
from ai_mod_creator.config.settings import Settings
from ai_mod_creator.generation.pipeline import GenerationPipeline
from ai_mod_creator.textures.processor import TextureProcessor
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidator


def test_health_never_returns_api_key(tmp_path: Path):
    settings = Settings(
        OPENAI_API_KEY="sk-test-do-not-return",
        data_dir=tmp_path / "data",
        staging_dir=tmp_path / "staging",
    )
    with TestClient(create_app(settings)) as client:
        response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["protocol_version"] == 1
    assert "sk-test" not in response.text


def test_health_reports_missing_key_for_either_openai_provider(
    tmp_path: Path, monkeypatch
):
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    settings = Settings(
        _env_file=None,
        OPENAI_API_KEY=None,
        llm_provider="local",
        texture_provider="openai",
        data_dir=tmp_path / "data",
        staging_dir=tmp_path / "staging",
    )
    with TestClient(create_app(settings)) as client:
        response = client.get("/health")
    assert response.json()["configured"] is False


def test_websocket_generation_protocol(tmp_path: Path, curry_draft, png_bytes):
    settings = Settings(
        llm_provider="local",
        texture_provider="local",
        data_dir=tmp_path / "data",
        staging_dir=tmp_path / "staging",
    )

    def pipeline() -> GenerationPipeline:
        return GenerationPipeline(
            llm=FakeLLM(curry_draft),
            textures=FakeTexture(png_bytes),
            balance=BalanceEngine(),
            semantic=SemanticValidator(),
            processor=TextureProcessor(),
            data_root=settings.data_dir,
            staging_root=settings.staging_dir,
        )

    with (
        TestClient(create_app(settings, pipeline)) as client,
        client.websocket_connect("/ws/generate") as socket,
    ):
        socket.send_json(
            {
                "protocol_version": 1,
                "request_id": "request-123456",
                "prompt": "カレーを追加して",
                "world_id": "world_test",
            }
        )
        events = []
        while True:
            event = socket.receive_json()
            events.append(event)
            if event["type"] in {"completed", "error"}:
                break
    assert events[-1]["type"] == "completed"
    assert events[-1]["generated_item"]["display_name"] == "カレー"
    assert all(event["request_id"] == "request-123456" for event in events)

    item_id = events[-1]["generated_item"]["id"]
    with TestClient(create_app(settings, pipeline)) as client:
        staged = client.get(events[-1]["texture_url"])
        commit = client.post("/generations/request-123456/commit")
        asset = client.get(f"/worlds/world_test/assets/textures/item/{item_id}.png")
    assert staged.status_code == 200
    assert commit.status_code == 200
    assert commit.json()["status"] == "committed"
    assert asset.status_code == 200
    assert asset.headers["content-type"] == "image/png"
    assert asset.content.startswith(b"\x89PNG\r\n\x1a\n")


def test_texture_asset_errors_are_structured(tmp_path: Path):
    settings = Settings(
        llm_provider="local",
        texture_provider="local",
        data_dir=tmp_path / "data",
        staging_dir=tmp_path / "staging",
    )
    with TestClient(create_app(settings)) as client:
        missing = client.get("/worlds/world_test/assets/textures/item/missing_item.png")
        unsafe = client.get("/worlds/INVALID/assets/textures/item/valid_item.png")
    assert missing.status_code == 404
    assert missing.json()["code"] == "ASSET_NOT_FOUND"
    assert unsafe.status_code == 400
    assert unsafe.json()["code"] == "STORAGE_ERROR"
