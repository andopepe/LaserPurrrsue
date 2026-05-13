import threading
import time

import cv2


class CatVision:
    def __init__(
        self,
        model_path="yolov8n.pt",
        stream_url="rtsp://127.0.0.1:8554/cam",
        confidence=0.25,
        imgsz=640,
    ):
        self.model_path = model_path
        self.stream_url = stream_url
        self.confidence = confidence
        self.imgsz = imgsz

        self.model = None
        self.capture = None

        self.lock = threading.Lock()
        self.latest_frame = None
        self.latest_detections = []
        self.latest_ai_target = None
        self.latest_ai_safe_box = None
        self.latest_laser_center = None

        self.running = False
        self.thread = None

    def start(self):
        from ultralytics import YOLO

        print("[AI VISION] loading YOLO model")
        self.model = YOLO(self.model_path)

        print(f"[AI VISION] opening stream: {self.stream_url}")
        self.capture = cv2.VideoCapture(self.stream_url)

        if not self.capture.isOpened():
            raise RuntimeError(f"Could not open stream: {self.stream_url}")

        self.running = True
        self.thread = threading.Thread(
            target=self._capture_loop,
            daemon=True,
            name="CatVisionCaptureLoop",
        )
        self.thread.start()

        print("[AI VISION] ready")

    def stop(self):
        self.running = False

        if self.thread is not None:
            self.thread.join(timeout=1.0)

        if self.capture is not None:
            try:
                self.capture.release()
            except Exception as e:
                print(f"[AI VISION] stream release failed: {e}")

        print("[AI VISION] stopped")

    def _capture_loop(self):
        while self.running:
            try:
                ok, frame_bgr = self.capture.read()

                if not ok or frame_bgr is None:
                    print("[AI VISION] stream read failed")
                    time.sleep(0.25)
                    continue

                # Keep frames as BGR because OpenCV drawing/JPEG encoding expects BGR.
                with self.lock:
                    self.latest_frame = frame_bgr

            except Exception as e:
                print(f"[AI VISION] capture failed: {e}")
                time.sleep(0.25)

    def get_latest_frame(self):
        with self.lock:
            if self.latest_frame is None:
                return None

            return self.latest_frame.copy()

    def set_ai_debug_target(self, target_pixel=None, safe_box=None, laser_center=None):
        """
        Stores the AI controller's chosen target so the debug stream can draw it.

        target_pixel:
            (x, y) or None

        safe_box:
            (x1, y1, x2, y2) padded no-laser zone or None

        laser_center:
            (x, y) where the laser is assumed to currently be aimed.
        """
        with self.lock:
            self.latest_ai_target = target_pixel
            self.latest_ai_safe_box = safe_box
            self.latest_laser_center = laser_center

    def detect_cats(self, frame):
        """
        Returns boxes that should be treated as safety zones.

        YOLO sometimes labels a partially visible cat head/ears as "bird",
        so for now we treat "cat", "bird", and "person" as cat-like safety zones.
        """
        detections = self.detect_objects(frame)

        cat_like_classes = {"cat", "bird", "person", "dog"}

        cat_like = [
            detection
            for detection in detections
            if detection["class_name"] in cat_like_classes
        ]

        if cat_like:
            labels = ", ".join(
                f"{d['class_name']}:{d['confidence']:.2f}"
                for d in cat_like
            )
            print(f"[AI VISION] cat_like_detected={len(cat_like)} labels={labels}")

        return [detection["box"] for detection in cat_like]

    def detect_objects(self, frame):
        if frame is None or self.model is None:
            return []

        try:
            results = self.model.predict(
                source=frame,
                conf=self.confidence,
                imgsz=self.imgsz,
                verbose=False,
            )
        except Exception as e:
            print(f"[AI VISION] YOLO predict failed: {e}")
            return []

        detections = []

        for result in results:
            if result.boxes is None:
                continue

            names = result.names

            for box in result.boxes:
                cls_id = int(box.cls[0].item())
                class_name = str(names.get(cls_id, "")).lower()
                confidence = float(box.conf[0].item())
                x1, y1, x2, y2 = box.xyxy[0].tolist()

                detections.append(
                    {
                        "class_id": cls_id,
                        "class_name": class_name,
                        "confidence": confidence,
                        "box": (float(x1), float(y1), float(x2), float(y2)),
                    }
                )

        with self.lock:
            self.latest_detections = detections

        if detections:
            summary = ", ".join(
                f"{d['class_name']}:{d['confidence']:.2f}"
                for d in detections[:8]
            )
            print(f"[AI VISION] detections={summary}")

        return detections

    def get_debug_jpeg(self):
        with self.lock:
            if self.latest_frame is None:
                return None

            frame = self.latest_frame.copy()
            detections = list(self.latest_detections)
            ai_target = self.latest_ai_target
            ai_safe_box = self.latest_ai_safe_box
            laser_center = self.latest_laser_center

        cat_like_classes = {"cat", "bird", "person"}

        # Draw all YOLO detections.
        # Cat-like detections get thicker boxes because those are used as safety zones.
        for detection in detections:
            x1, y1, x2, y2 = detection["box"]
            class_name = detection["class_name"]
            confidence = detection["confidence"]

            x1 = int(x1)
            y1 = int(y1)
            x2 = int(x2)
            y2 = int(y2)

            label = f"{class_name} {confidence:.2f}"
            thickness = 3 if class_name in cat_like_classes else 2

            cv2.rectangle(
                frame,
                (x1, y1),
                (x2, y2),
                (0, 255, 0),
                thickness,
            )

            cv2.putText(
                frame,
                label,
                (x1, max(20, y1 - 8)),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.65,
                (0, 255, 0),
                2,
                cv2.LINE_AA,
            )

        # Draw the padded no-laser zone used by the AI controller.
        if ai_safe_box is not None:
            sx1, sy1, sx2, sy2 = ai_safe_box
            sx1 = int(sx1)
            sy1 = int(sy1)
            sx2 = int(sx2)
            sy2 = int(sy2)

            cv2.rectangle(
                frame,
                (sx1, sy1),
                (sx2, sy2),
                (0, 165, 255),
                2,
            )

            cv2.putText(
                frame,
                "NO LASER ZONE",
                (sx1, max(20, sy1 - 8)),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.65,
                (0, 165, 255),
                2,
                cv2.LINE_AA,
            )

        # Draw where the laser is assumed to currently be aimed.
        if laser_center is not None:
            lx, ly = laser_center
            lx = int(lx)
            ly = int(ly)

            cv2.circle(frame, (lx, ly), 8, (255, 255, 0), -1)
            cv2.circle(frame, (lx, ly), 16, (255, 255, 0), 2)

            cv2.line(frame, (lx - 20, ly), (lx + 20, ly), (255, 255, 0), 2)
            cv2.line(frame, (lx, ly - 20), (lx, ly + 20), (255, 255, 0), 2)

            cv2.putText(
                frame,
                "LASER CENTER",
                (lx + 14, max(20, ly - 14)),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.65,
                (255, 255, 0),
                2,
                cv2.LINE_AA,
            )

        # Draw the exact point the AI wants to move toward.
        if ai_target is not None:
            tx, ty = ai_target
            tx = int(tx)
            ty = int(ty)

            cv2.circle(frame, (tx, ty), 10, (255, 0, 255), -1)
            cv2.circle(frame, (tx, ty), 18, (255, 0, 255), 3)

            cv2.line(frame, (tx - 25, ty), (tx + 25, ty), (255, 0, 255), 2)
            cv2.line(frame, (tx, ty - 25), (tx, ty + 25), (255, 0, 255), 2)

            cv2.putText(
                frame,
                "AI TARGET",
                (tx + 14, max(20, ty - 14)),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.7,
                (255, 0, 255),
                2,
                cv2.LINE_AA,
            )

        ok, encoded = cv2.imencode(".jpg", frame)

        if not ok:
            return None

        return encoded.tobytes()