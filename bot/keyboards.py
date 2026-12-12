from aiogram.types import InlineKeyboardMarkup, InlineKeyboardButton

def template_keyboard(items):
    return InlineKeyboardMarkup(inline_keyboard=[
        [InlineKeyboardButton(text=x["title"], callback_data=f"tpl:{x['id']}")]
        for x in items
    ])
