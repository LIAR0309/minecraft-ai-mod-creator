from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic import Field, SecretStr, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

from ai_mod_creator.domain.models import BalanceMode


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="AIMOD_",
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    host: str = "127.0.0.1"
    port: int = Field(default=8765, ge=1024, le=65535)
    data_dir: Path = Path("data")
    staging_dir: Path = Path("staging")
    llm_provider: str = "openai"
    texture_provider: str = "openai"
    llm_model: str = "gpt-5.6-luna"
    image_model: str = "gpt-image-2"
    openai_api_key: SecretStr | None = Field(default=None, validation_alias="OPENAI_API_KEY")
    balance_mode: BalanceMode = BalanceMode.BALANCED
    provider_timeout_seconds: float = Field(default=60.0, ge=5.0, le=300.0)
    texture_timeout_seconds: float = Field(default=120.0, ge=10.0, le=600.0)
    schema_repair_attempts: int = Field(default=1, ge=0, le=2)
    fallback_texture_enabled: bool = False
    duplicate_detection: bool = True

    @field_validator("host")
    @classmethod
    def localhost_only(cls, value: str) -> str:
        if value not in {"127.0.0.1", "localhost", "::1"}:
            raise ValueError("AI MOD Creator binds to localhost only")
        return value


@lru_cache
def get_settings() -> Settings:
    return Settings()
