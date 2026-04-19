import time
import threading


class AiController:
    def __init__(
        self,
        get_latest_frame,
        detect_cats,
        move_from_joystick,
        laser_on,
        laser_off,
        tick_hz=5.0,
        set_debug_target=None,
    ):
        self.get_latest_frame = get_latest_frame
        self.detect_cats = detect_cats
        self.move_from_joystick = move_from_joystick
        self.laser_on = laser_on
        self.laser_off = laser_off
        self.set_debug_target = set_debug_target

        self.tick_hz = tick_hz
        self.enabled = False
        self.running = False
        self.thread = None
        self.lock = threading.Lock()

        self.last_cat_center = None
        self.last_ai_side = 1
        self.last_ai_side_change_time = 0.0
        self.ai_side_hold_seconds = 3.0
        self.ai_move_y = 0.0

        # Safety / behavior tuning
        #
        # Extra padding around the detected cat box.
        # This makes the cat box larger for safety checks so the laser does not aim close to the cat.
        self.cat_box_padding = 0.45

        # How far away from the detected cat box the AI target should be placed.
        # Larger = farther away from the cat.
        self.ai_target_offset = 1.25

        # Max movement command sent to the existing joystick-style movement code.
        # Larger = more visible servo movement per AI tick.
        self.ai_max_step_x = 0.35
        self.ai_max_step_y = 0.25

        # Delay after servo movement before the laser is allowed back on.
        self.laser_reenable_delay = 0.18

    def start(self):
        with self.lock:
            if self.running:
                return

            self.running = True
            self.thread = threading.Thread(
                target=self._loop,
                daemon=True,
                name="AiControllerLoop",
            )
            self.thread.start()

    def stop(self):
        with self.lock:
            self.running = False
            self.enabled = False

        self.update_debug_target(None, None)
        self.laser_off()

    def set_enabled(self, enabled: bool):
        with self.lock:
            self.enabled = bool(enabled)

        if not enabled:
            self.update_debug_target(None, None)
            self.laser_off()

    def is_enabled(self) -> bool:
        with self.lock:
            return self.enabled

    def status(self):
        with self.lock:
            return {
                "ok": True,
                "ai_enabled": self.enabled,
                "running": self.running,
            }

    def update_debug_target(self, target_pixel=None, safe_box=None):
        if self.set_debug_target is None:
            return

        try:
            self.set_debug_target(target_pixel, safe_box)
        except Exception as e:
            print(f"[AI] failed to update debug target: {e}")

    def _loop(self):
        delay = 1.0 / self.tick_hz

        while True:
            with self.lock:
                should_run = self.running
                enabled = self.enabled

            if not should_run:
                break

            if enabled:
                try:
                    self.tick()
                except Exception as e:
                    print(f"[AI] tick failed: {e}")
                    self.update_debug_target(None, None)
                    self.laser_off()

            time.sleep(delay)

    def tick(self):
        frame = self.get_latest_frame()

        if frame is None:
            print("[AI] no frame")
            self.update_debug_target(None, None)
            self.laser_off()
            return

        cats = self.detect_cats(frame)

        if not cats:
            print("[AI] no cat-like detections")
            self.update_debug_target(None, None)
            self.laser_off()
            return

        print(f"[AI] cat-like boxes={cats}")

        # Pick largest detected cat-like box.
        cat = max(
            cats,
            key=lambda box: (box[2] - box[0]) * (box[3] - box[1]),
        )

        frame_h, frame_w = frame.shape[:2]
        target = self.choose_safe_target(cat, frame_w, frame_h)

        if target is None:
            print("[AI] no safe target")
            self.laser_off()
            return

        x, y = target

        print(f"[AI] raw target x={x:.3f} y={y:.3f}")

        # Clamp AI movement speed.
        x = max(-self.ai_max_step_x, min(self.ai_max_step_x, x))
        y = max(-self.ai_max_step_y, min(self.ai_max_step_y, y))

        print(f"[AI] clamped move x={x:.3f} y={y:.3f}")

        if abs(x) < 0.04 and abs(y) < 0.04:
            print("[AI] movement too small after clamp/deadzone")
            self.laser_off()
            return

        # Safer default: laser off while moving.
        self.laser_off()
        self.move_from_joystick(x, y)
        time.sleep(self.laser_reenable_delay)

        # TEMP SAFETY: keep laser off while tuning AI movement.
        # Re-enable this only after the movement is going where we expect.
        # self.laser_on()

    def choose_safe_target(self, cat_box, frame_w, frame_h):
        """
        cat_box is expected as:
            (x1, y1, x2, y2)

        Returns:
            (x, y) normalized to -1..1, or None if unsafe.
        """

        x1, y1, x2, y2 = cat_box

        cat_cx = (x1 + x2) / 2.0
        cat_cy = (y1 + y2) / 2.0
        cat_w = x2 - x1
        cat_h = y2 - y1

        if cat_w <= 0 or cat_h <= 0:
            print("[AI] invalid cat box")
            self.update_debug_target(None, None)
            return None

        if self.last_cat_center is not None:
            prev_x, prev_y = self.last_cat_center
            vx = cat_cx - prev_x
        else:
            vx = 0

        self.last_cat_center = (cat_cx, cat_cy)

        now = time.time()

        if abs(vx) > 8:
            direction_x = 1 if vx > 0 else -1
            self.last_ai_side = direction_x
            self.last_ai_side_change_time = now
        else:
            # Cat is mostly stationary. Hold the same side for a few seconds
            # instead of flipping left/right every AI tick.
            if now - self.last_ai_side_change_time > self.ai_side_hold_seconds:
                self.last_ai_side *= -1
                self.last_ai_side_change_time = now

            direction_x = self.last_ai_side

        # Aim farther away from the cat.
        target_x = cat_cx + direction_x * cat_w * self.ai_target_offset
        target_y = cat_cy + cat_h * 0.85

        # Build padded no-laser zone around the detected cat box.
        pad_x = cat_w * self.cat_box_padding
        pad_y = cat_h * self.cat_box_padding

        safe_x1 = x1 - pad_x
        safe_y1 = y1 - pad_y
        safe_x2 = x2 + pad_x
        safe_y2 = y2 + pad_y

        print(
            f"[AI] cat_box=({x1:.1f},{y1:.1f},{x2:.1f},{y2:.1f}) "
            f"safe_box=({safe_x1:.1f},{safe_y1:.1f},{safe_x2:.1f},{safe_y2:.1f}) "
            f"initial_target=({target_x:.1f},{target_y:.1f}) "
            f"direction_x={direction_x} vx={vx:.1f}"
        )

        # If target is still inside padded cat zone, push it farther sideways.
        if safe_x1 <= target_x <= safe_x2 and safe_y1 <= target_y <= safe_y2:
            if direction_x > 0:
                target_x = safe_x2 + cat_w * 0.50
            else:
                target_x = safe_x1 - cat_w * 0.50

            print(f"[AI] pushed target sideways to ({target_x:.1f},{target_y:.1f})")

        # Clamp target to frame bounds.
        target_x = max(0, min(frame_w - 1, target_x))
        target_y = max(0, min(frame_h - 1, target_y))

        print(
            f"[AI] clamped pixel target=({target_x:.1f},{target_y:.1f}) "
            f"frame=({frame_w}x{frame_h})"
        )

        # Final safety check after clamping.
        if safe_x1 <= target_x <= safe_x2 and safe_y1 <= target_y <= safe_y2:
            print("[AI] target still inside safe box after clamp")
            self.update_debug_target(None, (safe_x1, safe_y1, safe_x2, safe_y2))
            return None

        self.update_debug_target(
            (target_x, target_y),
            (safe_x1, safe_y1, safe_x2, safe_y2),
        )

        # Convert pixel target to normalized -1..1 joystick-like values.
        norm_x = ((target_x / frame_w) * 2.0) - 1.0
        norm_y = ((target_y / frame_h) * 2.0) - 1.0

        print(f"[AI] normalized target=({norm_x:.3f},{norm_y:.3f})")

        return norm_x, norm_y