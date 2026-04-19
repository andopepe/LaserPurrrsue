#!/usr/bin/env python3
import json
import math
import os
import subprocess
import sys
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

import gpiod
from smbus2 import SMBus

ROOT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
PAIRINGS_DB = os.path.join(ROOT_DIR, "pairing", "runtime", "paired_devices.json")
SNAPSHOT_PATH = os.path.join(ROOT_DIR, "control", "runtime", "snapshot.jpg")

# -----------------------------
# Hardware config
# -----------------------------

# Which Raspberry Pi I2C bus the PCA9685 servo controller is connected to.
# On most Raspberry Pi setups, the main I2C bus is bus 1: /dev/i2c-1.
I2C_BUS = 1

# I2C address of the PCA9685 board.
# 0x40 is the default address unless you changed the address jumpers.
PCA9685_ADDR = 0x40

# PCA9685 channel used for the pitch/tilt servo.
# This should match the physical port the tilt servo is plugged into.
SERVO_PITCH_CHANNEL = 0

# PCA9685 channel used for the yaw/pan servo.
# This should match the physical port the pan servo is plugged into.
SERVO_YAW_CHANNEL = 1

# GPIO chip device used for the laser output.
# On Raspberry Pi 5, GPIO lines are commonly exposed through /dev/gpiochip4.
LASER_GPIOCHIP = "/dev/gpiochip4"

# GPIO line number used to switch the laser on/off.
# This is BCM GPIO 26, not physical pin number 26.
LASER_PIN = 26

# PWM tick limits
# These define the pulse-width range sent to the pitch servo.
# Raising/lowering these changes the physical servo travel range.
PITCH_SERVO_MIN_TICK = 300
PITCH_SERVO_MAX_TICK = 750

# These define the pulse-width range sent to the yaw servo.
# Tune separately from pitch because each servo/mechanism may need different limits.
YAW_SERVO_MIN_TICK = 300
YAW_SERVO_MAX_TICK = 750

# Safe logical travel ranges in degrees for absolute mode.
# Absolute mode maps 0% to PITCH_MIN_ANGLE and 100% to PITCH_MAX_ANGLE.
# Keep this inside the mechanically safe tilt range to avoid collisions.
PITCH_MIN_ANGLE = 40.0
PITCH_MAX_ANGLE = 140.0

# Absolute mode maps 0% to YAW_MIN_ANGLE and 100% to YAW_MAX_ANGLE.
# Widen this if pan does not reach far enough; narrow it if it hits limits.
YAW_MIN_ANGLE = 20.0
YAW_MAX_ANGLE = 160.0

# Initial logical center.
# The servos move here on startup/recenter.
# This is computed from the safe absolute pitch range.
INITIAL_PITCH_ANGLE = (PITCH_MIN_ANGLE + PITCH_MAX_ANGLE) / 2.0

# Initial logical center for yaw/pan.
# This is computed from the safe absolute yaw range.
INITIAL_YAW_ANGLE = (YAW_MIN_ANGLE + YAW_MAX_ANGLE) / 2.0
# INITIAL_YAW_ANGLE = 150

# App-visible normalized calibration for absolute mode.
# These remap app X input before converting to servo angle.
# 0.0 to 1.0 means use the full app X range.
AIM_MIN_X = 0.0
AIM_MAX_X = 1.0

# These remap app Y input before converting to servo angle.
# Narrow this range if absolute vertical aiming goes too far.
AIM_MIN_Y = 0.0
AIM_MAX_Y = 1.0

# Flip absolute-mode X input if left/right are backwards.
# This only affects absolute mode, not the relative drag/joystick movement.
INVERT_AIM_X = False

# Flip absolute-mode Y input if up/down are backwards.
# This only affects absolute mode, not the relative drag/joystick movement.
INVERT_AIM_Y = False

# Motion tuning

# Fastest movement speed value used to calculate servo delay.
# Higher means shorter delay per step and faster movement.
MAX_RPM = 1200

