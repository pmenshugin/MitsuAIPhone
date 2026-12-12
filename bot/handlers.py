import io
from aiogram import Router, F
from aiogram.filters import Command
from aiogram.types import Message, CallbackQuery, BufferedInputFile
from bot.catalog import all_templates, get_template
from bot.keyboards import template_keyboard
from bot.config import settings
from bot.services.processor import render

router = Router()
USER_TEMPLATE = {}

@router.message(Command("start"))
async def start(message: Message):
    await message.answer("Привет! Выбери /templates, затем отправь фото. Загружай только изображения, на использование которых у тебя есть право и согласие человека.")

@router.message(Command("help"))
async def help_cmd(message: Message):
    await message.answer("Команды: /start — начало, /templates — каталог.")

@router.message(Command("templates"))
async def templates(message: Message):
    items = all_templates()
    if not items:
        await message.answer("Шаблоны пока не добавлены. Администратор должен загрузить MP4 и включить их в catalog.json.")
        return
    await message.answer("Выбери шаблон:", reply_markup=template_keyboard(items))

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
    file = await message.bot.get_file(message.photo[-1].file_id)
    if file.file_size and file.file_size > settings.max_photo_mb * 1024 * 1024:
        await message.answer("Фото слишком большое.")
        return
    buffer = io.BytesIO()
    await message.bot.download_file(file.file_path, buffer)
    status = await message.answer("Создаю видео…")
    try:
        video = await render(buffer.getvalue(), "photo.jpg", template_id)
        await message.answer_video(BufferedInputFile(video, filename="result.mp4"), caption="Готово!")
    except Exception as exc:
        await message.answer(f"Не удалось создать видео: {exc}")
    finally:
        await status.delete()
