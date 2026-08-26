from ai_mod_creator.providers.base import ProviderResult
from ai_mod_creator.providers.errors import ProviderError


class LocalProvider:
    name = "local"
    model = "unconfigured"

    async def generate_item(self, prompt: str) -> ProviderResult:
        raise ProviderError("Local LLM provider is selected but no local adapter is configured")


class LocalTextureProvider:
    name = "local"
    model = "unconfigured"

    async def generate_texture(self, prompt: str) -> bytes:
        raise ProviderError("Local texture provider is selected but no local adapter is configured")
