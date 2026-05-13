#!/usr/bin/env python3
"""
LaserPurrsue control server.

This server accepts authenticated HTTP commands from the Android app and sends
small binary commands to the motor/laser hardware controller.

This version is safe to import on non-Raspberry-Pi machines such as WSL:
- OpenCV / AI vision is imported lazily.
- gpiod is optional.
- laser GPIO control is simulated when gpiod is unavailable.
"""

from __future__ import annotations

import json
import math
import socket
import struct
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from typing import Any, Optional


# ---------------------------------------------------------------------------
# Optional Raspberry Pi GPIO import
# ---------------------------------------------------------------------------

try:
    import gpiod
except ImportError:
    gpiod = None


# ---------------------------------------------------------------------------
# Paths / config
# ---------------------------------------------------------------------------

SCRIPT_DIR = Path(__file__).resolve().parent

DEFAULT_PAIRING_FILE = (
    SCRIPT_DIR.parent / "runtime" / "pairing.json"
)

PAIRING_FILE = Path(
    sys.argv[1]
    if len(sys.argv) >= 2
    else DEFAULT_PAIRING_FILE
)

CONTROL_PORT = int(sys.argv[2]) if len(sys.argv) >= 3 else 8082


# ---------------------------------------------------------------------------
# Motor/laser socket protocol
# ---------------------------------------------------------------------------

MOTOR_HOST = "127.0.0.1"
MOTOR_PORT = 9999

MSG_MOTOR = 0x01
MSG_LASER = 0x02

SOCKET_TIMEOUT_SEC = 2.0


# ---------------------------------------------------------------------------
# Movement tuning
# ---------------------------------------------------------------------------

MOTOR_YAW = 0
MOTOR_PITCH = 1

DIR_NEGATIVE = 0
DIR_POSITIVE = 1

DEADZONE = 0.08

MIN_RPM = 100
MAX_RPM = 700

MAX_STEPS_JOYSTICK = 30
MAX_STEPS_AIM = 18

AIM_DEADZONE = 0.04


# ---------------------------------------------------------------------------
# Laser GPIO config
# ---------------------------------------------------------------------------

LASER_GPIOCHIP = "/dev/gpiochip4"
LASER_PIN = 26


# ---------------------------------------------------------------------------
# Runtime state
# ---------------------------------------------------------------------------

LASER_STATE = {
    "on": False,
}

RECORD_STATE = {
    "recording": False,
}

AI_STATE = {
    "enabled": False,
}


# ---------------------------------------------------------------------------
# JSON helpers
# ---------------------------------------------------------------------------

def load_json(path: Path | str) -> dict[str, Any]:
    path = Path(path)

    if not path.exists():
        return {}

    try:
        with path.open("r", encoding="utf-8") as f:
            data = json.load(f)

        if isinstance(data, dict):
            return data

        return {}

    except Exception as e:
        print(f"[control] failed to load json {path}: {e}")
        return {}


def clamp(value: float, low: float, high: float) -> float:
    return max(low, min(high, value))


# ---------------------------------------------------------------------------
# Auth
# ---------------------------------------------------------------------------

def is_trusted_device(android_device_id: str, device_token: str) -> bool:
    data = load_json(PAIRING_FILE)
    devices = data.get("devices", [])

    if not isinstance(devices, list):
        return False

    for device in devices:
        if not isinstance(device, dict):
            continue

        if (
            device.get("android_device_id") == android_device_id
            and device.get("device_token") == device_token
            and device.get("trusted") is True
        ):
            return True

    return False


# ---------------------------------------------------------------------------
# Hardware socket commands
# ---------------------------------------------------------------------------

