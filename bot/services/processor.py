import aiohttp
from bot.config import settings


async def render(photo: bytes, filename: str, template_id: str, template_video: bytes) -> bytes:
    if not settings.video_api_url:
        raise RuntimeError("AI-сервис не настроен: задайте VIDEO_API_URL")
    headers = {"Authorization": f"Bearer {settings.video_api_token}"} if settings.video_api_token else {}
    form = aiohttp.FormData()
    form.add_field("photo", photo, filename=filename, content_type="image/jpeg")
    form.add_field("template_id", template_id)
    form.add_field("template", template_video, filename=f"{template_id}.mp4", content_type="video/mp4")
    timeout = aiohttp.ClientTimeout(total=settings.timeout)
    async with aiohttp.ClientSession(timeout=timeout) as session:
        async with session.post(settings.video_api_url, data=form, headers=headers) as response:
            if response.status >= 400:
                raise RuntimeError(f"AI API HTTP {response.status}: {(await response.text())[:400]}")
            content_type = response.headers.get("Content-Type", "")
            if "video/" not in content_type and "octet-stream" not in content_type:
                raise RuntimeError("AI API должен вернуть MP4 в теле ответа")
            result = await response.read()
            if not result:
                raise RuntimeError("AI API вернул пустой файл")
            return result