# Slowest movement speed value used to calculate servo delay.
# Lower speed commands will still use at least this value.
MIN_RPM = 250

# Step size in degrees for absolute moves.
# Smaller = smoother but slower. Larger = faster but chunkier.
ABSOLUTE_STEP_DEGREES = 1.0

# Step size in degrees for relative moves.
# Smaller = smoother but slower. Larger = faster but chunkier.
RELATIVE_STEP_DEGREES = 1.0

# How strong each relative command is.
# Increase if joystick/drag/path movement is too weak.
# Decrease if it jumps too far.
RELATIVE_GAIN_DEGREES = 5.0

# Ignore tiny relative inputs below this amount.
# Helps prevent jitter from small joystick or path noise.
RELATIVE_DEADZONE = 0.04

# Delay between replayed path points in seconds.
# Lower = faster path playback. Higher = slower path playback.
PATH_POINT_DELAY = 0.02

# Multiplier applied to drag path horizontal point-to-point deltas.
# Increase if left/right drag replay is too small. Decrease if too aggressive.
PATH_DELTA_SCALE_X = 40.0

# Multiplier applied to drag path vertical point-to-point deltas.
# Increase if up/down drag replay is too small. Decrease if too aggressive.
PATH_DELTA_SCALE_Y = 25.0

# State
LASER_STATE = {"on": True}
RECORD_STATE = {"recording": False}
SERVO_STATE = {
    "pitch_angle": INITIAL_PITCH_ANGLE,
    "yaw_angle": INITIAL_YAW_ANGLE,
}

# Hardware handles
i2c_bus = None
laser_request = None


# -----------------------------
# Utility
# -----------------------------
def clamp(v, lo, hi):
    return max(lo, min(hi, v))


def clamp01(v: float) -> float:
    return clamp(float(v), 0.0, 1.0)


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
                "720",
            ],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    except Exception:
        if not os.path.exists(SNAPSHOT_PATH):
            raise RuntimeError("Snapshot capture failed and no fallback image exists")

    with open(SNAPSHOT_PATH, "rb") as f:
        return f.read()


# -----------------------------
# PCA9685
# -----------------------------
def write_reg(reg: int, value: int):
    i2c_bus.write_byte_data(PCA9685_ADDR, reg, value & 0xFF)


def set_pwm(channel: int, on: int, off: int):
    reg = 0x06 + 4 * channel
    data = [
        on & 0xFF,
        (on >> 8) & 0x0F,
        off & 0xFF,
        (off >> 8) & 0x0F,
    ]
    i2c_bus.write_i2c_block_data(PCA9685_ADDR, reg, data)


def init_pca9685():
    global i2c_bus
    i2c_bus = SMBus(I2C_BUS)

    write_reg(0x00, 0x10)
    write_reg(0xFE, 121)
    write_reg(0x00, 0x20)
    time.sleep(0.01)


def angle_to_tick(angle: float, min_tick: int, max_tick: int) -> int:
    angle = clamp(angle, 0.0, 180.0)
    normalized = angle / 180.0
    return round(min_tick + normalized * (max_tick - min_tick))


def set_servo_angle(servo_name: str, angle: float):
    angle = clamp(angle, 0.0, 180.0)

    if servo_name == "pitch":
        tick = angle_to_tick(angle, PITCH_SERVO_MIN_TICK, PITCH_SERVO_MAX_TICK)
        set_pwm(SERVO_PITCH_CHANNEL, 0, tick)
        SERVO_STATE["pitch_angle"] = angle
    elif servo_name == "yaw":
        tick = angle_to_tick(angle, YAW_SERVO_MIN_TICK, YAW_SERVO_MAX_TICK)
        set_pwm(SERVO_YAW_CHANNEL, 0, tick)
        SERVO_STATE["yaw_angle"] = angle
    else:
        raise ValueError(f"unknown servo_name: {servo_name}")


