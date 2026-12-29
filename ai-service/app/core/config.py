from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Typed environment settings for the internal FastAPI AI service."""

    ai_service_token: str = "local_ai_service_dev_token_change_me"
    ai_service_env: str = "dev"
    ai_service_port: int = 8000
    model_version: str = "1.0.0"

    model_config = SettingsConfigDict(
        env_file=(".env", "../.env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()
