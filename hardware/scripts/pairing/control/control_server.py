#!/usr/bin/env python3
import json
import math
import os
import subprocess
import sys
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

ROOT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
PAIRINGS_DB = os.path.join(ROOT_DIR, "pairing", "runtime", "paired_devices.json")
SNAPSHOT_PATH = os.path.join(ROOT_DIR, "control", "runtime", "snapshot.jpg")

LASER_STATE = {"on": False}
RECORD_STATE = {"recording": False}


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


def joystick_to_xy(angle_deg: float, magnitude: float):
    angle_rad = math.radians(angle_deg)
    x = math.cos(angle_rad) * magnitude
    y = math.sin(angle_rad) * magnitude
    return x, y


def move_joystick(angle_deg: float, magnitude: float):
    """
    Replace with your real motor/servo control.
    angle_deg in [0,360), magnitude in [0,1]
    """
    x, y = joystick_to_xy(angle_deg, magnitude)
    print(
        f"[CONTROL] joystick angleDeg={angle_deg:.3f} magnitude={magnitude:.3f} "
        f"-> x={x:.3f} y={y:.3f}"
    )


def aim_at(x: float, y: float, speed: float):
    """
    Replace with your real point-to-aim mapping.
    x,y expected in [0,1]
    """
    print(f"[CONTROL] aim x={x:.3f} y={y:.3f} speed={speed:.3f}")


def follow_path(points, speed: float):
    """
    Replace with your real path playback.
    points are normalized [0,1] coordinates.
    """
    print(f"[CONTROL] path speed={speed:.3f} points={len(points)}")
    for i, point in enumerate(points):
        x = float(point.get("x", 0.5))
        y = float(point.get("y", 0.5))
        print(f"  [PATH {i}] x={x:.3f} y={y:.3f}")


def set_laser(on: bool):
    LASER_STATE["on"] = on
    print(f"[CONTROL] laser on={on}")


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
            magnitude = float(data.get("magnitude", 0.0))
            magnitude = max(0.0, min(1.0, magnitude))

            move_joystick(angle_deg=angle_deg, magnitude=magnitude)
            return self._json(200, {"ok": True})

        if self.path == "/control/aim":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            x = float(data.get("x", 0.5))
            y = float(data.get("y", 0.5))
            speed = float(data.get("speed", 0.5))

            x = max(0.0, min(1.0, x))
            y = max(0.0, min(1.0, y))
            speed = max(0.0, min(1.0, speed))

            aim_at(x=x, y=y, speed=speed)
            return self._json(200, {"ok": True})

        if self.path == "/control/path":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            points = data.get("points", [])
            speed = float(data.get("speed", 0.5))
            speed = max(0.0, min(1.0, speed))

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