def print_angles():
    print(
        f"[ANGLES] pitch={SERVO_STATE['pitch_angle']:.1f} "
        f"yaw={SERVO_STATE['yaw_angle']:.1f}"
    )


def rpm_to_delay_ms(rpm: int) -> int:
    if rpm >= 1000:
        return 5
    if rpm >= 700:
        return 8
    if rpm >= 400:
        return 12
    return 18


def percent_to_pitch_angle(p: float) -> float:
    p = clamp01(p)
    return PITCH_MIN_ANGLE + p * (PITCH_MAX_ANGLE - PITCH_MIN_ANGLE)


def percent_to_yaw_angle(p: float) -> float:
    p = clamp01(p)
    return YAW_MIN_ANGLE + p * (YAW_MAX_ANGLE - YAW_MIN_ANGLE)


def normalize_aim_input(x: float, y: float):
    x = clamp01(x)
    y = clamp01(y)

    if INVERT_AIM_X:
        x = 1.0 - x
    if INVERT_AIM_Y:
        y = 1.0 - y

    x = AIM_MIN_X + x * (AIM_MAX_X - AIM_MIN_X)
    y = AIM_MIN_Y + y * (AIM_MAX_Y - AIM_MIN_Y)

    return clamp01(x), clamp01(y)


def move_both_servos_together(yaw_target: float, pitch_target: float, rpm: int, step_degrees: float):
    yaw_target = clamp(yaw_target, 0.0, 180.0)
    pitch_target = clamp(pitch_target, 0.0, 180.0)

    current_yaw = SERVO_STATE["yaw_angle"]
    current_pitch = SERVO_STATE["pitch_angle"]
    delay_s = rpm_to_delay_ms(rpm) / 1000.0

    while (
        abs(current_yaw - yaw_target) > step_degrees
        or abs(current_pitch - pitch_target) > step_degrees
    ):
        if abs(current_yaw - yaw_target) > step_degrees:
            if current_yaw < yaw_target:
                current_yaw += step_degrees
            else:
                current_yaw -= step_degrees

        if abs(current_pitch - pitch_target) > step_degrees:
            if current_pitch < pitch_target:
                current_pitch += step_degrees
            else:
                current_pitch -= step_degrees

        set_servo_angle("yaw", current_yaw)
        set_servo_angle("pitch", current_pitch)
        print_angles()
        time.sleep(delay_s)

    set_servo_angle("yaw", yaw_target)
    set_servo_angle("pitch", pitch_target)
    print_angles()


def move_absolute(x: float, y: float, speed: float):
    x, y = normalize_aim_input(x, y)
    speed = clamp01(speed)

    mapped_x = y
    mapped_y = 1.0 - x

    yaw_target = percent_to_yaw_angle(mapped_x)
    pitch_target = percent_to_pitch_angle(mapped_y)
    rpm = int(MIN_RPM + (MAX_RPM - MIN_RPM) * max(speed, 0.25))

    print(
        f"[ABSOLUTE] x={x:.3f} y={y:.3f} speed={speed:.3f} "
        f"mapped_x={mapped_x:.3f} mapped_y={mapped_y:.3f} "
        f"-> yaw={yaw_target:.1f} pitch={pitch_target:.1f}"
    )

    move_both_servos_together(
        yaw_target=yaw_target,
        pitch_target=pitch_target,
        rpm=rpm,
        step_degrees=ABSOLUTE_STEP_DEGREES,
    )


