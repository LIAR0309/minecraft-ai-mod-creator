from __future__ import annotations

from collections.abc import Awaitable, Callable
from contextlib import suppress
from datetime import UTC, datetime
from pathlib import Path
from uuid import uuid4

from ai_mod_creator.domain.models import (
    GeneratedItemSpec,
    GenerationRecord,
    GenerationRequest,
    GenerationUsage,
    ItemMetadata,
    TextureSpec,
)
from ai_mod_creator.generation.duplicates import reject_duplicate_prompt
from ai_mod_creator.generation.ids import create_generated_id, normalize_prompt
from ai_mod_creator.generation.intent import reject_unsupported_intent
from ai_mod_creator.providers.base import LLMProvider, ProviderResult, TextureProvider
from ai_mod_creator.storage.repository import WorldRepository
from ai_mod_creator.storage.transaction import GenerationTransaction
from ai_mod_creator.textures.processor import TextureProcessor
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidator

ProgressCallback = Callable[[str, int, str], Awaitable[None]]


class GenerationPipeline:
    def __init__(
        self,
        *,
        llm: LLMProvider,
        textures: TextureProvider,
        balance: BalanceEngine,
        semantic: SemanticValidator,
        processor: TextureProcessor,
        data_root: Path,
        staging_root: Path,
        duplicate_detection: bool = True,
    ) -> None:
        self.llm = llm
        self.textures = textures
        self.balance = balance
        self.semantic = semantic
        self.processor = processor
        self.data_root = data_root
        self.staging_root = staging_root
        self.duplicate_detection = duplicate_detection

    async def generate(
        self, request: GenerationRequest, progress: ProgressCallback
    ) -> GeneratedItemSpec:
        normalized = normalize_prompt(request.prompt)
        repository = WorldRepository(self.data_root, request.world_id)
        result = None
        item = None
        prepared = False
        try:
            await progress("interpreting", 10, "要求を解析しています...")
            reject_unsupported_intent(normalized)
            if self.duplicate_detection:
                reject_duplicate_prompt(normalized, repository.load_registry())
            result = await self.llm.generate_item(normalized)
            await progress("validating", 35, "アイテムを検証しています...")
            draft = self.semantic.validate(self.balance.apply(result.draft))
            generated_id = create_generated_id(draft.display_name)
            item = GeneratedItemSpec(
                id=generated_id,
                type=draft.type,
                display_name=draft.display_name,
                description=draft.description,
                rarity=draft.rarity,
                stack_size=draft.stack_size,
                tags=draft.tags,
                food=draft.food,
                effects=draft.effects,
                texture=TextureSpec(
                    prompt=draft.texture_prompt,
                    asset_id=generated_id,
                ),
                metadata=ItemMetadata(
                    original_prompt=request.prompt,
                    normalized_prompt=normalized,
                ),
            )
            await progress("generating_texture", 60, "テクスチャを生成しています...")
            source_texture = await self.textures.generate_texture(item.texture.prompt)
            texture = self.processor.process(source_texture)
            await progress("staging", 80, "生成物を保存しています...")
            with GenerationTransaction(self.staging_root, request.request_id) as transaction:
                transaction.stage(
                    item,
                    texture,
                    world_id=request.world_id,
                    record=self._record(request, normalized, result, item=item, success=True),
                )
                transaction.mark_prepared()
                prepared = True
            await progress("ready_for_reload", 95, "Minecraftへ反映する準備ができました...")
            return item
        except Exception as error:
            if prepared:
                GenerationTransaction.abort_prepared(
                    self.staging_root, request.request_id
                )
            provider = result.provider if result else self.llm.name
            model = result.model if result else self.llm.model
            with suppress(Exception):
                repository.append_history(
                    GenerationRecord(
                        generation_id=str(uuid4()),
                        generated_item_id=item.id if item else None,
                        original_prompt=request.prompt,
                        normalized_prompt=normalized,
                        timestamp=datetime.now(UTC),
                        item_spec=item,
                        provider=provider,
                        model=model,
                        usage=result.usage if result else GenerationUsage(),
                        success=False,
                        error_code=getattr(error, "code", type(error).__name__.upper()),
                    )
                )
            raise

    @staticmethod
    def _record(
        request: GenerationRequest,
        normalized: str,
        result: ProviderResult,
        *,
        item: GeneratedItemSpec,
        success: bool,
    ) -> GenerationRecord:
        return GenerationRecord(
            generation_id=str(uuid4()),
            generated_item_id=item.id,
            original_prompt=request.prompt,
            normalized_prompt=normalized,
            timestamp=datetime.now(UTC),
            item_spec=item,
            provider=result.provider,
            model=result.model,
            usage=result.usage,
            success=success,
        )
