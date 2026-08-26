from types import SimpleNamespace

import httpx
import pytest
from openai import APITimeoutError, AuthenticationError, RateLimitError

from ai_mod_creator.providers.errors import (
    ProviderAuthenticationError,
    ProviderRateLimitError,
    ProviderTimeoutError,
)
from ai_mod_creator.providers.openai_provider import OpenAIProvider


@pytest.mark.asyncio
async def test_missing_structured_output_is_regenerated(curry_draft):
    calls = []

    class FakeResponses:
        async def parse(self, **kwargs):
            calls.append(kwargs)
            parsed = None if len(calls) == 1 else curry_draft
            return SimpleNamespace(output_parsed=parsed, usage=None)

    provider = OpenAIProvider(
        api_key="sk-test", model="test-model", timeout=5, repair_attempts=1
    )
    provider._client = SimpleNamespace(responses=FakeResponses())  # type: ignore[assignment]

    result = await provider.generate_item("カレーを追加して")

    assert result.draft == curry_draft
    assert len(calls) == 2
    assert "previous response" in calls[1]["input"][0]["content"]


@pytest.mark.asyncio
@pytest.mark.parametrize(
    ("source_error", "expected"),
    [
        (
            APITimeoutError(request=httpx.Request("POST", "https://api.openai.com/v1/responses")),
            ProviderTimeoutError,
        ),
        (
            AuthenticationError(
                "bad key",
                response=httpx.Response(
                    401,
                    request=httpx.Request("POST", "https://api.openai.com/v1/responses"),
                ),
                body=None,
            ),
            ProviderAuthenticationError,
        ),
        (
            RateLimitError(
                "rate limited",
                response=httpx.Response(
                    429,
                    request=httpx.Request("POST", "https://api.openai.com/v1/responses"),
                ),
                body=None,
            ),
            ProviderRateLimitError,
        ),
    ],
)
async def test_provider_errors_are_mapped(source_error, expected):
    class FailingResponses:
        async def parse(self, **kwargs):
            raise source_error

    provider = OpenAIProvider(api_key="sk-test", model="test", timeout=5)
    provider._client = SimpleNamespace(responses=FailingResponses())  # type: ignore[assignment]
    with pytest.raises(expected):
        await provider.generate_item("カレー")
