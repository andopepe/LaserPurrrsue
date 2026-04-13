import socket
import struct
import time

HOST = '100.91.162.42'
PORT = 65432

# Message types (must match firmware)
MSG_MOTOR = 0x01
MSG_LASER = 0x02

def move_motor(motor: int, direction: int, rpm: int, steps: int):
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as client:
            client.connect((HOST, PORT))

            # Type byte + motor payload: '<BBBII' = 1-byte type, 1-byte motor_id, 1-byte dir, 4-byte rpm, 4-byte steps
            packed_data = struct.pack('<BBBII', MSG_MOTOR, motor, direction, rpm, steps)

            print(f"Sending motor command... (Motor: {motor}, Dir: {direction}, RPM: {rpm}, Steps: {steps})")
            client.sendall(packed_data)

            response = client.recv(1024).decode('utf-8')

            if response == "DONE":
                print("Success: Movement complete!")
                return True
            else:
                print(f"Server response: {response}")
                return False

    except ConnectionRefusedError:
        print("Error: Could not connect to the C++ server.")
        return False

def set_laser(state: bool):
    """Turn the laser diode on or off. state=True for on, False for off."""
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as client:
            client.connect((HOST, PORT))

            # Type byte + laser payload: '<BB' = 1-byte type, 1-byte state
            packed_data = struct.pack('<BB', MSG_LASER, 1 if state else 0)

            print(f"Sending laser command... ({'ON' if state else 'OFF'})")
            client.sendall(packed_data)

            response = client.recv(1024).decode('utf-8')

            if response == "DONE":
                print(f"Success: Laser {'ON' if state else 'OFF'}!")
                return True
            else:
                print(f"Server response: {response}")
                return False

    except ConnectionRefusedError:
        print("Error: Could not connect to the C++ server.")
        return False

# --- Examples ---

# Turn laser on
set_laser(True)
# Drive motor 0
move_motor(motor=0, direction=1, rpm=100, steps=1600)



time.sleep(2)

# Turn laser off


# Drive motor 1
move_motor(motor=1, direction=0, rpm=100, steps=1600)

#set_laser(False)