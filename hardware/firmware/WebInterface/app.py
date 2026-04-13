from flask import Flask, render_template, request, jsonify
import socket
import struct

app = Flask(__name__)

MOTOR_PORT = 65432
MOTOR_HOST = '127.0.0.1'

# Message types (must match firmware)
MSG_MOTOR = 0x01
MSG_LASER = 0x02

def send_motor_command(motor, direction, rpm, steps):
	try:
		# '<BBBII' formats the data as:
		# < = Little-endian
		# B = 1-byte unsigned int (Message Type)
		# B = 1-byte unsigned int (Motor ID)
		# B = 1-byte unsigned int (Direction)
		# I = 4-byte unsigned int (RPM)
		# I = 4-byte unsigned int (Steps)
		message = struct.pack('<BBBII', MSG_MOTOR, motor, direction, rpm, steps)

		with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
			s.connect((MOTOR_HOST, MOTOR_PORT))
			s.sendall(message)
			response = s.recv(1024).decode('utf-8')

		return response == "DONE"
	except Exception as e:
		print(f"Socket error: {e}")
		return False

def send_laser_command(state):
	try:
		# '<BB' formats the data as:
		# < = Little-endian
		# B = 1-byte unsigned int (Message Type)
		# B = 1-byte unsigned int (State: 1=on, 0=off)
		message = struct.pack('<BB', MSG_LASER, 1 if state else 0)

		with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
			s.connect((MOTOR_HOST, MOTOR_PORT))
			s.sendall(message)
			response = s.recv(1024).decode('utf-8')

		return response == "DONE"
	except Exception as e:
		print(f"Socket error: {e}")
		return False

@app.route('/')
def index():
	return render_template('index.html')

@app.route('/move', methods=['POST'])
def move():
	data = request.json
	motor = data.get('motor', 0)        # Motor ID: 0 or 1
	direction = data.get('direction', 0)
	rpm = data.get('rpm', 60)           # Default RPM if not provided
	steps = data.get('steps', 200)      # Default steps if not provided

	success = send_motor_command(motor, direction, rpm, steps)

	if success:
		return jsonify({"status": "success", "message": "Motor command sent"})
	else:
		return jsonify({"status": "error", "message": "Failed to contact motor process"}), 500

@app.route('/laser', methods=['POST'])
def laser():
	data = request.json
	state = data.get('state', False)

	success = send_laser_command(state)

	if success:
		return jsonify({"status": "success", "message": f"Laser {'ON' if state else 'OFF'}"})
	else:
		return jsonify({"status": "error", "message": "Failed to contact motor process"}), 500

if __name__ == '__main__':
	# Run accessible on local network on port 5000
	app.run(host='0.0.0.0', port=5000)
