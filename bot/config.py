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
    video_api_url: str = os.getenv("VIDEO_API_URL", "")
    video_api_token: str = os.getenv("VIDEO_API_TOKEN", "")
    timeout: int = int(os.getenv("VIDEO_API_TIMEOUT", "180"))
    max_photo_mb: int = int(os.getenv("MAX_PHOTO_MB", "15"))
    admin_ids: frozenset[int] = _admin_ids()
    max_template_mb: int = int(os.getenv("MAX_TEMPLATE_MB", "20"))


settings = Settings()
