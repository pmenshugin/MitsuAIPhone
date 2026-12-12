import json
import re
from pathlib import Path

CATALOG_PATH = Path("templates/catalog.json")
ID_PATTERN = re.compile(r"^[a-z0-9_-]{2,40}$")


def _catalog():
    return json.loads(CATALOG_PATH.read_text(encoding="utf-8"))


def all_templates():
    return [item for item in _catalog() if item.get("enabled")]


def get_template(template_id):
    return next((x for x in all_templates() if x["id"] == template_id), None)


def template_id_exists(template_id: str) -> bool:
    return any(item["id"] == template_id for item in _catalog())


def add_template(template_id: str, title: str, description: str, filename: str):
    if not ID_PATTERN.fullmatch(template_id):
        raise ValueError("ID: только латинские буквы, цифры, дефис и подчёркивание (2–40 символов)")
    data = _catalog()
    if any(item["id"] == template_id for item in data):
        raise ValueError("Шаблон с таким ID уже существует")
    data.append({
        "id": template_id,
        "title": title[:64],
        "description": description[:160],
        "file": filename,
        "enabled": True,
    })
    temporary = CATALOG_PATH.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(CATALOG_PATH)
