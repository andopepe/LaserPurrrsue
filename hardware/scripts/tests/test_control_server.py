"""Tests for control_server module."""

import io
import json
import math
import struct
from unittest.mock import MagicMock, patch

import pytest

from control_server import (
	MSG_LASER,
	MSG_MOTOR,
	ControlHandler,
	aim_at,
	is_trusted_device,
	joystick_to_xy,
	move_joystick,
	send_laser_command,
	send_motor_command,
	signed_axis_to_motor,
	start_recording,
	stop_recording,
	LASER_STATE,
	MAX_RPM,
	MAX_STEPS_AIM,
	MAX_STEPS_JOYSTICK,
	MIN_RPM,
	RECORD_STATE,
)


# ---------------------------------------------------------------------------
# Protocol constants
# ---------------------------------------------------------------------------
class TestProtocolConstants:
	def test_msg_motor_value(self):
		assert MSG_MOTOR == 0x01

	def test_msg_laser_value(self):
		assert MSG_LASER == 0x02


# ---------------------------------------------------------------------------
# is_trusted_device
# ---------------------------------------------------------------------------
class TestIsTrustedDevice:
	@patch("control_server.load_json")
	def test_trusted_device_found(self, mock_load):
		mock_load.return_value = {
			"devices": [
				{
					"android_device_id": "dev-1",
					"device_token": "tok-1",
					"trusted": True,
				}
			]
		}
		assert is_trusted_device("dev-1", "tok-1") is True

	@patch("control_server.load_json")
	def test_unknown_device(self, mock_load):
		mock_load.return_value = {"devices": []}
		assert is_trusted_device("dev-1", "tok-1") is False

	@patch("control_server.load_json")
	def test_wrong_token(self, mock_load):
		mock_load.return_value = {
			"devices": [
				{
					"android_device_id": "dev-1",
					"device_token": "tok-1",
					"trusted": True,
				}
			]
		}
		assert is_trusted_device("dev-1", "wrong-token") is False

	@patch("control_server.load_json")
	def test_untrusted_device(self, mock_load):
		mock_load.return_value = {
			"devices": [
				{
					"android_device_id": "dev-1",
					"device_token": "tok-1",
					"trusted": False,
				}
			]
		}
		assert is_trusted_device("dev-1", "tok-1") is False

	@patch("control_server.load_json")
	def test_missing_fields(self, mock_load):
		mock_load.return_value = {
			"devices": [{"android_device_id": "dev-1"}]
		}
		assert is_trusted_device("dev-1", "tok-1") is False


# ---------------------------------------------------------------------------
# joystick_to_xy
# ---------------------------------------------------------------------------
class TestJoystickToXy:
	def test_zero_degrees(self):
		x, y = joystick_to_xy(0.0, 1.0)
		assert x == pytest.approx(1.0, abs=1e-9)
		assert y == pytest.approx(0.0, abs=1e-9)

	def test_90_degrees(self):
		x, y = joystick_to_xy(90.0, 1.0)
		assert x == pytest.approx(0.0, abs=1e-9)
		assert y == pytest.approx(1.0, abs=1e-9)

	def test_180_degrees(self):
		x, y = joystick_to_xy(180.0, 1.0)
		assert x == pytest.approx(-1.0, abs=1e-9)
		assert y == pytest.approx(0.0, abs=1e-9)

	def test_270_degrees(self):
		x, y = joystick_to_xy(270.0, 1.0)
		assert x == pytest.approx(0.0, abs=1e-9)
		assert y == pytest.approx(-1.0, abs=1e-9)

	def test_half_magnitude(self):
		x, y = joystick_to_xy(0.0, 0.5)
		assert x == pytest.approx(0.5, abs=1e-9)
		assert y == pytest.approx(0.0, abs=1e-9)

	def test_zero_magnitude(self):
		x, y = joystick_to_xy(45.0, 0.0)
		assert x == pytest.approx(0.0, abs=1e-9)
		assert y == pytest.approx(0.0, abs=1e-9)

	def test_45_degrees(self):
		x, y = joystick_to_xy(45.0, 1.0)
		expected = math.sqrt(2) / 2
		assert x == pytest.approx(expected, abs=1e-9)
		assert y == pytest.approx(expected, abs=1e-9)


