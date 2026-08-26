import pytest
from test_storage import item_from_draft

from ai_mod_creator.domain.models import RegistryDocument
from ai_mod_creator.generation.duplicates import (
    DuplicateGenerationError,
    reject_duplicate_prompt,
)


def test_exact_normalized_prompt_is_rejected(curry_draft):
    item = item_from_draft(curry_draft)
    registry = RegistryDocument(items={item.id: item})
    with pytest.raises(DuplicateGenerationError, match="カレー"):
        reject_duplicate_prompt("カレーを追加して", registry)


def test_explicit_variant_intent_is_allowed(curry_draft):
    item = item_from_draft(curry_draft)
    registry = RegistryDocument(items={item.id: item})
    reject_duplicate_prompt("別バージョンのカレーを追加して", registry)
