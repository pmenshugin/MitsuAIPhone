import json
from pathlib import Path

def all_templates():
    data = json.loads(Path("templates/catalog.json").read_text(encoding="utf-8"))
    return [item for item in data if item.get("enabled")]

def get_template(template_id):
    return next((x for x in all_templates() if x["id"] == template_id), None)
