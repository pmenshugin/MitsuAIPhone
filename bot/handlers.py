import io
import re
from pathlib import Path

from aiogram import Router, F
from aiogram.filters import Command, CommandObject
from aiogram.types import Message, CallbackQuery, BufferedInputFile

from bot.catalog import all_templates, get_template, add_template, template_id_exists
from bot.keyboards import template_keyboard
from bot.config import settings
from bot.services.processor import render

router = Router()
USER_TEMPLATE = {}
PENDING_TEMPLATE = {}


def is_admin(user_id: int) -> bool:
    return user_id in settings.admin_ids


@router.message(Command("start"))
async def start(message: Message):
    await message.answer(
        "Привет! Выбери /templates, затем отправь фото. "
        "Загружай только изображения, на использование которых у тебя есть право "
        "и согласие человека."
    )


@router.message(Command("help"))
async def help_cmd(message: Message):
    text = "Команды: /start — начало, /templates — каталог."
    if is_admin(message.from_user.id):
        text += "\n/addtemplate ID|Название|Описание — добавить MP4-шаблон.\n/cancel — отменить добавление."
    await message.answer(text)


@router.message(Command("templates"))
async def templates(message: Message):
    items = all_templates()
    if not items:
        await message.answer("Шаблоны пока не добавлены. Администратор может добавить их командой /addtemplate.")
        return
    await message.answer("Выбери шаблон:", reply_markup=template_keyboard(items))


@router.message(Command("addtemplate"))
async def add_template_start(message: Message, command: CommandObject):
    if not is_admin(message.from_user.id):
        await message.answer("Эта команда доступна только администратору.")
        return
    args = (command.args or "").split("|", 2)
    if len(args) != 3 or not all(part.strip() for part in args):
        await message.answer("Формат: /addtemplate ID|Название|Описание\nПример: /addtemplate beach2|Отдых на пляже|Летнее видео")
        return
    template_id, title, description = (part.strip() for part in args)
    if not re.fullmatch(r"[a-z0-9_-]{2,40}", template_id):
        await message.answer("ID должен содержать 2–40 символов: латинские буквы, цифры, дефис или подчёркивание.")
        return
    if template_id_exists(template_id):
        await message.answer("Такой ID уже используется.")
        return
    PENDING_TEMPLATE[message.from_user.id] = (template_id, title, description)
    await message.answer("Теперь отправь видео MP4 как видео (не как файл). Для отмены — /cancel.")


@router.message(Command("cancel"))
async def cancel_add_template(message: Message):
    PENDING_TEMPLATE.pop(message.from_user.id, None)
    await message.answer("Добавление отменено.")


@router.message(F.video)
async def receive_template_video(message: Message):
    user_id = message.from_user.id
    if user_id not in PENDING_TEMPLATE:
        return
    if not is_admin(user_id):
        PENDING_TEMPLATE.pop(user_id, None)
        return
    video = message.video
    if video.file_size and video.file_size > settings.max_template_mb * 1024 * 1024:
        await message.answer(f"Видео больше лимита {settings.max_template_mb} МБ. Отправь файл меньшего размера.")
        return
    if video.mime_type and video.mime_type not in ("video/mp4", "application/mp4"):
        await message.answer("Нужен файл MP4.")
        return

    template_id, title, description = PENDING_TEMPLATE[user_id]
    templates_dir = Path("assets/templates")
    templates_dir.mkdir(parents=True, exist_ok=True)
    target = templates_dir / f"{template_id}.mp4"
    temporary = templates_dir / f".{template_id}.upload"
    try:
        telegram_file = await message.bot.get_file(video.file_id)
        buffer = io.BytesIO()
        await message.bot.download_file(telegram_file.file_path, buffer)
        content = buffer.getvalue()
        if len(content) < 12 or content[4:8] != b"ftyp":
            raise ValueError("Файл не похож на MP4. Отправь видео в формате MP4.")
        temporary.write_bytes(content)
        temporary.replace(target)
        add_template(template_id, title, description, str(target))
    except ValueError as exc:
        temporary.unlink(missing_ok=True)
        target.unlink(missing_ok=True)
        await message.answer(str(exc))
        return
    except Exception:
        temporary.unlink(missing_ok=True)
        target.unlink(missing_ok=True)
        await message.answer("Не удалось сохранить шаблон. Проверь место на диске и попробуй ещё раз.")
        return
    finally:
        PENDING_TEMPLATE.pop(user_id, None)

    await message.answer(f"Шаблон «{title}» добавлен и включён. Он появится в /templates.")


@router.callback_query(F.data.startswith("tpl:"))
async def choose_template(callback: CallbackQuery):
    item = get_template(callback.data.split(":", 1)[1])
    if not item:
        await callback.answer("Шаблон недоступен", show_alert=True)
        return
    USER_TEMPLATE[callback.from_user.id] = item["id"]
    await callback.message.answer(f"Выбран шаблон «{item['title']}». Теперь отправь фото.")
    await callback.answer()


@router.message(F.photo)
async def photo(message: Message):
    template_id = USER_TEMPLATE.get(message.from_user.id)
    if not template_id:
        await message.answer("Сначала выбери шаблон командой /templates.")
        return
    template = get_template(template_id)
    if not template:
        USER_TEMPLATE.pop(message.from_user.id, None)
        await message.answer("Этот шаблон больше недоступен. Выбери другой через /templates.")
        return
    file = await message.bot.get_file(message.photo[-1].file_id)
    if file.file_size and file.file_size > settings.max_photo_mb * 1024 * 1024:
        await message.answer("Фото слишком большое.")
        return
    buffer = io.BytesIO()
    await message.bot.download_file(file.file_path, buffer)
    try:
        template_video = Path(template["file"]).read_bytes()
    except OSError:
        await message.answer("Файл выбранного шаблона не найден на сервере.")
        return
    status = await message.answer("Создаю видео…")
    try:
        video = await render(buffer.getvalue(), "photo.jpg", template_id, template_video)
        await message.answer_video(BufferedInputFile(video, filename="result.mp4"), caption="Готово!")
    except Exception as exc:
        error_text = str(exc)
        if "недостаточно кредитов" in error_text.lower():
            await message.answer(error_text[:3500])
        else:
            await message.answer("Не удалось создать видео. Попробуй позже.\nПодробности: " + error_text[:1500])
    finally:
        await status.delete()
