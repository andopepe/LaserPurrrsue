"""Tests for pairing_auth module."""

from datetime import datetime, timedelta, timezone
from unittest.mock import patch

import pytest

from pairing_auth import (
	is_trusted_device_record,
	is_valid_pair_token,
	parse_iso,
	pairing_not_expired,
	utc_now,
)


# ---------------------------------------------------------------------------
# utc_now
# ---------------------------------------------------------------------------
class TestUtcNow:
	def test_returns_utc_datetime(self):
		result = utc_now()
		assert isinstance(result, datetime)
		assert result.tzinfo == timezone.utc

	def test_is_roughly_current(self):
		before = datetime.now(timezone.utc)
		result = utc_now()
		after = datetime.now(timezone.utc)
		assert before <= result <= after


# ---------------------------------------------------------------------------
# parse_iso
# ---------------------------------------------------------------------------
class TestParseIso:
	def test_parses_standard_iso(self):
		dt = parse_iso("2025-01-15T12:30:00+00:00")
		assert dt.year == 2025
		assert dt.month == 1
		assert dt.day == 15
		assert dt.hour == 12
		assert dt.minute == 30

	def test_parses_z_suffix(self):
		dt = parse_iso("2025-06-01T00:00:00Z")
		assert dt.tzinfo is not None
		assert dt.year == 2025

	def test_parses_with_offset(self):
		dt = parse_iso("2025-03-10T08:00:00-05:00")
		assert dt.utcoffset() == timedelta(hours=-5)


# ---------------------------------------------------------------------------
# pairing_not_expired
# ---------------------------------------------------------------------------
class TestPairingNotExpired:
	def test_future_expiry_returns_true(self):
		future = (datetime.now(timezone.utc) + timedelta(hours=1)).isoformat()
		assert pairing_not_expired(future) is True

	def test_past_expiry_returns_false(self):
		past = (datetime.now(timezone.utc) - timedelta(hours=1)).isoformat()
		assert pairing_not_expired(past) is False

	def test_exact_now_returns_true(self):
		"""Edge case: expires_at == now should still be considered valid."""
		now = datetime.now(timezone.utc)
		with patch("pairing_auth.utc_now", return_value=now):
			assert pairing_not_expired(now.isoformat()) is True


# ---------------------------------------------------------------------------
# is_valid_pair_token
# ---------------------------------------------------------------------------
class TestIsValidPairToken:
	def test_matching_tokens(self):
		assert is_valid_pair_token("abc123", "abc123") is True

	def test_mismatched_tokens(self):
		assert is_valid_pair_token("abc123", "wrong") is False

	def test_empty_expected_token(self):
		assert is_valid_pair_token("", "abc123") is False

	def test_both_empty(self):
		assert is_valid_pair_token("", "") is False

	def test_none_expected_token(self):
		# bool(None) is False, so this should return False
		assert is_valid_pair_token(None, "abc123") is False


# ---------------------------------------------------------------------------
# is_trusted_device_record
# ---------------------------------------------------------------------------
class TestIsTrustedDeviceRecord:
	def _make_device(self, **overrides):
		record = {
			"android_device_id": "device-001",
			"device_token": "tok-secret",
			"trusted": True,
		}
		record.update(overrides)
		return record

	def test_valid_trusted_device(self):
		device = self._make_device()
		assert is_trusted_device_record(device, "device-001", "tok-secret") is True

	def test_wrong_device_id(self):
		device = self._make_device()
		assert is_trusted_device_record(device, "device-999", "tok-secret") is False

	def test_wrong_token(self):
		device = self._make_device()
		assert is_trusted_device_record(device, "device-001", "wrong-token") is False

	def test_untrusted_device(self):
		device = self._make_device(trusted=False)
		assert is_trusted_device_record(device, "device-001", "tok-secret") is False

	def test_missing_trusted_key(self):
		device = {"android_device_id": "device-001", "device_token": "tok-secret"}
		assert is_trusted_device_record(device, "device-001", "tok-secret") is False

	def test_empty_dict(self):
		assert is_trusted_device_record({}, "device-001", "tok-secret") is False
