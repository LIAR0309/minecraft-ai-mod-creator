from __future__ import annotations

import logging
from collections.abc import Callable
from contextlib import suppress

from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, JSONResponse, Response

from ai_mod_creator import PROTOCOL_VERSION
from ai_mod_creator.api.protocol import CompletedEvent, ErrorEvent, ProgressEvent
from ai_mod_creator.config.settings import Settings, get_settings
from ai_mod_creator.domain.models import GenerationRequest
from ai_mod_creator.generation.pipeline import GenerationPipeline
from ai_mod_creator.providers.base import LLMProvider, TextureProvider
from ai_mod_creator.providers.local_provider import LocalProvider, LocalTextureProvider
from ai_mod_creator.providers.openai_provider import OpenAIProvider, OpenAITextureProvider
from ai_mod_creator.storage.repository import WorldRepository
from ai_mod_creator.storage.transaction import GenerationTransaction
from ai_mod_creator.textures.processor import TextureProcessor
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidator

LOGGER = logging.getLogger("ai_mod_creator")
PipelineFactory = Callable[[], GenerationPipeline]


def create_app(
    settings: Settings | None = None,
    pipeline_factory: PipelineFactory | None = None,
) -> FastAPI:
    current = settings or get_settings()
    factory = pipeline_factory or (lambda: _pipeline(current))
    app = FastAPI(title="AI MOD Creator", version="0.1.0")

    @app.get("/health")
    async def health() -> dict[str, object]:
        needs_openai = (
            current.llm_provider == "openai"
            or current.texture_provider == "openai"
        )
        return {
            "status": "ok",
            "protocol_version": PROTOCOL_VERSION,
            "llm_provider": current.llm_provider,
            "texture_provider": current.texture_provider,
            "configured": current.openai_api_key is not None if needs_openai else False,
        }

    @app.get("/worlds/{world_id}/items")
    async def list_items(world_id: str) -> JSONResponse:
        try:
            repository = WorldRepository(current.data_dir, world_id)
            registry = repository.load_registry()
            return JSONResponse(registry.model_dump(mode="json"))
        except Exception as error:
            return JSONResponse(
                status_code=400,
                content={"code": getattr(error, "code", "INVALID_WORLD"), "message": str(error)},
            )

    @app.get("/worlds/{world_id}/items/{item_id}")
    async def item_info(world_id: str, item_id: str) -> JSONResponse:
        try:
            item = WorldRepository(current.data_dir, world_id).load_registry().items.get(
                item_id
            )
            if item is None:
                return JSONResponse(
                    status_code=404,
                    content={"code": "ITEM_NOT_FOUND", "message": "Generated item was not found"},
                )
            return JSONResponse(item.model_dump(mode="json"))
        except Exception as error:
            return JSONResponse(
                status_code=400,
                content={"code": getattr(error, "code", "INVALID_ITEM"), "message": str(error)},
            )

    @app.delete("/worlds/{world_id}/items/{item_id}")
    async def delete_item(world_id: str, item_id: str) -> JSONResponse:
        try:
            item = WorldRepository(current.data_dir, world_id).delete_with_history(item_id)
            return JSONResponse(
                {"status": "deleted", "generated_item": item.model_dump(mode="json")}
            )
        except Exception as error:
            status = 404 if "does not exist" in str(error) else 400
            return JSONResponse(
                status_code=status,
                content={"code": getattr(error, "code", "DELETE_FAILED"), "message": str(error)},
            )

    @app.post("/worlds/{world_id}/undo")
    async def undo(world_id: str) -> JSONResponse:
        try:
            result, item = WorldRepository(current.data_dir, world_id).undo_last()
            return JSONResponse(
                {"status": result, "generated_item": item.model_dump(mode="json")}
            )
        except Exception as error:
            return JSONResponse(
                status_code=400,
                content={"code": getattr(error, "code", "UNDO_FAILED"), "message": str(error)},
            )

    @app.get(
        "/worlds/{world_id}/assets/textures/item/{item_id}.png",
        response_model=None,
    )
    async def item_texture(world_id: str, item_id: str) -> Response:
        try:
            path = WorldRepository(current.data_dir, world_id).texture_path(item_id)
            if not path.is_file():
                return JSONResponse(
                    status_code=404,
                    content={"code": "ASSET_NOT_FOUND", "message": "Texture asset was not found"},
                )
            return FileResponse(
                path,
                media_type="image/png",
                filename=f"{item_id}.png",
                content_disposition_type="inline",
            )
        except Exception as error:
            return JSONResponse(
                status_code=400,
                content={
                    "code": getattr(error, "code", "INVALID_ASSET"),
                    "message": str(error),
                },
            )

    @app.get("/generations/{request_id}/texture.png", response_model=None)
    async def staged_texture(request_id: str) -> Response:
        try:
            path = GenerationTransaction.texture_path(current.staging_dir, request_id)
            if not path.is_file():
                return JSONResponse(
                    status_code=404,
                    content={
                        "code": "GENERATION_NOT_FOUND",
                        "message": "Prepared generation was not found",
                    },
                )
            return FileResponse(path, media_type="image/png", content_disposition_type="inline")
        except ValueError as error:
            return JSONResponse(
                status_code=400,
                content={"code": "INVALID_REQUEST_ID", "message": str(error)},
            )

    @app.post("/generations/{request_id}/commit")
    async def commit_generation(request_id: str) -> JSONResponse:
        try:
            item = GenerationTransaction.commit_prepared(
                current.staging_dir,
                current.data_dir,
                request_id,
            )
            return JSONResponse(
                {
                    "status": "committed",
                    "generated_item": item.model_dump(mode="json"),
                }
            )
        except FileNotFoundError as error:
            return JSONResponse(
                status_code=404,
                content={"code": "GENERATION_NOT_FOUND", "message": str(error)},
            )
        except Exception as error:
            LOGGER.exception("Could not commit generation: request_id=%s", request_id)
            return JSONResponse(
                status_code=400,
                content={
                    "code": getattr(error, "code", "COMMIT_FAILED"),
                    "message": str(error),
                },
            )

    @app.delete("/generations/{request_id}")
    async def abort_generation(request_id: str) -> JSONResponse:
        try:
            GenerationTransaction.abort_prepared(current.staging_dir, request_id)
            return JSONResponse({"status": "aborted"})
        except ValueError as error:
            return JSONResponse(
                status_code=400,
                content={"code": "INVALID_REQUEST_ID", "message": str(error)},
            )

    @app.websocket("/ws/generate")
    async def generate(websocket: WebSocket) -> None:
        await websocket.accept()
        request_id = "unknown"
        try:
            request = GenerationRequest.model_validate(await websocket.receive_json())
            request_id = request.request_id

            async def progress(stage: str, percent: int, message: str) -> None:
                event = ProgressEvent(
                    request_id=request.request_id,
                    stage=stage,
                    progress=percent,
                    message=message,
                )
                await websocket.send_json(event.model_dump(mode="json"))

            item = await factory().generate(request, progress)
            await websocket.send_json(
                CompletedEvent(
                    request_id=request.request_id,
                    generated_item=item,
                    texture_url=f"/generations/{request.request_id}/texture.png",
                ).model_dump(mode="json")
            )
        except WebSocketDisconnect:
            LOGGER.info("Generation client disconnected: request_id=%s", request_id)
        except Exception as error:
            LOGGER.exception("Generation failed: request_id=%s", request_id)
            event = ErrorEvent(
                request_id=request_id,
                code=getattr(error, "code", type(error).__name__.upper()),
                message=_safe_message(error),
            )
            with suppress(RuntimeError):
                await websocket.send_json(event.model_dump(mode="json"))
        finally:
            with suppress(RuntimeError):
                await websocket.close()

    return app