def move_relative(dx: float, dy: float, speed: float):
    dx = clamp(float(dx), -1.0, 1.0)
    dy = clamp(float(dy), -1.0, 1.0)
    speed = clamp01(speed)

    if abs(dx) < RELATIVE_DEADZONE:
        dx = 0.0
    if abs(dy) < RELATIVE_DEADZONE:
        dy = 0.0

    if dx == 0.0 and dy == 0.0:
        return

    gain = max(speed, 0.25)

    mapped_x = dy
    mapped_y = -dx

    yaw_delta = mapped_x * RELATIVE_GAIN_DEGREES * gain
    pitch_delta = mapped_y * RELATIVE_GAIN_DEGREES * gain

    yaw_target = clamp(SERVO_STATE["yaw_angle"] + yaw_delta, 0.0, 180.0)
    pitch_target = clamp(SERVO_STATE["pitch_angle"] + pitch_delta, 0.0, 180.0)

    rpm = int(MIN_RPM + (MAX_RPM - MIN_RPM) * gain)

    print(
        f"[RELATIVE] dx={dx:.3f} dy={dy:.3f} "
        f"mapped_x={mapped_x:.3f} mapped_y={mapped_y:.3f} "
        f"-> yaw_target={yaw_target:.1f} pitch_target={pitch_target:.1f}"
    )

    move_both_servos_together(
        yaw_target=yaw_target,
        pitch_target=pitch_target,
        rpm=rpm,
        step_degrees=RELATIVE_STEP_DEGREES,
    )


def center_servos():
    set_servo_angle("pitch", INITIAL_PITCH_ANGLE)
    set_servo_angle("yaw", INITIAL_YAW_ANGLE)
    print("[INIT] servos centered")
    print_angles()


# -----------------------------
# Laser
# -----------------------------
def init_laser():
    global laser_request

    chip = gpiod.Chip(LASER_GPIOCHIP)
    settings = gpiod.LineSettings()
    settings.direction = gpiod.line.Direction.OUTPUT
    settings.output_value = gpiod.line.Value.INACTIVE

    config = {LASER_PIN: settings}
    laser_request = chip.request_lines(
        consumer="laser_python_control",
        config=config,
    )


def set_laser(on: bool):
    laser_request.set_value(
        LASER_PIN,
        gpiod.line.Value.ACTIVE if on else gpiod.line.Value.INACTIVE,
    )
    LASER_STATE["on"] = bool(on)
    print(f"[LASER] on={LASER_STATE['on']}")


# -----------------------------
# Controls
# -----------------------------
def joystick_to_xy(angle_deg: float, magnitude: float):
    angle_rad = math.radians(angle_deg)
    x = math.cos(angle_rad) * magnitude
    y = math.sin(angle_rad) * magnitude
    return x, y


def move_joystick(angle_deg: float, magnitude: float):
    x, y = joystick_to_xy(angle_deg, magnitude)

    print(
        f"[JOYSTICK] angleDeg={angle_deg:.2f} magnitude={magnitude:.2f} "
        f"-> x={x:.3f} y={y:.3f}"
    )

    move_relative(x, y, speed=max(magnitude, 0.25))


def aim_at(x: float, y: float, speed: float):
    x = clamp01(x)
    y = clamp01(y)
    speed = clamp01(speed)

    dx = (x - 0.5) * 2.0
    dy = (y - 0.5) * 2.0

    print(
        f"[AIM] x={x:.3f} y={y:.3f} speed={speed:.3f} "
        f"-> dx={dx:.3f} dy={dy:.3f}"
    )

    move_relative(dx, dy, speed)


def follow_path(points, speed: float):
    print(f"[PATH] speed={speed:.3f} points={len(points)}")

    if not points or len(points) < 2:
        return

    prev_x = float(points[0].get("x", 0.5))
    prev_y = float(points[0].get("y", 0.5))

    for i in range(1, len(points)):
        x = float(points[i].get("x", prev_x))
        y = float(points[i].get("y", prev_y))

        dx = x - prev_x
        dy = y - prev_y

        rel_x = clamp(dx * PATH_DELTA_SCALE_X, -1.0, 1.0)
        rel_y = clamp(dy * PATH_DELTA_SCALE_Y, -1.0, 1.0)

        sent_x = rel_x
        sent_y = -rel_y

        print(
            f"  [PATH {i}] x={x:.3f} y={y:.3f} "
            f"dx={dx:.3f} dy={dy:.3f} "
            f"rel_x={rel_x:.3f} rel_y={rel_y:.3f} "
            f"sent_x={sent_x:.3f} sent_y={sent_y:.3f}"
        )

        # Drag-only correction:
        # move_relative rotates axes internally, so flip X here
        # to fix drag up/down without breaking joystick.
        move_relative(sent_x, sent_y, speed)

        prev_x = x
        prev_y = y
        time.sleep(PATH_POINT_DELAY)


