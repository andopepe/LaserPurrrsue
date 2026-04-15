"""Tests for pair_server module (PairHandler HTTP handler)."""

import io
import json
from datetime import datetime, timedelta, timezone
from unittest.mock import MagicMock, patch

import pytest

from pair_server import PairHandler, utc_now_iso


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------
from typing import Optional


def _make_handler(
	method: str,
	path: str,
	body: Optional[dict] = None,
	headers: Optional[dict] = None,
	pairing_data: Optional[dict] = None,
):
	"""Build a PairHandler wired to in-memory I/O for testing."""
	if pairing_data is None:
		pairing_data = {
			"pi_id": "pi-test-001",
			"pair_token": "secret-token",
			"pair_port": 5555,
			"expires_at": (datetime.now(timezone.utc) + timedelta(hours=1)).isoformat(),
			"local_hostname": "pi.local",
			"tailscale_hostname": "pi.ts",
			"local_ip": "192.168.1.100",
			"tailscale_ip": "100.64.0.1",
		}

	body_bytes = b""
	if body is not None:
		body_bytes = json.dumps(body).encode("utf-8")

	# Build raw HTTP request in rfile
	request_line = f"{method} {path} HTTP/1.1\r\n"
	hdr_lines = f"Host: localhost\r\nContent-Length: {len(body_bytes)}\r\n"
	if headers:
		for k, v in headers.items():
			hdr_lines += f"{k}: {v}\r\n"
	raw_request = (request_line + hdr_lines + "\r\n").encode("utf-8") + body_bytes

	rfile = io.BytesIO(raw_request)
	wfile = io.BytesIO()

	# Patch __init__ so BaseHTTPRequestHandler doesn't try to use sockets
	PairHandler.pairing_data = pairing_data

	handler = PairHandler.__new__(PairHandler)
	handler.rfile = rfile
	handler.wfile = wfile
	handler.client_address = ("127.0.0.1", 9999)
	handler.requestline = f"{method} {path} HTTP/1.1"
	handler.command = method
	handler.path = path
	handler.request_version = "HTTP/1.1"
	handler.close_connection = True

	# Parse headers from the rfile to set handler.headers
	# Skip the request line first
	rfile.readline()
	from http.client import HTTPMessage
	from email.parser import Parser
	header_text = ""
	while True:
		line = rfile.readline().decode("utf-8")
		if line == "\r\n" or line == "\n" or line == "":
			break
		header_text += line
	handler.headers = Parser().parsestr(header_text)

	# Suppress log output
	handler.log_message = lambda fmt, *args: None

	return handler, wfile


def _parse_response(wfile: io.BytesIO) -> "tuple[int, dict]":
	"""Parse the response status code and JSON body from wfile."""
	wfile.seek(0)
	raw = wfile.read().decode("utf-8")

	# Parse status line
	status_line = raw.split("\r\n")[0]
	status_code = int(status_line.split(" ")[1])

	# Parse body (after the blank line)
	body_str = raw.split("\r\n\r\n", 1)[1]
	body = json.loads(body_str)

	return status_code, body


# ---------------------------------------------------------------------------
# utc_now_iso
# ---------------------------------------------------------------------------
class TestUtcNowIso:
	def test_returns_iso_string(self):
		result = utc_now_iso()
		# Should be parseable as ISO datetime
		dt = datetime.fromisoformat(result)
		assert dt.tzinfo is not None

	def test_is_utc(self):
		result = utc_now_iso()
		assert "+00:00" in result


# ---------------------------------------------------------------------------
# GET /health
# ---------------------------------------------------------------------------
class TestHealthEndpoint:
	def test_returns_ok(self):
		handler, wfile = _make_handler("GET", "/health")
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 200
		assert body["ok"] is True
		assert body["pi_id"] == "pi-test-001"


# ---------------------------------------------------------------------------
# GET /pair-info
# ---------------------------------------------------------------------------
class TestPairInfoEndpoint:
	def test_returns_pairing_data(self):
		handler, wfile = _make_handler("GET", "/pair-info")
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 200
		assert body["pi_id"] == "pi-test-001"
		assert body["pair_port"] == 5555
		assert body["local_hostname"] == "pi.local"
		assert body["tailscale_hostname"] == "pi.ts"
		assert body["local_ip"] == "192.168.1.100"
		assert body["tailscale_ip"] == "100.64.0.1"
		assert "expires_at" in body