def _pipeline(settings: Settings) -> GenerationPipeline:
    secret = settings.openai_api_key.get_secret_value() if settings.openai_api_key else None
    if settings.llm_provider == "openai":
        if not secret:
            raise RuntimeError("OPENAI_API_KEY is not configured")
        llm: LLMProvider = OpenAIProvider(
            api_key=secret,
            model=settings.llm_model,
            timeout=settings.provider_timeout_seconds,
            repair_attempts=settings.schema_repair_attempts,
        )
    else:
        llm = LocalProvider()
    if settings.texture_provider == "openai":
        if not secret:
            raise RuntimeError("OPENAI_API_KEY is not configured")
        texture: TextureProvider = OpenAITextureProvider(
            api_key=secret,
            model=settings.image_model,
            timeout=settings.texture_timeout_seconds,
        )
    else:
        texture = LocalTextureProvider()
    return GenerationPipeline(
        llm=llm,
        textures=texture,
        balance=BalanceEngine(settings.balance_mode),
        semantic=SemanticValidator(),
        processor=TextureProcessor(),
        data_root=settings.data_dir,
        staging_root=settings.staging_dir,
        duplicate_detection=settings.duplicate_detection,
    )


def _safe_message(error: Exception) -> str:
    code = getattr(error, "code", "")
    if code == "DUPLICATE_GENERATION":
        return str(error)
    messages = {
        "PROVIDER_AUTHENTICATION_ERROR": (
            "OpenAI APIの認証に失敗しました。API Keyを確認してください。"
        ),
        "PROVIDER_TIMEOUT": "AIサービスが時間内に応答しませんでした。もう一度お試しください。",
        "PROVIDER_RATE_LIMIT": "AIサービスの利用上限に達しました。少し待ってからお試しください。",
        "PROVIDER_UNAVAILABLE": (
            "AIサービスへ接続できませんでした。ネットワークを確認してください。"
        ),
        "SEMANTIC_VALIDATION_FAILED": "生成内容にMinecraftで利用できない効果が含まれています。",
        "UNSUPPORTED_GENERATION_TYPE": "現在この生成タイプは利用できません。",
        "TEXTURE_INVALID": "生成されたテクスチャを安全に変換できませんでした。",
    }
    return messages.get(code, "生成に失敗しました。ログで詳細を確認してください。")