def send_motor_command(
    motor_id: int,
    direction: int,
    rpm: int,
    steps: int,
) -> bool:
    """
    Send one motor command to the hardware control process.

    Payload:
      byte 0: message type
      then struct <BBII:
        motor_id:   unsigned byte
        direction:  unsigned byte
        rpm:        unsigned int
        steps:      unsigned int
    """
    try:
        payload = bytes([MSG_MOTOR]) + struct.pack(
            "<BBII",
            int(motor_id),
            int(direction),
            int(rpm),
            int(steps),
        )

        with socket.create_connection(
            (MOTOR_HOST, MOTOR_PORT),
            timeout=SOCKET_TIMEOUT_SEC,
        ) as sock:
            sock.sendall(payload)
            response = sock.recv(64)

        return response == b"DONE"

    except Exception as e:
        print(f"[control] motor command failed: {e}")
        return False


def send_laser_command(on: bool) -> bool:
    """
    Send a laser command to the hardware control process.

    Payload:
      byte 0: message type
      then struct <B:
        on: 1 or 0
    """
    try:
        payload = bytes([MSG_LASER]) + struct.pack("<B", 1 if on else 0)

        with socket.create_connection(
            (MOTOR_HOST, MOTOR_PORT),
            timeout=SOCKET_TIMEOUT_SEC,
        ) as sock:
            sock.sendall(payload)
            response = sock.recv(64)

        return response == b"DONE"

    except Exception as e:
        print(f"[control] laser socket command failed: {e}")
        return False


def set_laser(on: bool) -> bool:
    """
    Set the laser state.

    On Raspberry Pi:
      Uses gpiod if available.

    On WSL/dev machines:
      Simulates the state so tests can import and run without Pi hardware.
    """
    on = bool(on)
    LASER_STATE["on"] = on

    if gpiod is None:
        print(f"[laser] gpiod unavailable; simulated laser state = {on}")
        return True

    try:
        chip = gpiod.Chip(LASER_GPIOCHIP)

        # Older python-gpiod API.
        if hasattr(chip, "get_line"):
            line = chip.get_line(LASER_PIN)
            line.request(
                consumer="laserpurrsue-control",
                type=gpiod.LINE_REQ_DIR_OUT,
            )
            line.set_value(1 if on else 0)
            line.release()
            chip.close()
            return True

        # Newer gpiod APIs vary by distro. If your Pi uses the newer API,
        # prefer sending laser commands through your hardware process instead.
        print("[laser] unsupported gpiod API; falling back to socket command")
        return send_laser_command(on)

    except Exception as e:
        print(f"[laser] failed to set laser with gpiod: {e}")
        return False


# ---------------------------------------------------------------------------
# Movement helpers
# ---------------------------------------------------------------------------

def joystick_to_xy(angle_deg: float, magnitude: float) -> tuple[float, float]:
    """
    Convert joystick polar coordinates to x/y.

    Android sends:
      0 degrees   = right
      90 degrees  = up
      180 degrees = left
      270 degrees = down
    """
    magnitude = clamp(float(magnitude), 0.0, 1.0)
    angle_rad = math.radians(float(angle_deg))

    x = math.cos(angle_rad) * magnitude
    y = math.sin(angle_rad) * magnitude

    # Avoid tiny floating point noise like 6.123e-17.
    if abs(x) < 1e-12:
        x = 0.0
    if abs(y) < 1e-12:
        y = 0.0

    return x, y


def signed_axis_to_motor(
    value: float,
    *,
    max_steps: int = MAX_STEPS_JOYSTICK,
) -> Optional[tuple[int, int, int]]:
    """
    Convert a signed joystick/aim axis value into:
      direction, rpm, steps

    Positive value -> direction 1
    Negative value -> direction 0
    Near zero      -> None
    """
    value = clamp(float(value), -1.0, 1.0)

    magnitude = abs(value)
    if magnitude < DEADZONE:
        return None

    direction = DIR_POSITIVE if value > 0 else DIR_NEGATIVE

    rpm = int(MIN_RPM + (MAX_RPM - MIN_RPM) * magnitude)
    rpm = int(clamp(rpm, MIN_RPM, MAX_RPM))

    steps = int(round(max_steps * magnitude))
    steps = max(1, min(max_steps, steps))

    return direction, rpm, steps