def start_recording():
    RECORD_STATE["recording"] = True
    print("[CONTROL] record start")


def stop_recording():
    RECORD_STATE["recording"] = False
    print("[CONTROL] record stop")


# -----------------------------
# HTTP
# -----------------------------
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
            return self._json(
                200,
                {
                    "ok": True,
                    "service": "control_python_only",
                    "laser_on": LASER_STATE["on"],
                    "recording": RECORD_STATE["recording"],
                    "state": {
                        "pitch_angle": SERVO_STATE["pitch_angle"],
                        "yaw_angle": SERVO_STATE["yaw_angle"],
                    },
                },
            )

        if self.path == "/control/laser":
            if not self._auth_ok():
                return
            return self._json(200, {"ok": True, "laser_on": LASER_STATE["on"]})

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
            magnitude = clamp01(float(data.get("magnitude", 0.0)))

            move_joystick(angle_deg=angle_deg, magnitude=magnitude)
            return self._json(200, {"ok": True})

        if self.path == "/control/aim":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            x = clamp01(float(data.get("x", 0.5)))
            y = clamp01(float(data.get("y", 0.5)))
            speed = clamp01(float(data.get("speed", 0.5)))

            aim_at(x=x, y=y, speed=speed)
            return self._json(200, {"ok": True})

        if self.path == "/control/absolute":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            x = clamp01(float(data.get("x", 0.5)))
            y = clamp01(float(data.get("y", 0.5)))
            speed = clamp01(float(data.get("speed", 0.5)))

            move_absolute(x=x, y=y, speed=speed)
            return self._json(
                200,
                {
                    "ok": True,
                    "state": {
                        "pitch_angle": SERVO_STATE["pitch_angle"],
                        "yaw_angle": SERVO_STATE["yaw_angle"],
                    },
                },
            )

        if self.path == "/control/path":
            data, err = self._read_json()
            if err:
                msg, code = err
                return self._json(code, {"ok": False, "error": msg})

            points = data.get("points", [])
            speed = clamp01(float(data.get("speed", 0.5)))

            if not isinstance(points, list) or len(points) == 0:
                return self._json(400, {"ok": False, "error": "points_required"})

            sanitized = []
            for point in points:
                if not isinstance(point, dict):
                    continue
                x = clamp01(float(point.get("x", 0.5)))
                y = clamp01(float(point.get("y", 0.5)))
                sanitized.append({"x": x, "y": y})

            if len(sanitized) < 2:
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
                f'inline; filename="snapshot_{int(time.time())}.jpg"',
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

        if self.path == "/control/recenter":
            center_servos()
            return self._json(
                200,
                {
                    "ok": True,
                    "state": {
                        "pitch_angle": SERVO_STATE["pitch_angle"],
                        "yaw_angle": SERVO_STATE["yaw_angle"],
                    },
                },
            )

        return self._json(404, {"ok": False, "error": "not_found"})

    def log_message(self, format: str, *args):
        print("%s - - [%s] %s" % (
            self.client_address[0],
            self.log_date_time_string(),
            format % args
        ))


def init_hardware():
    init_pca9685()
    init_laser()
    center_servos()
    set_laser(False)
    print("[INIT] hardware ready")


def main():
    init_hardware()

    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8082
    server = HTTPServer(("0.0.0.0", port), ControlHandler)
    print(f"Python-only control server listening on 0.0.0.0:{port}")
    server.serve_forever()


if __name__ == "__main__":
    main()