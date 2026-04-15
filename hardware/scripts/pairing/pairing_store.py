#!/usr/bin/env python3
import json
import os
from typing import Any, Optional


def load_json(path: str, default: Any) -> Any:
    if not os.path.exists(path):
        return default

    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def save_json(path: str, data: Any) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp_path = f"{path}.tmp"

    with open(tmp_path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)

    os.replace(tmp_path, path)


def ensure_pairings_db(path: str) -> dict:
    db = load_json(path, None)
    if db is None:
        db = {"devices": []}
        save_json(path, db)
    elif "devices" not in db or not isinstance(db["devices"], list):
        db = {"devices": []}
        save_json(path, db)
    return db


def find_device(db: dict, android_device_id: str) -> Optional[dict]:
    for device in db.get("devices", []):
        if device.get("android_device_id") == android_device_id:
            return device
    return None