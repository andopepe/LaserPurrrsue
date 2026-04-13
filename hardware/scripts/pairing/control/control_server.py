#!/usr/bin/env python3
import json
import math
import os
import socket
import struct
import subprocess
import sys
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

ROOT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
PAIRINGS_DB = os.path.join(ROOT_DIR, "pairing", "runtime", "paired_devices.json")
SNAPSHOT_PATH = os.path.join(ROOT_DIR, "control", "runtime", "snapshot.jpg")

# Existing binary motor server
MOTOR_SERVER_HOST = "127.0.0.1"
MOTOR_SERVER_PORT = 65432

# Binary protocol values from your C++ server
MSG_MOTOR = 0x01
MSG_LASER = 0x02

# App state
LASER_STATE = {"on": False}
RECORD_STATE = {"recording": False}

# Tuning values for relative control
MAX_RPM = 1200
MIN_RPM = 250
MAX_STEPS_JOYSTICK = 40
MAX_STEPS_AIM = 25


def load_json(path, default):
    if not os.path.exists(path):
        return default
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def is_trusted_device(device_id: str, device_token: str) -> bool:
    db = load_json(PAIRINGS_DB, {"devices": []})
    for d in db.get("devices", []):
        if (
            d.get("android_device_id") == device_id
            and d.get("device_token") == device_token
            and d.get("trusted") is True
        ):
            return True
    return False


def ensure_runtime_dir():
    os.makedirs(os.path.dirname(SNAPSHOT_PATH), exist_ok=True)


def capture_snapshot_bytes() -> bytes:
    ensure_runtime_dir()

    try:
        subprocess.run(
            [
                "libcamera-still",
                "-n",
                "-o",
                SNAPSHOT_PATH,
                "--width",
                "1280",
                "--height",
                "720"
            ],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL
        )
    except Exception:
        if not os.path.exists(SNAPSHOT_PATH):
            raise RuntimeError("Snapshot capture failed and no fallback image exists")

    with open(SNAPSHOT_PATH, "rb") as f:
        return f.read()


def send_motor_command(motor_id: int, direction: int, rpm: int, steps: int) -> bool:
    """
    Matches the packed C++ protocol:
      1 byte  MSG_MOTOR
      1 byte  motor_id
      1 byte  direction
      4 bytes rpm
      4 bytes steps

    Raspberry Pi is little-endian, so use <BBII for MotorCommand after the type byte.
    """
    payload = bytes([MSG_MOTOR]) + struct.pack(
        "<BBII",
        int(motor_id),
        int(direction),
        int(rpm),
        int(steps)
    )

    with socket.create_connection((MOTOR_SERVER_HOST, MOTOR_SERVER_PORT), timeout=2.0) as s:
        s.sendall(payload)
        reply = s.recv(16)

    return reply.startswith(b"DONE")


def send_laser_command(on: bool) -> bool:
    payload = bytes([MSG_LASER]) + struct.pack("<B", 1 if on else 0)

    with socket.create_connection((MOTOR_SERVER_HOST, MOTOR_SERVER_PORT), timeout=2.0) as s:
        s.sendall(payload)
        reply = s.recv(16)

    return reply.startswith(b"DONE")


def joystick_to_xy(angle_deg: float, magnitude: float):
    angle_rad = math.radians(angle_deg)
    x = math.cos(angle_rad) * magnitude
    y = math.sin(angle_rad) * magnitude
    return x, y


def signed_axis_to_motor(axis_value: float):
    """
    Converts signed axis [-1,1] into:
      direction: 0 or 1
      rpm
      steps

    Returns None if movement is too small.
    """
    axis_value = max(-1.0, min(1.0, axis_value))
    mag = abs(axis_value)

    if mag < 0.08:
        return None

    direction = 1 if axis_value >= 0 else 0
    rpm = int(MIN_RPM + (MAX_RPM - MIN_RPM) * mag)
    steps = max(1, int(MAX_STEPS_JOYSTICK * mag))
    return direction, rpm, steps


def move_joystick(angle_deg: float, magnitude: float):
    """
    Joystick is now polar from Android.
    Convert to x/y, then drive:
      motor 0 = yaw / horizontal
      motor 1 = pitch / vertical
    """
    x, y = joystick_to_xy(angle_deg, magnitude)

    x_cmd = signed_axis_to_motor(x)
    y_cmd = signed_axis_to_motor(y)

    print(
        f"[CONTROL] joystick angleDeg={angle_deg:.2f} magnitude={magnitude:.2f} "
        f"-> x={x:.3f} y={y:.3f}"
    )

    if x_cmd:
        direction, rpm, steps = x_cmd
        ok = send_motor_command(motor_id=0, direction=direction, rpm=rpm, steps=steps)
        print(f"[CONTROL] motor0 ok={ok} dir={direction} rpm={rpm} steps={steps}")

    if y_cmd:
        direction, rpm, steps = y_cmd
        ok = send_motor_command(motor_id=1, direction=direction, rpm=rpm, steps=steps)
        print(f"[CONTROL] motor1 ok={ok} dir={direction} rpm={rpm} steps={steps}")