# ---------------------------------------------------------------------------
# GET /trusted
# ---------------------------------------------------------------------------
class TestTrustedEndpoint:
	def test_missing_headers_returns_401(self):
		handler, wfile = _make_handler("GET", "/trusted")
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 401
		assert body["error"] == "missing_auth_headers"

	@patch("pair_server.ensure_pairings_db")
	@patch("pair_server.find_device", return_value=None)
	def test_unknown_device_returns_403(self, mock_find, mock_db):
		mock_db.return_value = {"devices": []}
		handler, wfile = _make_handler(
			"GET", "/trusted",
			headers={"X-Device-Id": "dev-123", "X-Device-Token": "tok-abc"}
		)
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 403
		assert body["error"] == "unknown_device"

	@patch("pair_server.save_json")
	@patch("pair_server.find_device")
	@patch("pair_server.ensure_pairings_db")
	@patch("pair_server.is_trusted_device_record", return_value=True)
	def test_trusted_device_returns_200(self, mock_trusted, mock_db, mock_find, mock_save):
		device = {"android_device_id": "dev-123", "device_token": "tok-abc", "trusted": True}
		mock_db.return_value = {"devices": [device]}
		mock_find.return_value = device

		handler, wfile = _make_handler(
			"GET", "/trusted",
			headers={"X-Device-Id": "dev-123", "X-Device-Token": "tok-abc"}
		)
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 200
		assert body["ok"] is True
		assert body["trusted"] is True

	@patch("pair_server.save_json")
	@patch("pair_server.find_device")
	@patch("pair_server.ensure_pairings_db")
	@patch("pair_server.is_trusted_device_record", return_value=False)
	def test_invalid_auth_returns_403(self, mock_trusted, mock_db, mock_find, mock_save):
		device = {"android_device_id": "dev-123", "device_token": "wrong", "trusted": True}
		mock_db.return_value = {"devices": [device]}
		mock_find.return_value = device

		handler, wfile = _make_handler(
			"GET", "/trusted",
			headers={"X-Device-Id": "dev-123", "X-Device-Token": "tok-abc"}
		)
		handler.do_GET()
		code, body = _parse_response(wfile)

		assert code == 403
		assert body["error"] == "invalid_device_auth"


# ---------------------------------------------------------------------------
# GET /unknown  (404)
# ---------------------------------------------------------------------------
class TestUnknownGetEndpoint:
	def test_returns_404(self):
		handler, wfile = _make_handler("GET", "/nonexistent")
		handler.do_GET()
		code, body = _parse_response(wfile)
		assert code == 404


# ---------------------------------------------------------------------------
# POST /pair
# ---------------------------------------------------------------------------
class TestPairEndpoint:
	def test_wrong_path_returns_404(self):
		handler, wfile = _make_handler("POST", "/wrong", body={})
		handler.do_POST()
		code, body = _parse_response(wfile)
		assert code == 404

	def test_empty_body_returns_400(self):
		handler, wfile = _make_handler("POST", "/pair")
		handler.do_POST()
		code, body = _parse_response(wfile)
		assert code == 400

	def test_missing_required_fields(self):
		handler, wfile = _make_handler(
			"POST", "/pair",
			body={"pair_token": "secret-token"}
		)
		handler.do_POST()
		code, body = _parse_response(wfile)

		assert code == 400
		assert body["error"] == "missing_fields"
		assert "android_device_id" in body["fields"]
		assert "android_name" in body["fields"]

	def test_expired_pairing_returns_410(self):
		expired_data = {
			"pi_id": "pi-test-001",
			"pair_token": "secret-token",
			"pair_port": 5555,
			"expires_at": (datetime.now(timezone.utc) - timedelta(hours=1)).isoformat(),
		}
		handler, wfile = _make_handler(
			"POST", "/pair",
			body={
				"pair_token": "secret-token",
				"android_device_id": "dev-123",
				"android_name": "My Phone",
			},
			pairing_data=expired_data,
		)
		handler.do_POST()
		code, body = _parse_response(wfile)

		assert code == 410
		assert body["error"] == "pairing_expired"

	def test_invalid_token_returns_403(self):
		handler, wfile = _make_handler(
			"POST", "/pair",
			body={
				"pair_token": "wrong-token",
				"android_device_id": "dev-123",
				"android_name": "My Phone",
			},
		)
		handler.do_POST()
		code, body = _parse_response(wfile)

		assert code == 403
		assert body["error"] == "invalid_token"

	@patch("pair_server.save_json")
	@patch("pair_server.find_device", return_value=None)
	@patch("pair_server.ensure_pairings_db", return_value={"devices": []})
	def test_successful_new_pairing(self, mock_db, mock_find, mock_save):
		handler, wfile = _make_handler(
			"POST", "/pair",
			body={
				"pair_token": "secret-token",
				"android_device_id": "dev-123",
				"android_name": "My Phone",
			},
		)
		handler.do_POST()
		code, body = _parse_response(wfile)

		assert code == 200
		assert body["ok"] is True
		assert body["message"] == "paired"
		assert body["pi_id"] == "pi-test-001"
		assert "device_token" in body
		assert len(body["device_token"]) > 0

	@patch("pair_server.save_json")
	@patch("pair_server.find_device")
	@patch("pair_server.ensure_pairings_db")
	def test_successful_re_pairing(self, mock_db, mock_find, mock_save):
		existing = {
			"android_device_id": "dev-123",
			"device_token": "old-token",
			"trusted": True,
		}
		mock_db.return_value = {"devices": [existing]}
		mock_find.return_value = existing

		handler, wfile = _make_handler(
			"POST", "/pair",
			body={
				"pair_token": "secret-token",
				"android_device_id": "dev-123",
				"android_name": "My Phone Updated",
			},
		)
		handler.do_POST()
		code, body = _parse_response(wfile)

		assert code == 200
		assert body["ok"] is True
		# Existing record should have been updated in place
		assert existing["android_name"] == "My Phone Updated"
		assert existing["device_token"] != "old-token"  # new token generated
