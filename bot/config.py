import os
from dataclasses import dataclass
from dotenv import load_dotenv

load_dotenv()


def _admin_ids() -> frozenset[int]:
    raw = os.getenv("ADMIN_IDS", "")
    result = set()
    for value in raw.split(","):
        value = value.strip()
        if value:
            try:
                result.add(int(value))
            except ValueError as exc:
                raise RuntimeError("ADMIN_IDS должен содержать Telegram ID через запятую") from exc
    return frozenset(result)


@dataclass(frozen=True)
class Settings:
    bot_token: str = os.getenv("BOT_TOKEN", "")
    magic_hour_api_key: str = os.getenv("MAGIC_HOUR_API_KEY", "")
    max_photo_mb: int = int(os.getenv("MAX_PHOTO_MB", "15"))
    admin_ids: frozenset[int] = _admin_ids()
    max_template_mb: int = int(os.getenv("MAX_TEMPLATE_MB", "20"))
    max_template_seconds: float = float(os.getenv("MAX_TEMPLATE_SECONDS", "5"))


settings = Settings()
