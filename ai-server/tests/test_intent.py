import pytest

from ai_mod_creator.generation.intent import (
    UnsupportedGenerationType,
    reject_unsupported_intent,
)


@pytest.mark.parametrize(
    ("prompt", "expected_type"),
    [
        ("空飛ぶペンギンを追加して", "mob"),
        ("未来風の発光ブロックを作って", "block"),
        ("炎の剣を追加して", "weapon"),
        ("氷のディメンションを作って", "dimension"),
    ],
)
def test_unsupported_intent_is_explicit(prompt: str, expected_type: str):
    with pytest.raises(UnsupportedGenerationType) as captured:
        reject_unsupported_intent(prompt)
    assert captured.value.generation_type == expected_type


def test_supported_food_intent_is_allowed():
    reject_unsupported_intent("食べると速くなる青いリンゴを追加して")