# ---------------------------------------------------------------------------
# signed_axis_to_motor
# ---------------------------------------------------------------------------
class TestSignedAxisToMotor:
	def test_zero_returns_none(self):
		assert signed_axis_to_motor(0.0) is None

	def test_below_deadzone_returns_none(self):
		assert signed_axis_to_motor(0.05) is None
		assert signed_axis_to_motor(-0.05) is None

	def test_positive_direction(self):
		result = signed_axis_to_motor(0.5)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 1

	def test_negative_direction(self):
		result = signed_axis_to_motor(-0.5)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 0

	def test_full_positive(self):
		result = signed_axis_to_motor(1.0)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 1
		assert rpm == MAX_RPM
		assert steps == MAX_STEPS_JOYSTICK

	def test_full_negative(self):
		result = signed_axis_to_motor(-1.0)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 0
		assert rpm == MAX_RPM
		assert steps == MAX_STEPS_JOYSTICK

	def test_rpm_scales_with_magnitude(self):
		result_low = signed_axis_to_motor(0.2)
		result_high = signed_axis_to_motor(0.9)
		assert result_low is not None and result_high is not None
		assert result_low[1] < result_high[1]  # rpm scales up

	def test_steps_at_least_one(self):
		# Just above deadzone
		result = signed_axis_to_motor(0.09)
		assert result is not None
		_, _, steps = result
		assert steps >= 1

	def test_clamps_above_one(self):
		result = signed_axis_to_motor(5.0)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 1
		assert rpm == MAX_RPM

	def test_clamps_below_negative_one(self):
		result = signed_axis_to_motor(-5.0)
		assert result is not None
		direction, rpm, steps = result
		assert direction == 0
		assert rpm == MAX_RPM


# ---------------------------------------------------------------------------
# send_motor_command  (mocked socket)
# ---------------------------------------------------------------------------
class TestSendMotorCommand:
	@patch("control_server.socket.create_connection")
	def test_builds_correct_payload(self, mock_conn):
		mock_socket = MagicMock()
		mock_socket.recv.return_value = b"DONE"
		mock_conn.return_value.__enter__ = MagicMock(return_value=mock_socket)
		mock_conn.return_value.__exit__ = MagicMock(return_value=False)

		result = send_motor_command(motor_id=0, direction=1, rpm=600, steps=10)

		assert result is True
		sent = mock_socket.sendall.call_args[0][0]
		assert sent[0] == MSG_MOTOR
		motor_id, direction, rpm, steps = struct.unpack("<BBII", sent[1:])
		assert motor_id == 0
		assert direction == 1
		assert rpm == 600
		assert steps == 10

	@patch("control_server.socket.create_connection")
	def test_returns_false_on_nack(self, mock_conn):
		mock_socket = MagicMock()
		mock_socket.recv.return_value = b"FAIL"
		mock_conn.return_value.__enter__ = MagicMock(return_value=mock_socket)
		mock_conn.return_value.__exit__ = MagicMock(return_value=False)

		result = send_motor_command(motor_id=1, direction=0, rpm=100, steps=5)
		assert result is False


# ---------------------------------------------------------------------------
# send_laser_command  (mocked socket)
# ---------------------------------------------------------------------------
class TestSendLaserCommand:
	@patch("control_server.socket.create_connection")
	def test_laser_on_payload(self, mock_conn):
		mock_socket = MagicMock()
		mock_socket.recv.return_value = b"DONE"
		mock_conn.return_value.__enter__ = MagicMock(return_value=mock_socket)
		mock_conn.return_value.__exit__ = MagicMock(return_value=False)

		result = send_laser_command(True)

		assert result is True
		sent = mock_socket.sendall.call_args[0][0]
		assert sent[0] == MSG_LASER
		assert struct.unpack("<B", sent[1:])[0] == 1

	@patch("control_server.socket.create_connection")
	def test_laser_off_payload(self, mock_conn):
		mock_socket = MagicMock()
		mock_socket.recv.return_value = b"DONE"
		mock_conn.return_value.__enter__ = MagicMock(return_value=mock_socket)
		mock_conn.return_value.__exit__ = MagicMock(return_value=False)

		result = send_laser_command(False)

		assert result is True
		sent = mock_socket.sendall.call_args[0][0]
		assert sent[0] == MSG_LASER
		assert struct.unpack("<B", sent[1:])[0] == 0


