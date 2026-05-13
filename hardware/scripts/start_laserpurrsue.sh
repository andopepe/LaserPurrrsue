#!/bin/bash
set -e

mkdir -p /home/pi/startup-logs

echo "Starting MediaMTX..."
cd /home/pi/mediamtx
nohup ./mediamtx > /home/pi/startup-logs/mediamtx.log 2>&1 &

echo "Starting control server..."
cd /home/pi/control
nohup python3 server.py > /home/pi/startup-logs/control_server.log 2>&1 &

echo "Starting pair server..."
cd /home/pi/pairing
nohup python3 pair_server.py /home/pi/pairing/runtime/pairing.json 8081 > /home/pi/startup-logs/pair_server.log 2>&1 &

echo "All services started."
