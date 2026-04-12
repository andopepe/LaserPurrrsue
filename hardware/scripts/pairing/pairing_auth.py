#!/usr/bin/env python3
from datetime import datetime, timezone


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def parse_iso(s: str) -> datetime:
    return datetime.fromisoformat(s.replace("Z", "+00:00"))


def pairing_not_expired(expires_at: str) -> bool:
    return utc_now() <= parse_iso(expires_at)


def is_valid_pair_token(expected_token: str, provided_token: str) -> bool:
    return bool(expected_token) and expected_token == provided_token


def is_trusted_device_record(device: dict, android_device_id: str, device_token: str) -> bool:
    return (
        device.get("android_device_id") == android_device_id
        and device.get("device_token") == device_token
        and device.get("trusted") is True
    )