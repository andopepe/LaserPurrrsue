"""Tests for pairing_store module."""

import json
import os

import pytest

from pairing_store import ensure_pairings_db, find_device, load_json, save_json


# ---------------------------------------------------------------------------
# load_json
# ---------------------------------------------------------------------------
class TestLoadJson:
	def test_loads_valid_file(self, tmp_path):
		target = tmp_path / "data.json"
		target.write_text('{"key": "value"}')
		assert load_json(str(target), None) == {"key": "value"}

	def test_returns_default_when_file_missing(self, tmp_path):
		missing = tmp_path / "does_not_exist.json"
		assert load_json(str(missing), {"default": True}) == {"default": True}

	def test_returns_default_none(self, tmp_path):
		missing = tmp_path / "nope.json"
		assert load_json(str(missing), None) is None

	def test_loads_list_json(self, tmp_path):
		target = tmp_path / "list.json"
		target.write_text('[1, 2, 3]')
		assert load_json(str(target), []) == [1, 2, 3]

	def test_loads_empty_object(self, tmp_path):
		target = tmp_path / "empty.json"
		target.write_text('{}')
		assert load_json(str(target), None) == {}


# ---------------------------------------------------------------------------
# save_json
# ---------------------------------------------------------------------------
class TestSaveJson:
	def test_writes_json_to_file(self, tmp_path):
		target = tmp_path / "out.json"
		save_json(str(target), {"hello": "world"})

		loaded = json.loads(target.read_text())
		assert loaded == {"hello": "world"}

	def test_creates_intermediate_dirs(self, tmp_path):
		target = tmp_path / "a" / "b" / "c" / "out.json"
		save_json(str(target), [1, 2, 3])
		assert target.exists()
		assert json.loads(target.read_text()) == [1, 2, 3]

	def test_overwrites_existing(self, tmp_path):
		target = tmp_path / "overwrite.json"
		target.write_text('{"old": true}')

		save_json(str(target), {"new": True})
		assert json.loads(target.read_text()) == {"new": True}

	def test_no_temp_file_left_behind(self, tmp_path):
		target = tmp_path / "clean.json"
		save_json(str(target), {"data": 42})

		files = list(tmp_path.iterdir())
		assert len(files) == 1
		assert files[0].name == "clean.json"

	def test_pretty_prints_with_indent(self, tmp_path):
		target = tmp_path / "pretty.json"
		save_json(str(target), {"a": 1})
		raw = target.read_text()
		# json.dump with indent=2 produces multi-line output
		assert "\n" in raw


# ---------------------------------------------------------------------------
# ensure_pairings_db
# ---------------------------------------------------------------------------
class TestEnsurePairingsDb:
	def test_creates_new_db_when_missing(self, tmp_path):
		target = tmp_path / "runtime" / "paired.json"
		db = ensure_pairings_db(str(target))

		assert db == {"devices": []}
		assert target.exists()
		assert json.loads(target.read_text()) == {"devices": []}

	def test_returns_existing_valid_db(self, tmp_path):
		target = tmp_path / "db.json"
		existing = {
			"devices": [
				{"android_device_id": "d1", "device_token": "t1", "trusted": True}
			]
		}
		target.write_text(json.dumps(existing))

		db = ensure_pairings_db(str(target))
		assert len(db["devices"]) == 1
		assert db["devices"][0]["android_device_id"] == "d1"

	def test_repairs_missing_devices_key(self, tmp_path):
		target = tmp_path / "bad.json"
		target.write_text('{"something": "else"}')

		db = ensure_pairings_db(str(target))
		assert db == {"devices": []}

	def test_repairs_non_list_devices(self, tmp_path):
		target = tmp_path / "bad2.json"
		target.write_text('{"devices": "not_a_list"}')

		db = ensure_pairings_db(str(target))
		assert db == {"devices": []}


# ---------------------------------------------------------------------------
# find_device
# ---------------------------------------------------------------------------
class TestFindDevice:
	def test_finds_existing_device(self):
		db = {
			"devices": [
				{"android_device_id": "d1", "name": "Phone 1"},
				{"android_device_id": "d2", "name": "Phone 2"},
			]
		}
		result = find_device(db, "d2")
		assert result is not None
		assert result["name"] == "Phone 2"

	def test_returns_none_for_unknown(self):
		db = {"devices": [{"android_device_id": "d1"}]}
		assert find_device(db, "nonexistent") is None

	def test_empty_devices_list(self):
		db = {"devices": []}
		assert find_device(db, "d1") is None

	def test_missing_devices_key(self):
		db = {}
		assert find_device(db, "d1") is None

	def test_returns_reference_not_copy(self):
		"""find_device returns the actual dict from the list, not a copy."""
		device = {"android_device_id": "d1", "name": "Phone"}
		db = {"devices": [device]}
		result = find_device(db, "d1")
		result["name"] = "Updated"
		assert db["devices"][0]["name"] == "Updated"
