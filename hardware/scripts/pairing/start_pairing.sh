#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RUNTIME_DIR="$SCRIPT_DIR/runtime"
PAIR_FILE="$RUNTIME_DIR/pairing.json"
PORT="${1:-8081}"

mkdir -p "$RUNTIME_DIR"

PI_ID="$(hostname)"
LOCAL_HOSTNAME="$(hostname).local"
LOCAL_IP="$(hostname -I | awk '{print $1}')"

TAILSCALE_IP="$(tailscale ip -4 2>/dev/null | head -n1 || true)"
TAILSCALE_HOSTNAME="$(python3 - <<'PY'
import json
import subprocess

try:
    result = subprocess.run(
        ["tailscale", "status", "--json"],
        capture_output=True,
        text=True,
        check=True
    )
    data = json.loads(result.stdout)
    print(data.get("Self", {}).get("DNSName", "").rstrip("."))
except Exception:
    print("")
PY
)"

PAIR_TOKEN="$(python3 - <<'PY'
import secrets
print(secrets.token_urlsafe(24))
PY
)"

EXPIRES_AT="$(python3 - <<'PY'
from datetime import datetime, timedelta, timezone
print((datetime.now(timezone.utc) + timedelta(minutes=10)).isoformat())
PY
)"

cat > "$PAIR_FILE" <<EOF
{
  "pi_id": "$PI_ID",
  "local_hostname": "$LOCAL_HOSTNAME",
  "tailscale_hostname": "$TAILSCALE_HOSTNAME",
  "local_ip": "$LOCAL_IP",
  "tailscale_ip": "$TAILSCALE_IP",
  "pair_port": $PORT,
  "pair_token": "$PAIR_TOKEN",
  "expires_at": "$EXPIRES_AT"
}
EOF

echo "Pairing payload written to:"
echo "  $PAIR_FILE"
echo
cat "$PAIR_FILE"
echo
echo "Server starting on port $PORT"

python3 "$SCRIPT_DIR/pair_server.py" "$PAIR_FILE" "$PORT"