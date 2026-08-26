import pytest
from pydantic import ValidationError

from ai_mod_creator.domain.models import FoodSpec, GeneratedItemDraft, ItemType


def test_valid_food_draft(curry_draft):
    assert curry_draft.food is not None
    assert curry_draft.food.nutrition == 8


def test_food_requires_food_spec():
    with pytest.raises(ValidationError, match="food is required"):
        GeneratedItemDraft(
            type=ItemType.FOOD,
            display_name="Empty",
            description="Missing its required food behavior.",
            stack_size=16,
            texture_prompt="empty icon",
        )


@pytest.mark.parametrize("nutrition", [-1, 21])
def test_nutrition_range(nutrition):
    with pytest.raises(ValidationError):
        FoodSpec(
            nutrition=nutrition,
            saturation_modifier=0.5,
            eat_duration_ticks=32,
        )


def test_unknown_fields_are_rejected(curry_draft):
    payload = curry_draft.model_dump()
    payload["command"] = "/op @s"
    with pytest.raises(ValidationError):
        GeneratedItemDraft.model_validate(payload)