# ---------------------------------------------------------------------------
# Recording state
# ---------------------------------------------------------------------------
class TestRecording:
	def test_start_recording(self):
		RECORD_STATE["recording"] = False
		start_recording()
		assert RECORD_STATE["recording"] is True

	def test_stop_recording(self):
		RECORD_STATE["recording"] = True
		stop_recording()
		assert RECORD_STATE["recording"] is False


# ---------------------------------------------------------------------------
# move_joystick  (integration with mocked motor commands)
# ---------------------------------------------------------------------------
class TestMoveJoystick:
	@patch("control_server.send_motor_command", return_value=True)
	def test_full_right(self, mock_motor):
		move_joystick(angle_deg=0.0, magnitude=1.0)
		# At 0 degrees: x=1.0, y=0.0 → only motor 0 should fire
		calls = mock_motor.call_args_list
		motor_ids = [c.kwargs.get("motor_id", c[1] if len(c[1]) > 0 else None) for c in calls]
		assert any(
			c.kwargs.get("motor_id") == 0 or (c[0] and c[0][0] == 0)
			for c in calls
		)

	@patch("control_server.send_motor_command", return_value=True)
	def test_full_up(self, mock_motor):
		move_joystick(angle_deg=90.0, magnitude=1.0)
		# At 90 degrees: x≈0, y=1.0 → only motor 1 should fire
		calls = mock_motor.call_args_list
		assert len(calls) >= 1

	@patch("control_server.send_motor_command", return_value=True)
	def test_zero_magnitude_no_commands(self, mock_motor):
		move_joystick(angle_deg=45.0, magnitude=0.0)
		mock_motor.assert_not_called()


# ---------------------------------------------------------------------------
# aim_at  (integration with mocked motor commands)
# ---------------------------------------------------------------------------
class TestAimAt:
	@patch("control_server.send_motor_command", return_value=True)
	def test_center_no_movement(self, mock_motor):
		"""Aiming at center (0.5, 0.5) should produce near-zero dx/dy."""
		aim_at(x=0.5, y=0.5, speed=0.5)
		# dx and dy are both 0.0, below the 0.04 threshold
		mock_motor.assert_not_called()

	@patch("control_server.send_motor_command", return_value=True)
	def test_far_right(self, mock_motor):
		aim_at(x=1.0, y=0.5, speed=0.5)
		# dx = 1.0, dy = 0.0 → motor 0 fires, motor 1 doesn't
		assert mock_motor.call_count >= 1

	@patch("control_server.send_motor_command", return_value=True)
	def test_clamps_inputs(self, mock_motor):
		"""Out-of-range values should be clamped."""
		aim_at(x=5.0, y=-2.0, speed=10.0)
		# Should not raise; values clamped to [0,1]
		assert mock_motor.call_count >= 1


# ---------------------------------------------------------------------------
# ControlHandler HTTP tests
# ---------------------------------------------------------------------------
from typing import Optional, Union


