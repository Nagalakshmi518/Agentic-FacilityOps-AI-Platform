from pathlib import Path
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Configuration loaded from environment variables."""

    app_name: str = "Agentic FacilityOps ML Service"
    app_version: str = "1.0.0"
    ml_service_host: str = "0.0.0.0"
    ml_service_port: int = 8000
    ml_service_api_key: str = ""
    ml_model_dir: Path = Path("./models")
    ml_data_dir: Path = Path("./data")
    log_level: str = "INFO"

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()
