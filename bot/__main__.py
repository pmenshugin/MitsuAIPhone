import asyncio
from aiogram import Bot, Dispatcher
from bot.config import settings
from bot.handlers import router

async def main():
    if not settings.bot_token:
        raise RuntimeError("Укажите BOT_TOKEN в .env")
    bot = Bot(settings.bot_token)
    dp = Dispatcher()
    dp.include_router(router)
    await dp.start_polling(bot)

if __name__ == "__main__":
    asyncio.run(main())