def _make_control_handler(
	method: str,
	path: str,
	body: Optional[dict] = None,
	headers: Optional[dict] = None,
):
	"""Build a ControlHandler wired to in-memory I/O for testing."""
	body_bytes = b""
	if body is not None:
		body_bytes = json.dumps(body).encode("utf-8")

	request_line = f"{method} {path} HTTP/1.1\r\n"
	hdr_lines = f"Host: localhost\r\nContent-Length: {len(body_bytes)}\r\n"
	if headers:
		for k, v in headers.items():
			hdr_lines += f"{k}: {v}\r\n"
	raw_request = (request_line + hdr_lines + "\r\n").encode("utf-8") + body_bytes

	rfile = io.BytesIO(raw_request)
	wfile = io.BytesIO()

	handler = ControlHandler.__new__(ControlHandler)
	handler.rfile = rfile
	handler.wfile = wfile
	handler.client_address = ("127.0.0.1", 9999)
	handler.requestline = f"{method} {path} HTTP/1.1"
	handler.command = method
	handler.path = path
	handler.request_version = "HTTP/1.1"
	handler.close_connection = True

	rfile.readline()  # skip request line
	from email.parser import Parser
	header_text = ""
	while True:
		line = rfile.readline().decode("utf-8")
		if line in ("\r\n", "\n", ""):
			break
		header_text += line
	handler.headers = Parser().parsestr(header_text)

	handler.log_message = lambda fmt, *args: None
	return handler, wfile


def _parse_control_response(wfile: io.BytesIO) -> "tuple[int, Union[dict, bytes]]":
	wfile.seek(0)
	raw = wfile.read()
	text = raw.decode("utf-8", errors="replace")

	status_line = text.split("\r\n")[0]
	status_code = int(status_line.split(" ")[1])

	body_str = text.split("\r\n\r\n", 1)[1]
	try:
		body = json.loads(body_str)
	except json.JSONDecodeError:
		body = body_str
	return status_code, body


class TestControlHealthEndpoint:
	def test_returns_ok(self):
		handler, wfile = _make_control_handler("GET", "/health")
		handler.do_GET()
		code, body = _parse_control_response(wfile)

		assert code == 200
		assert body["ok"] is True
		assert body["service"] == "control"


class TestControlAuth:
	def test_missing_headers_returns_401(self):
		handler, wfile = _make_control_handler("POST", "/control/joystick", body={})
		handler.do_POST()
		code, body = _parse_control_response(wfile)
		assert code == 401

	@patch("control_server.is_trusted_device", return_value=False)
	def test_invalid_auth_returns_403(self, _):
		handler, wfile = _make_control_handler(
			"POST", "/control/joystick",
			body={},
			headers={"X-Device-Id": "dev-1", "X-Device-Token": "bad"}
		)
		handler.do_POST()
		code, body = _parse_control_response(wfile)
		assert code == 403


class TestControlJoystick:
	@patch("control_server.move_joystick")
	@patch("control_server.is_trusted_device", return_value=True)
	def test_joystick_endpoint(self, mock_auth, mock_move):
		handler, wfile = _make_control_handler(
			"POST", "/control/joystick",
			body={"angleDeg": 45.0, "magnitude": 0.8},
			headers={"X-Device-Id": "d1", "X-Device-Token": "t1"}
		)
		handler.do_POST()
		code, body = _parse_control_response(wfile)

		assert code == 200
		assert body["ok"] is True
		mock_move.assert_called_once()


class TestControlLaser:
	@patch("control_server.set_laser")
	@patch("control_server.is_trusted_device", return_value=True)
	def test_laser_on(self, mock_auth, mock_set_laser):
		handler, wfile = _make_control_handler(
			"POST", "/control/laser",
			body={"on": True},
			headers={"X-Device-Id": "d1", "X-Device-Token": "t1"}
		)
		handler.do_POST()
		code, body = _parse_control_response(wfile)

		assert code == 200
		assert body["ok"] is True
		mock_set_laser.assert_called_once_with(True)


class TestControlNotFound:
	@patch("control_server.is_trusted_device", return_value=True)
	def test_unknown_post_path(self, _):
		handler, wfile = _make_control_handler(
			"POST", "/control/nonexistent",
			body={},
			headers={"X-Device-Id": "d1", "X-Device-Token": "t1"}
		)
		handler.do_POST()
		code, body = _parse_control_response(wfile)
		assert code == 404

	def test_unknown_get_path(self):
		handler, wfile = _make_control_handler("GET", "/nonexistent")
		handler.do_GET()
		code, body = _parse_control_response(wfile)
		assert code == 404