def move_joystick(angle_deg: float, magnitude: float) -> bool:
    """
    Move the yaw/pitch motors from joystick polar input.
    """
    x, y = joystick_to_xy(angle_deg, magnitude)

    ok = True

    yaw_cmd = signed_axis_to_motor(x, max_steps=MAX_STEPS_JOYSTICK)
    if yaw_cmd is not None:
        direction, rpm, steps = yaw_cmd
        ok = send_motor_command(
            motor_id=MOTOR_YAW,
            direction=direction,
            rpm=rpm,
            steps=steps,
        ) and ok

    pitch_cmd = signed_axis_to_motor(y, max_steps=MAX_STEPS_JOYSTICK)
    if pitch_cmd is not None:
        direction, rpm, steps = pitch_cmd
        ok = send_motor_command(
            motor_id=MOTOR_PITCH,
            direction=direction,
            rpm=rpm,
            steps=steps,
        ) and ok

    return ok


def aim_at(x: float, y: float, speed: float = 0.5) -> bool:
    """
    Aim toward normalized screen coordinates.

    x/y are expected to be in [0, 1], where:
      0.5, 0.5 = center

    The farther the target is from center, the stronger the motor command.
    """
    x = clamp(float(x), 0.0, 1.0)
    y = clamp(float(y), 0.0, 1.0)
    speed = clamp(float(speed), 0.0, 1.0)

    dx = (x - 0.5) * 2.0
    dy = (0.5 - y) * 2.0

    if abs(dx) < AIM_DEADZONE:
        dx = 0.0
    if abs(dy) < AIM_DEADZONE:
        dy = 0.0

    if dx == 0.0 and dy == 0.0:
        return True

    dx *= speed
    dy *= speed

    ok = True

    yaw_cmd = signed_axis_to_motor(dx, max_steps=MAX_STEPS_AIM)
    if yaw_cmd is not None:
        direction, rpm, steps = yaw_cmd
        ok = send_motor_command(
            motor_id=MOTOR_YAW,
            direction=direction,
            rpm=rpm,
            steps=steps,
        ) and ok

    pitch_cmd = signed_axis_to_motor(dy, max_steps=MAX_STEPS_AIM)
    if pitch_cmd is not None:
        direction, rpm, steps = pitch_cmd
        ok = send_motor_command(
            motor_id=MOTOR_PITCH,
            direction=direction,
            rpm=rpm,
            steps=steps,
        ) and ok

    return ok


# ---------------------------------------------------------------------------
# Recording helpers
# ---------------------------------------------------------------------------

def start_recording() -> bool:
    RECORD_STATE["recording"] = True
    print("[recording] started")
    return True


def stop_recording() -> bool:
    RECORD_STATE["recording"] = False
    print("[recording] stopped")
    return True


# ---------------------------------------------------------------------------
# AI helpers
# ---------------------------------------------------------------------------

def start_ai_mode() -> bool:
    """
    Placeholder for AI mode startup.

    CatVision is imported lazily so importing control_server does not require
    cv2/OpenCV during tests.
    """
    try:
        from ai_vision import CatVision  # noqa: F401
    except Exception as e:
        print(f"[ai] failed to import/start AI vision: {e}")
        return False

    AI_STATE["enabled"] = True
    print("[ai] enabled")
    return True


def stop_ai_mode() -> bool:
    AI_STATE["enabled"] = False
    print("[ai] disabled")
    return True


# ---------------------------------------------------------------------------
# HTTP handler
# ---------------------------------------------------------------------------

