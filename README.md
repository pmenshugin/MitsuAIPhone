# AI Video Telegram Bot

Telegram-бот для выбора видеошаблонов и отправки фотографии во внешний AI-видеосервис.

## Запуск
1. Создайте бота через @BotFather.
2. Скопируйте .env.example в .env и задайте BOT_TOKEN.
3. Укажите VIDEO_API_URL и VIDEO_API_TOKEN сервиса, который принимает multipart/form-data (photo, template_id) и возвращает MP4.
4. Запустите: docker compose up --build -d.

Это интеграционный каркас, а не встроенная модель face-swap. Для генерации нужен внешний AI API.
Шаблоны добавляются в assets/templates и включаются в templates/catalog.json. Используйте только видео с разрешёнными правами и фото людей, на обработку которых есть согласие.
