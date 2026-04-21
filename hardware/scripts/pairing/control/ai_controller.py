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
        get_servo_state=None,
    ):
        self.get_latest_frame = get_latest_frame
        self.detect_cats = detect_cats
        self.move_from_joystick = move_from_joystick
        self.laser_on = laser_on
        self.laser_off = laser_off
        self.set_debug_target = set_debug_target
        self.get_servo_state = get_servo_state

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
        # Extra padding around the detected cat/person box.
        # This makes the box larger for safety checks so the laser does not aim close to it.
        self.cat_box_padding = 0.05

        # How far away from the detected box the AI target should be placed.
        # Larger = farther away from the cat/person.
        self.ai_target_offset = 1.00

        # Max movement command sent to the existing joystick-style movement code.
        # Larger = more visible servo movement per AI tick.
        self.ai_max_step_x = 10.0
        self.ai_max_step_y = 10.0

        # Delay after servo movement before the laser is allowed back on.
        self.laser_reenable_delay = 0.18

        # How close to a servo limit counts as "at the limit".
        self.limit_margin_degrees = 1.0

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

        self.update_debug_target(None, None, None)
        self.laser_off()

    def set_enabled(self, enabled: bool):
        with self.lock:
            self.enabled = bool(enabled)

        if not enabled:
            self.update_debug_target(None, None, None)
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

    def update_debug_target(self, target_pixel=None, safe_box=None, laser_center=None):
        if self.set_debug_target is None:
            return

        try:
            self.set_debug_target(target_pixel, safe_box, laser_center)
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

            try:
                # Always run vision/debug targeting.
                # Only move servos / control laser when enabled is True.
                self.tick(allow_movement=enabled)
            except Exception as e:
                print(f"[AI] tick failed: {e}")
                self.update_debug_target(None, None, None)

                if enabled:
                    self.laser_off()

            time.sleep(delay)

    def tick(self, allow_movement=True):
        frame = self.get_latest_frame()

        if frame is None:
            print("[AI] no frame")
            self.update_debug_target(None, None, None)

            if allow_movement:
                self.laser_off()

            return

        frame_h, frame_w = frame.shape[:2]
        laser_center = (frame_w / 2.0, frame_h / 2.0)

        cats = self.detect_cats(frame)

        if not cats:
            print("[AI] no cat-like detections")
            self.update_debug_target(None, None, laser_center)

            if allow_movement:
                self.laser_off()

            return

        print(f"[AI] cat-like boxes={cats}")

        # Pick largest detected cat-like box.
        cat = max(
            cats,
            key=lambda box: (box[2] - box[0]) * (box[3] - box[1]),
        )

        target = self.choose_safe_target(cat, frame_w, frame_h)

        if target is None:
            print("[AI] no safe target")

            if allow_movement:
                self.laser_off()

            return

        x, y = target

        print(f"[AI] raw move x={x:.3f} y={y:.3f}")

        # If AI mode is off, stop here.
        # The debug stream still gets boxes / no-laser zone / laser center / AI target,
        # because choose_safe_target() already updated the debug target.
        if not allow_movement:
            print("[AI] preview only; movement disabled")
            return

        # Clamp AI movement speed.
        x = max(-self.ai_max_step_x, min(self.ai_max_step_x, x))
        y = max(-self.ai_max_step_y, min(self.ai_max_step_y, y))

        print(f"[AI] clamped move before limits x={x:.3f} y={y:.3f}")

        x, y, limit_blocked = self.limit_move_to_servo_range(x, y)

        if limit_blocked:
            print(f"[AI] move adjusted for servo limits x={x:.3f} y={y:.3f}")

        if abs(x) < 0.04 and abs(y) < 0.04:
            print("[AI] movement too small or blocked by servo limits")
            self.laser_off()
            return

        # Safer default: laser off while moving.
        self.laser_off()
        self.move_from_joystick(x, y)
        time.sleep(self.laser_reenable_delay)

        # Turn laser back on after movement.
        self.laser_on()

    def limit_move_to_servo_range(self, x, y):
        """
        Clamp or remove AI movement that would push the servos past safe limits.

        This mirrors the mapping in control_server.move_relative():

            mapped_x = dy
            mapped_y = -dx

            yaw_delta = mapped_x * RELATIVE_GAIN_DEGREES * gain
            pitch_delta = mapped_y * RELATIVE_GAIN_DEGREES * gain

        Which means:
            y controls yaw
            x controls pitch, inverted
        """
        if self.get_servo_state is None:
            return x, y, False

        try:
            state = self.get_servo_state()
        except Exception as e:
            print(f"[AI] failed to read servo state: {e}")
            return x, y, False

        current_pitch = float(state.get("pitch_angle", 90.0))
        current_yaw = float(state.get("yaw_angle", 90.0))

        pitch_min = float(state.get("pitch_min", 0.0))
        pitch_max = float(state.get("pitch_max", 180.0))
        yaw_min = float(state.get("yaw_min", 0.0))
        yaw_max = float(state.get("yaw_max", 180.0))

        relative_gain = float(state.get("relative_gain_degrees", 5.0))

        gain = max(abs(x), abs(y), 0.25)

        yaw_delta = y * relative_gain * gain
        pitch_delta = -x * relative_gain * gain

        original_x = x
        original_y = y

        # If already near a yaw limit, only allow movement back inward.
        if current_yaw <= yaw_min + self.limit_margin_degrees and yaw_delta < 0:
            y = 0.0
            yaw_delta = 0.0
        elif current_yaw >= yaw_max - self.limit_margin_degrees and yaw_delta > 0:
            y = 0.0
            yaw_delta = 0.0
        else:
            predicted_yaw = current_yaw + yaw_delta

            if predicted_yaw < yaw_min:
                allowed_delta = yaw_min - current_yaw
                if yaw_delta != 0:
                    scale = max(0.0, min(1.0, abs(allowed_delta / yaw_delta)))
                    y *= scale
                    yaw_delta = allowed_delta

            elif predicted_yaw > yaw_max:
                allowed_delta = yaw_max - current_yaw
                if yaw_delta != 0:
                    scale = max(0.0, min(1.0, abs(allowed_delta / yaw_delta)))
                    y *= scale
                    yaw_delta = allowed_delta

        # If already near a pitch limit, only allow movement back inward.
        if current_pitch <= pitch_min + self.limit_margin_degrees and pitch_delta < 0:
            x = 0.0
            pitch_delta = 0.0
        elif current_pitch >= pitch_max - self.limit_margin_degrees and pitch_delta > 0:
            x = 0.0
            pitch_delta = 0.0
        else:
            predicted_pitch = current_pitch + pitch_delta

            if predicted_pitch < pitch_min:
                allowed_delta = pitch_min - current_pitch
                if pitch_delta != 0:
                    scale = max(0.0, min(1.0, abs(allowed_delta / pitch_delta)))
                    x *= scale
                    pitch_delta = allowed_delta

            elif predicted_pitch > pitch_max:
                allowed_delta = pitch_max - current_pitch
                if pitch_delta != 0:
                    scale = max(0.0, min(1.0, abs(allowed_delta / pitch_delta)))
                    x *= scale
                    pitch_delta = allowed_delta

        changed = abs(x - original_x) > 0.001 or abs(y - original_y) > 0.001

        predicted_pitch = current_pitch + pitch_delta
        predicted_yaw = current_yaw + yaw_delta

        print(
            f"[AI LIMITS] current_pitch={current_pitch:.1f} current_yaw={current_yaw:.1f} "
            f"predicted_pitch={predicted_pitch:.1f} predicted_yaw={predicted_yaw:.1f} "
            f"pitch_range=({pitch_min:.1f},{pitch_max:.1f}) "
            f"yaw_range=({yaw_min:.1f},{yaw_max:.1f})"
        )

        return x, y, changed

    def choose_safe_target(self, cat_box, frame_w, frame_h):
        """
        cat_box is expected as:
            (x1, y1, x2, y2)

        Returns:
            (x, y) normalized joystick-like movement from -1..1.

        Important:
            The laser is assumed to currently be aimed at the center of the camera frame.
            So movement is calculated as:
                AI target - frame center
        """

        x1, y1, x2, y2 = cat_box

        cat_cx = (x1 + x2) / 2.0
        cat_cy = (y1 + y2) / 2.0
        cat_w = x2 - x1
        cat_h = y2 - y1

        laser_x = frame_w / 2.0
        laser_y = frame_h / 2.0
        laser_center = (laser_x, laser_y)

        if cat_w <= 0 or cat_h <= 0:
            print("[AI] invalid cat box")
            self.update_debug_target(None, None, laser_center)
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
            # Cat/person is mostly stationary. Hold the same side for a few seconds
            # instead of flipping left/right every AI tick.
            if now - self.last_ai_side_change_time > self.ai_side_hold_seconds:
                self.last_ai_side *= -1
                self.last_ai_side_change_time = now

            direction_x = self.last_ai_side

        # Aim farther away from the detected cat/person.
        target_x = cat_cx + direction_x * cat_w * self.ai_target_offset
        target_y = cat_cy + cat_h * 0.85

        # Build padded no-laser zone around the detected box.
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
            f"laser_center=({laser_x:.1f},{laser_y:.1f}) "
            f"direction_x={direction_x} vx={vx:.1f}"
        )

        # If target is still inside padded box, push it farther sideways.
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
            self.update_debug_target(
                target_pixel=None,
                safe_box=(safe_x1, safe_y1, safe_x2, safe_y2),
                laser_center=laser_center,
            )
            return None

        # The laser is assumed to be aimed at the center of the camera frame.
        # Movement is based on target offset from frame center.
        norm_x = (target_x - laser_x) / laser_x
        norm_y = (target_y - laser_y) / laser_y

        norm_x = max(-1.0, min(1.0, norm_x))
        norm_y = max(-1.0, min(1.0, norm_y))

        self.update_debug_target(
            target_pixel=(target_x, target_y),
            safe_box=(safe_x1, safe_y1, safe_x2, safe_y2),
            laser_center=laser_center,
        )

        print(
            f"[AI] laser_center=({laser_x:.1f},{laser_y:.1f}) "
            f"target=({target_x:.1f},{target_y:.1f}) "
            f"move=({norm_x:.3f},{norm_y:.3f})"
        )

        return norm_x, norm_y