class ControlHandler(BaseHTTPRequestHandler):
    server_version = "LaserPurrsueControl/1.0"

    def _send_json(self, status_code: int, body: dict[str, Any]) -> None:
        encoded = json.dumps(body).encode("utf-8")

        self.send_response(status_code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(encoded)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Device-Id, X-Device-Token")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.end_headers()
        self.wfile.write(encoded)

    def _read_json_body(self) -> dict[str, Any]:
        length_text = self.headers.get("Content-Length", "0")

        try:
            length = int(length_text)
        except ValueError:
            length = 0

        if length <= 0:
            return {}

        raw = self.rfile.read(length)

        try:
            data = json.loads(raw.decode("utf-8"))
            if isinstance(data, dict):
                return data
            return {}

        except Exception:
            return {}

    def _auth_ok(self) -> bool:
        android_device_id = self.headers.get("X-Device-Id")
        device_token = self.headers.get("X-Device-Token")

        if not android_device_id or not device_token:
            self._send_json(
                401,
                {
                    "ok": False,
                    "error": "missing_auth_headers",
                },
            )
            return False

        if not is_trusted_device(android_device_id, device_token):
            self._send_json(
                403,
                {
                    "ok": False,
                    "error": "device_not_trusted",
                },
            )
            return False

        return True

    def do_OPTIONS(self) -> None:
        self._send_json(200, {"ok": True})

    def do_GET(self) -> None:
        if self.path == "/health":
            self._send_json(
                200,
                {
                    "ok": True,
                    "service": "control",
                },
            )
            return

        if self.path == "/control/laser/status":
            if not self._auth_ok():
                return

            self._send_json(
                200,
                {
                    "ok": True,
                    "on": bool(LASER_STATE["on"]),
                },
            )
            return

        if self.path == "/control/recording/status":
            if not self._auth_ok():
                return

            self._send_json(
                200,
                {
                    "ok": True,
                    "recording": bool(RECORD_STATE["recording"]),
                },
            )
            return

        if self.path == "/control/ai/status":
            if not self._auth_ok():
                return

            self._send_json(
                200,
                {
                    "ok": True,
                    "enabled": bool(AI_STATE["enabled"]),
                },
            )
            return

        self._send_json(
            404,
            {
                "ok": False,
                "error": "not_found",
            },
        )

    def do_POST(self) -> None:
        if not self._auth_ok():
            return

        body = self._read_json_body()

        if self.path == "/control/joystick":
            angle_deg = float(body.get("angleDeg", 0.0))
            magnitude = float(body.get("magnitude", 0.0))

            ok = move_joystick(angle_deg=angle_deg, magnitude=magnitude)

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                },
            )
            return

        if self.path == "/control/aim":
            x = float(body.get("x", 0.5))
            y = float(body.get("y", 0.5))
            speed = float(body.get("speed", 0.5))

            ok = aim_at(x=x, y=y, speed=speed)

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                },
            )
            return

        if self.path == "/control/laser":
            on = bool(body.get("on", False))

            ok = set_laser(on)

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                    "on": bool(LASER_STATE["on"]),
                },
            )
            return

        if self.path == "/control/laser/status":
            self._send_json(
                200,
                {
                    "ok": True,
                    "on": bool(LASER_STATE["on"]),
                },
            )
            return

        if self.path == "/control/recording/start":
            ok = start_recording()

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                    "recording": bool(RECORD_STATE["recording"]),
                },
            )
            return

        if self.path == "/control/recording/stop":
            ok = stop_recording()

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                    "recording": bool(RECORD_STATE["recording"]),
                },
            )
            return

        if self.path == "/control/ai/start":
            ok = start_ai_mode()

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                    "enabled": bool(AI_STATE["enabled"]),
                },
            )
            return

        if self.path == "/control/ai/stop":
            ok = stop_ai_mode()

            self._send_json(
                200 if ok else 500,
                {
                    "ok": ok,
                    "enabled": bool(AI_STATE["enabled"]),
                },
            )
            return

        self._send_json(
            404,
            {
                "ok": False,
                "error": "not_found",
            },
        )


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def run_server() -> None:
    server = HTTPServer(("0.0.0.0", CONTROL_PORT), ControlHandler)

    print(f"[control] listening on 0.0.0.0:{CONTROL_PORT}")
    print(f"[control] pairing file: {PAIRING_FILE}")

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[control] shutting down")
    finally:
        try:
            set_laser(False)
        except Exception:
            pass
        server.server_close()


if __name__ == "__main__":
    run_server()