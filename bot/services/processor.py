import asyncio
import os
import tempfile
from pathlib import Path

from magic_hour import Client
from mutagen.mp4 import MP4

from bot.config import settings


def _render_sync(photo: bytes, filename: str, template_id: str, template_video: bytes) -> bytes:
    if not settings.magic_hour_api_key:
        raise RuntimeError("Не задан MAGIC_HOUR_API_KEY в настройках сервера.")

    suffix = Path(filename).suffix.lower()
    if suffix not in {".jpg", ".jpeg", ".png", ".webp"}:
        suffix = ".jpg"

    with tempfile.TemporaryDirectory(prefix="mitsu-face-swap-") as workdir:
        work = Path(workdir)
        photo_path = work / f"source{suffix}"
        video_path = work / f"{template_id}.mp4"
        output_dir = work / "output"
        output_dir.mkdir()

        photo_path.write_bytes(photo)
        video_path.write_bytes(template_video)

        # Magic Hour requires end_seconds; read the actual MP4 duration so
        # short templates are not accidentally requested beyond their length.
        try:
            duration = float(MP4(str(video_path)).info.length)
        except Exception as exc:
            raise RuntimeError("Не удалось определить длительность MP4-шаблона. Проверь, что файл корректный.") from exc
        if duration <= 0:
            raise RuntimeError("У MP4-шаблона некорректная длительность.")
        if duration > settings.max_template_seconds:
            raise RuntimeError(
                f"Шаблон длится {duration:.1f} сек. Для защиты от больших расходов "
                f"Mitsu обрабатывает ролики не длиннее {settings.max_template_seconds} сек. "
                "Обрежь видео и добавь его как новый шаблон."
            )

        client = Client(token=settings.magic_hour_api_key)
        try:
            result = client.v1.face_swap.generate(
                assets={
                    "image_file_path": str(photo_path),
                    "video_file_path": str(video_path),
                    "video_source": "file",
                    "face_swap_mode": "all-faces",
                },
                start_seconds=0,
                end_seconds=duration,
                name=f"Mitsu - {template_id}",
                wait_for_completion=True,
                download_outputs=True,
                download_directory=str(output_dir),
            )
        except Exception as exc:
            error_text = str(exc)
            if "insufficient_credits" in error_text.lower() or "status_code: 402" in error_text.lower() or "402" in error_text:
                raise RuntimeError(
                    "В Magic Hour недостаточно кредитов для этого видео. "
                    "Сократи длительность шаблона или пополни баланс Magic Hour. "
                    f"Ответ сервиса: {error_text}"
                ) from exc
            raise

        if result.status != "complete":
            error = getattr(result, "error", None)
            message = getattr(error, "message", None) if error else None
            raise RuntimeError(message or f"Magic Hour завершил задачу со статусом: {result.status}")

        paths = getattr(result, "downloaded_paths", None) or []
        if isinstance(paths, (str, Path)):
            paths = [paths]
        for output_path in paths:
            candidate = Path(output_path)
            if candidate.is_file():
                data = candidate.read_bytes()
                if data:
                    return data

        # SDK downloads can return paths relative to the download directory.
        for candidate in output_dir.rglob("*"):
            if candidate.is_file() and candidate.suffix.lower() == ".mp4":
                data = candidate.read_bytes()
                if data:
                    return data

        raise RuntimeError("Magic Hour завершил обработку, но готовый MP4 не найден.")


async def render(photo: bytes, filename: str, template_id: str, template_video: bytes) -> bytes:
    return await asyncio.to_thread(_render_sync, photo, filename, template_id, template_video)
