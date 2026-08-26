import pytest

from ai_mod_creator.domain.models import BalanceMode, Rarity
from ai_mod_creator.validation.balance import BalanceEngine
from ai_mod_creator.validation.semantic import SemanticValidationError, SemanticValidator


def test_balanced_mode_clamps_common_food(curry_draft):
    excessive = curry_draft.model_copy(deep=True)
    excessive.rarity = Rarity.COMMON
    excessive.food.nutrition = 20
    excessive.effects[0].duration_ticks = 5_000
    excessive.effects[0].amplifier = 4
    result = BalanceEngine(BalanceMode.BALANCED).apply(excessive)
    assert result.food.nutrition == 8
    assert result.effects[0].duration_ticks == 200
    assert result.effects[0].amplifier == 0


def test_unknown_effect_is_rejected(curry_draft):
    invalid = curry_draft.model_copy(deep=True)
    invalid.effects[0].effect_id = "minecraft:not_real"
    with pytest.raises(SemanticValidationError, match="not_real"):
        SemanticValidator().validate(invalid)

