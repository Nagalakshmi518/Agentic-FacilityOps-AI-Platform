from fastapi import Header, HTTPException, status

from app.core.config import settings


def verify_service_key(x_service_key: str | None = Header(default=None)) -> None:
    """Verify internal API key if configured via ML_SERVICE_API_KEY env var."""
    configured_key = settings.ml_service_api_key.strip()
    if not configured_key:
        # When ML_SERVICE_API_KEY is unset in isolated unit tests, allow local calls.
        return
    if x_service_key != configured_key:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing X-Service-Key header.",
        )
