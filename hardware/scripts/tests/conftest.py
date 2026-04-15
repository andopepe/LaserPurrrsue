"""Shared fixtures for hardware/scripts tests."""

import sys
import os

# Ensure the pairing package root and control directory are importable.
PAIRING_DIR = os.path.join(os.path.dirname(__file__), "..", "pairing")
CONTROL_DIR = os.path.join(PAIRING_DIR, "control")

sys.path.insert(0, os.path.abspath(PAIRING_DIR))
sys.path.insert(0, os.path.abspath(CONTROL_DIR))
