import logging
import sys

from app.core.config import settings


def configure_logging() -> logging.Logger:
    """Configure structured console logging for the ML service."""
    logging.basicConfig(
        level=getattr(logging, settings.log_level.upper(), logging.INFO),
        format="%(asctime)s | %(levelname)s | %(name)s | %(message)s",
        stream=sys.stdout,
        force=True,
    )
    return logging.getLogger("facilityops.ml")


logger = configure_logging()