def aim_at(x: float, y: float, speed: float):
    """
    Approximate point-to-aim for now.
    Since the motor server is relative-only, treat screen center as neutral,
    then send a small corrective move toward that point.

    x,y are normalized with bottom-left origin from Android.
    """
    x = max(0.0, min(1.0, x))
    y = max(0.0, min(1.0, y))
    speed = max(0.0, min(1.0, speed))

    dx = (x - 0.5) * 2.0   # [-1,1]
    dy = (y - 0.5) * 2.0   # [-1,1]

    print(f"[CONTROL] aim x={x:.3f} y={y:.3f} speed={speed:.3f} -> dx={dx:.3f} dy={dy:.3f}")

    def aim_axis(axis_value: float, motor_id: int):
        mag = abs(axis_value)
        if mag < 0.04:
            return

        direction = 1 if axis_value >= 0 else 0
        rpm = int(MIN_RPM + (MAX_RPM - MIN_RPM) * max(mag, speed))
        steps = max(1, int(MAX_STEPS_AIM * mag * max(speed, 0.25)))
        ok = send_motor_command(motor_id=motor_id, direction=direction, rpm=rpm, steps=steps)
        print(f"[CONTROL] aim motor{motor_id} ok={ok} dir={direction} rpm={rpm} steps={steps}")

    aim_axis(dx, motor_id=0)
    aim_axis(dy, motor_id=1)


def follow_path(points, speed: float):
    """
    Recorded path playback.
    For now, just replay point-to-aim across the path.
    """
    print(f"[CONTROL] path speed={speed:.3f} points={len(points)}")
    for i, point in enumerate(points):
        x = float(point.get("x", 0.5))
        y = float(point.get("y", 0.5))
        print(f"  [PATH {i}] x={x:.3f} y={y:.3f}")
        aim_at(x=x, y=y, speed=speed)
        time.sleep(0.03)


def set_laser(on: bool):
    ok = send_laser_command(on)
    LASER_STATE["on"] = bool(on) if ok else LASER_STATE["on"]
    print(f"[CONTROL] laser on={on} ok={ok}")


def start_recording():
    RECORD_STATE["recording"] = True
    print("[CONTROL] record start")


def stop_recording():
    RECORD_STATE["recording"] = False
    print("[CONTROL] record stop")


class ControlHandler(BaseHTTPRequestHandler):
    def _json(self, code: int, payload: dict):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _read_json(self):
        length = int(self.headers.get("Content-Length", "0"))
        if length <= 0:
            return None, ("empty_body", 400)
        try:
            raw = self.rfile.read(length)
            return json.loads(raw.decode("utf-8")), None
        except Exception:
            return None, ("invalid_json", 400)

    def _auth_ok(self):
        device_id = self.headers.get("X-Device-Id", "").strip()
        device_token = self.headers.get("X-Device-Token", "").strip()

        if not device_id or not device_token:
            self._json(401, {"ok": False, "error": "missing_auth_headers"})
            return False

        if not is_trusted_device(device_id, device_token):
            self._json(403, {"ok": False, "error": "invalid_device_auth"})
            return False

        return True

    def do_GET(self):
        if self.path == "/health":
            return self._json(200, {"ok": True, "service": "control"})

        return self._json(404, {"ok": False, "error": "not_found"})

    def do_POST(self):
        if not self._auth_ok():
            return

        if self.path == "/control/joystick":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            angle_deg = float(data.get("angleDeg", 0.0)) % 360.0
            magnitude = max(0.0, min(1.0, float(data.get("magnitude", 0.0))))

            move_joystick(angle_deg=angle_deg, magnitude=magnitude)
            return self._json(200, {"ok": True})

        if self.path == "/control/aim":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            x = max(0.0, min(1.0, float(data.get("x", 0.5))))
            y = max(0.0, min(1.0, float(data.get("y", 0.5))))
            speed = max(0.0, min(1.0, float(data.get("speed", 0.5))))

            aim_at(x=x, y=y, speed=speed)
            return self._json(200, {"ok": True})

        if self.path == "/control/path":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            points = data.get("points", [])
            speed = max(0.0, min(1.0, float(data.get("speed", 0.5))))

            if not isinstance(points, list) or len(points) == 0:
                return self._json(400, {"ok": False, "error": "points_required"})

            sanitized = []
            for point in points:
                if not isinstance(point, dict):
                    continue
                x = max(0.0, min(1.0, float(point.get("x", 0.5))))
                y = max(0.0, min(1.0, float(point.get("y", 0.5))))
                sanitized.append({"x": x, "y": y})

            if not sanitized:
                return self._json(400, {"ok": False, "error": "valid_points_required"})

            follow_path(points=sanitized, speed=speed)
            return self._json(200, {"ok": True})

        if self.path == "/control/laser":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            on = bool(data.get("on", False))
            set_laser(on)
            return self._json(200, {"ok": True, "laser_on": LASER_STATE["on"]})

        if self.path == "/control/snapshot":
            try:
                image_bytes = capture_snapshot_bytes()
            except Exception as e:
                return self._json(500, {"ok": False, "error": str(e)})

            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(image_bytes)))
            self.send_header(
                "Content-Disposition",
                f'inline; filename="snapshot_{int(time.time())}.jpg"'
            )
            self.end_headers()
            self.wfile.write(image_bytes)
            return

        if self.path == "/control/record/start":
            start_recording()
            return self._json(200, {"ok": True, "recording": True})

        if self.path == "/control/record/stop":
            stop_recording()
            return self._json(200, {"ok": True, "recording": False})

        return self._json(404, {"ok": False, "error": "not_found"})

    def log_message(self, format: str, *args):
        print("%s - - [%s] %s" % (
            self.client_address[0],
            self.log_date_time_string(),
            format % args
        ))


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8082
    server = HTTPServer(("0.0.0.0", port), ControlHandler)
    print(f"Control server listening on 0.0.0.0:{port}")
    server.serve_forever()


if __name__ == "__main__":
    main()