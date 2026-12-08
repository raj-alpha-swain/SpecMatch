"""Typed settings loaded from environment variables (and ml-service/.env in local dev)."""

from functools import lru_cache
from pathlib import Path
from typing import Annotated

from pydantic import field_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "specmatch-ml-service"
    environment: str = "local"
    log_level: str = "INFO"
    model_dir: Path = Path("models")
    # NoDecode: read "group_classifier,standard_ranker" as CSV instead of expecting JSON.
    required_models: Annotated[list[str], NoDecode] = []

    @field_validator("required_models", mode="before")
    @classmethod
    def split_csv(cls, value: object) -> object:
        if isinstance(value, str):
            return [item.strip() for item in value.split(",") if item.strip()]
        return value


@lru_cache
def get_settings() -> Settings:
    return Settings()
