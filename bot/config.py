import os
from dataclasses import dataclass
from dotenv import load_dotenv
load_dotenv()

@dataclass(frozen=True)
class Settings:
    bot_token: str = os.getenv("BOT_TOKEN", "")
    video_api_url: str = os.getenv("VIDEO_API_URL", "")
    video_api_token: str = os.getenv("VIDEO_API_TOKEN", "")
    timeout: int = int(os.getenv("VIDEO_API_TIMEOUT", "180"))
    max_photo_mb: int = int(os.getenv("MAX_PHOTO_MB", "15"))

settings = Settings()
