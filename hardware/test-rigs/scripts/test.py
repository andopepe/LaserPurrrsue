import socket
import struct
import time

def move_motor(direction: int, rpm: int, steps: int):
    host = '100.122.231.114'
    port = 65432

    try:
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as client:
            client.connect((host, port))

            # Pack the integers into 9 raw bytes
            # '<BII' = Little-endian, 1-byte unsigned int, 4-byte unsigned int, 4-byte unsigned int
            packed_data = struct.pack('<BII', direction, rpm, steps)

            print(f"Sending binary command... (Dir: {direction}, RPM: {rpm}, Steps: {steps})")
            client.sendall(packed_data)

            response = client.recv(1024).decode('utf-8')

            if response == "DONE":
                print("Success: Movement complete!")
                return True
            else:
                return False

    except ConnectionRefusedError:
        print("Error: Could not connect to the C++ server.")
        return False