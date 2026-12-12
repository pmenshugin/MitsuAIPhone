import asyncio
import json
import logging
from pathlib import Path
from typing import Any

from aiogram import F, Router
from aiogram.filters import Command, CommandStart
from aiogram.types import (
    BufferedInputFile,
    CallbackQuery,
    InlineKeyboardButton,
    InlineKeyboardMarkup,
    Message,
)

from bot.config import settings
from bot.services.processor import render

router = Router()
log = logging.getLogger(__name__)

BASE_DIR = Path(__file__).resolve().parents[2]
TEMPLATES_DIR = BASE_DIR / "assets" / "templates"
CATALOG_FILE = TEMPLATES_DIR / "catalog.json"

# Per-user in-memory selection; it is cleared after a successful render.
selected_templates: dict[int, str] = {}
pending_admin_templates: dict[int, dict[str, str]] = {}


def _load_catalog() -> dict[str, dict[str, str]]:
    TEMPLATES_DIR.mkdir(parents=True, exist_ok=True)
    if not CATALOG_FILE.exists():
        return {}
    try:
        data = json.loads(CATALOG_FILE.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else {}
    except (OSError, json.JSONDecodeError):
        log.exception("Could not read template catalog")
        return {}


def _save_catalog(catalog: dict[str, dict[str, str]]) -> None:
    TEMPLATES_DIR.mkdir(parents=True, exist_ok=True)
    temp_file = CATALOG_FILE.with_suffix(".tmp")
    temp_file.write_text(
        json.dumps(catalog, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    temp_file.replace(CATALOG_FILE)


def _is_admin(user_id: int) -> bool:
    return user_id in settings.admin_ids


def _template_keyboard(catalog: dict[str, dict[str, str]]) -> InlineKeyboardMarkup:
    rows = []
    for template_id, item in catalog.items():
        rows.append([
            InlineKeyboardButton(
                text=item.get("name", template_id)[:64],
                callback_data=f"template:{template_id}",
            )
        ])
    return InlineKeyboardMarkup(inline_keyboard=rows)


@router.message(CommandStart())
async def start(message: Message) -> None:
    text = (
        "Привет! Я Mitsu — бот для создания видео с заменой лица.\n\n"
        "Нажми /templates, чтобы выбрать видеошаблон, затем отправь свою фотографию.\n"
        "Команда /help показывает все доступные команды."
    )
    await message.answer(text)


@router.message(Command("help"))
async def help_command(message: Message) -> None:
    text = (
        "Как создать видео:\n"
        "1. Отправь /templates и выбери ролик.\n"
        "2. Отправь фотографию лица.\n"
        "3. Дождись обработки — я пришлю готовый MP4.\n\n"
        "Команды администратора:\n"
        "/addtemplate id|Название|Описание — добавить шаблон, затем отправить MP4.\n"
        "/cancel — отменить добавление шаблона."
    )
    await message.answer(text)


@router.message(Command("templates"))
async def list_templates(message: Message) -> None:
    catalog = _load_catalog()
    available = {
        key: value for key, value in catalog.items()
        if (TEMPLATES_DIR / value.get("file", "")).is_file()
    }
    if not available:
        await message.answer("Пока нет доступных видеошаблонов.")
        return
    await message.answer(
        "Выбери видеошаблон:",
        reply_markup=_template_keyboard(available),
    )


@router.callback_query(F.data.startswith("template:"))
async def choose_template(callback: CallbackQuery) -> None:
    template_id = callback.data.split(":", 1)[1]
    catalog = _load_catalog()
    item = catalog.get(template_id)
    if not item or not (TEMPLATES_DIR / item.get("file", "")).is_file():
        await callback.answer("Шаблон больше недоступен.", show_alert=True)
        return
    selected_templates[callback.from_user.id] = template_id
    await callback.answer("Шаблон выбран")
    await callback.message.answer(
        f"Выбран шаблон «{item.get('name', template_id)}». Теперь отправь фотографию лица."
    )


@router.message(Command("addtemplate"))
async def add_template(message: Message) -> None:
    if not _is_admin(message.from_user.id):
        await message.answer("Эта команда доступна только администратору.")
        return
    raw = (message.text or "").partition(" ")[2].strip()
    parts = [part.strip() for part in raw.split("|", 2)]
    if len(parts) != 3 or not all(parts):
        await message.answer(
            "Формат команды:\n/addtemplate id|Название|Описание\n"
            "Затем отправь видео MP4."
        )
        return
    template_id, name, description = parts
    if not template_id.replace("_", "").replace("-", "").isalnum():
        await message.answer("ID может содержать только латинские буквы, цифры, дефис и подчёркивание.")
        return
    pending_admin_templates[message.from_user.id] = {
        "id": template_id,
        "name": name,
        "description": description,
    }
    await message.answer("Теперь отправь видео MP4 для этого шаблона. Отмена: /cancel.")


@router.message(Command("cancel"))
async def cancel(message: Message) -> None:
    pending_admin_templates.pop(message.from_user.id, None)
    selected_templates.pop(message.from_user.id, None)
    await message.answer("Текущее действие отменено.")


@router.message(F.video | F.document)
async def receive_template_video(message: Message) -> None:
    pending = pending_admin_templates.get(message.from_user.id)
    if not pending:
        return
    video = message.video
    if message.document:
        mime = message.document.mime_type or ""
        filename = message.document.file_name or ""
        if mime != "video/mp4" and not filename.lower().endswith(".mp4"):
            await message.answer("Нужен файл MP4. Попробуй ещё раз или отправь /cancel.")
            return
        file_obj = message.document
    else:
        file_obj = video
        filename = video.file_name or "template.mp4"
    max_bytes = settings.max_template_mb * 1024 * 1024
    if file_obj.file_size and file_obj.file_size > max_bytes:
        await message.answer(f"Видео больше лимита {settings.max_template_mb} МБ.")
        return
    TEMPLATES_DIR.mkdir(parents=True, exist_ok=True)
    safe_id = pending["id"]
    destination = TEMPLATES_DIR / f"{safe_id}.mp4"
    try:
        await message.bot.download(file_obj, destination=destination)
        catalog = _load_catalog()
        catalog[safe_id] = {
            "name": pending["name"],
            "description": pending["description"],
            "file": destination.name,
        }
        _save_catalog(catalog)
        pending_admin_templates.pop(message.from_user.id, None)
        await message.answer(f"Шаблон «{pending['name']}» добавлен и доступен пользователям.")
    except Exception:
        log.exception("Failed to save uploaded template")
        await message.answer("Не удалось сохранить видео. Проверь размер файла и попробуй снова.")


@router.message(F.photo)
async def receive_photo(message: Message) -> None:
    user_id = message.from_user.id
    template_id = selected_templates.get(user_id)
    if not template_id:
        await message.answer("Сначала выбери шаблон командой /templates.")
        return

    catalog = _load_catalog()
    item = catalog.get(template_id)
    if not item:
        selected_templates.pop(user_id, None)
        await message.answer("Шаблон не найден. Выбери его заново через /templates.")
        return

    template_path = TEMPLATES_DIR / item.get("file", "")
    if not template_path.is_file():
        await message.answer("Файл шаблона отсутствует на сервере. Сообщи администратору.")
        return

    photo_size = message.photo[-1]
    max_bytes = settings.max_photo_mb * 1024 * 1024
    if photo_size.file_size and photo_size.file_size > max_bytes:
        await message.answer(f"Фотография больше лимита {settings.max_photo_mb} МБ.")
        return

    status = await message.answer("Принял фотографию. Начинаю обработку видео — это может занять несколько минут.")
    try:
        photo_file = await message.bot.get_file(photo_size.file_id)
        photo_bytes = await message.bot.download_file(photo_file.file_path)
        photo_data = photo_bytes.read() if hasattr(photo_bytes, "read") else bytes(photo_bytes)
        result = await render(
            photo=photo_data,
            filename="photo.jpg",
            template_id=template_id,
            template_video=template_path.read_bytes(),
        )
        await message.answer_video(
            BufferedInputFile(result, filename=f"{template_id}.mp4"),
            caption="Готово! Твоё видео 🎬",
        )
        selected_templates.pop(user_id, None)
        await status.delete()
    except Exception as exc:
        log.exception("Video rendering failed")
        await status.edit_text(
            "Не удалось создать видео. Попробуй другое фото или повтори позже.\n"
            f"Подробности: {str(exc)[:500]}"
        )


@router.message()
async def fallback(message: Message) -> None:
    if message.text and message.text.startswith("/"):
        await message.answer("Неизвестная команда. Отправь /help.")
