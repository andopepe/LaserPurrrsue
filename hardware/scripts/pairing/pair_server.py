#!/usr/bin/env python3
import json
import os
import secrets
import sys
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, HTTPServer

from pairing_auth import is_trusted_device_record, is_valid_pair_token, pairing_not_expired
from pairing_store import ensure_pairings_db, find_device, load_json, save_json

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PAIRINGS_DB = os.path.join(SCRIPT_DIR, "runtime", "paired_devices.json")


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


class PairHandler(BaseHTTPRequestHandler):
    pairing_data = None

    def _json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _read_json_body(self):
        length = int(self.headers.get("Content-Length", "0"))
        if length <= 0:
            return None, ("empty_body", 400)

        try:
            raw = self.rfile.read(length)
            data = json.loads(raw.decode("utf-8"))
            return data, None
        except Exception:
            return None, ("invalid_json", 400)

    def do_GET(self):
        if self.path == "/health":
            return self._json(200, {
                "ok": True,
                "pi_id": self.pairing_data["pi_id"]
            })

        if self.path == "/pair-info":
            return self._json(200, {
                "pi_id": self.pairing_data["pi_id"],
                "local_hostname": self.pairing_data.get("local_hostname", ""),
                "tailscale_hostname": self.pairing_data.get("tailscale_hostname", ""),
                "local_ip": self.pairing_data.get("local_ip", ""),
                "tailscale_ip": self.pairing_data.get("tailscale_ip", ""),
                "pair_port": self.pairing_data["pair_port"],
                "expires_at": self.pairing_data["expires_at"]
            })

        if self.path == "/trusted":
            android_device_id = self.headers.get("X-Device-Id", "").strip()
            device_token = self.headers.get("X-Device-Token", "").strip()

            if not android_device_id or not device_token:
                return self._json(401, {
                    "ok": False,
                    "error": "missing_auth_headers"
                })

            db = ensure_pairings_db(PAIRINGS_DB)
            device = find_device(db, android_device_id)

            if not device:
                return self._json(403, {
                    "ok": False,
                    "error": "unknown_device"
                })

            if not is_trusted_device_record(device, android_device_id, device_token):
                return self._json(403, {
                    "ok": False,
                    "error": "invalid_device_auth"
                })

            device["last_seen_at"] = utc_now_iso()
            save_json(PAIRINGS_DB, db)

            return self._json(200, {
                "ok": True,
                "trusted": True,
                "pi_id": self.pairing_data["pi_id"]
            })

        return self._json(404, {"error": "not_found"})

    def do_POST(self):
        if self.path != "/pair":
            return self._json(404, {"error": "not_found"})

        data, err = self._read_json_body()
        if err:
            message, code = err
            return self._json(code, {"error": message})

        required = ["pair_token", "android_device_id", "android_name"]
        missing = [field for field in required if not data.get(field)]
        if missing:
            return self._json(400, {
                "error": "missing_fields",
                "fields": missing
            })

        if not pairing_not_expired(self.pairing_data["expires_at"]):
            return self._json(410, {"error": "pairing_expired"})

        if not is_valid_pair_token(
            self.pairing_data["pair_token"],
            data["pair_token"]
        ):
            return self._json(403, {"error": "invalid_token"})

        db = ensure_pairings_db(PAIRINGS_DB)
        device = find_device(db, data["android_device_id"])

        device_token = secrets.token_urlsafe(32)

        record = {
            "android_device_id": data["android_device_id"],
            "android_name": data["android_name"],
            "device_token": device_token,
            "paired_at": utc_now_iso(),
            "last_seen_at": utc_now_iso(),
            "pi_id": self.pairing_data["pi_id"],
            "trusted": True
        }

        if device:
            device.update(record)
        else:
            db["devices"].append(record)

        save_json(PAIRINGS_DB, db)

        return self._json(200, {
            "ok": True,
            "message": "paired",
            "pi_id": self.pairing_data["pi_id"],
            "local_hostname": self.pairing_data.get("local_hostname", ""),
            "tailscale_hostname": self.pairing_data.get("tailscale_hostname", ""),
            "local_ip": self.pairing_data.get("local_ip", ""),
            "tailscale_ip": self.pairing_data.get("tailscale_ip", ""),
            "port": self.pairing_data["pair_port"],
            "device_token": device_token
        })

    def log_message(self, format: str, *args) -> None:
        print("%s - - [%s] %s" % (
            self.client_address[0],
            self.log_date_time_string(),
            format % args
        ))


def main():
    if len(sys.argv) != 3:
        print(f"Usage: {sys.argv[0]} /path/to/pairing.json <port>")
        sys.exit(1)

    pairing_file = sys.argv[1]
    port = int(sys.argv[2])

    pairing_data = load_json(pairing_file, None)
    if not pairing_data:
        print("Could not load pairing file")
        sys.exit(1)

    PairHandler.pairing_data = pairing_data

    server = HTTPServer(("0.0.0.0", port), PairHandler)
    print(f"Pair server listening on 0.0.0.0:{port}")
    print("GET  /health")
    print("GET  /pair-info")
    print("GET  /trusted")
    print("POST /pair")
    server.serve_forever()


if __name__ == "__main__":
    main()