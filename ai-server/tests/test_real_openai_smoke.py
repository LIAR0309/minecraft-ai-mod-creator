import os

import pytest

from ai_mod_creator.providers.openai_provider import OpenAIProvider


@pytest.mark.openai_smoke
@pytest.mark.asyncio
async def test_real_openai_structured_output_smoke():
    if os.getenv("AIMOD_RUN_OPENAI_SMOKE") != "1":
        pytest.skip("Set AIMOD_RUN_OPENAI_SMOKE=1 to authorize a paid smoke request")
    api_key = os.getenv("OPENAI_API_KEY")
    if not api_key:
        pytest.skip("OPENAI_API_KEY is not set")
    provider = OpenAIProvider(
        api_key=api_key,
        model=os.getenv("AIMOD_LLM_MODEL", "gpt-5.6-luna"),
        timeout=60,
        repair_attempts=1,
    )
    result = await provider.generate_item("普通の焼きりんごを作って")
    assert result.draft.display_name
    assert result.provider == "openai"
