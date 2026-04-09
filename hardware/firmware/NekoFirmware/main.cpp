#include <iostream>
#include <gpiod.hpp>
#include <SerialPort.h>

#include <iostream>
#include <vector>
#include <thread>
#include <chrono>
#include <sys/socket.h>
#include <netinet/in.h>
#include <unistd.h>
#include <gpiod.hpp> // v2 API

const int PORT = 65432;
const int SPR = 200;
const int MICROSTEP = 8;

// --- Message Types ---
const uint8_t MSG_MOTOR = 0x01;
const uint8_t MSG_LASER = 0x02;

// --- Motor Pin Definitions ---
struct MotorPins {
    unsigned int step_pin;
    unsigned int dir_pin;
    unsigned int enable_pin;
};

const MotorPins MOTOR_0 = {27, 22, 5};   // Original motor
const MotorPins MOTOR_1 = {24, 23, 6};   // Second motor

// --- Laser Pin ---
const unsigned int LASER_PIN = 26;

// --- Binary Payload Structures ---
#pragma pack(push, 1)
struct MotorCommand {
    uint8_t motor_id;  // 1 byte  (0 = motor 0, 1 = motor 1)
    uint8_t direction; // 1 byte  (0-255)
    uint32_t rpm;      // 4 bytes (0-4.2 billion)
    uint32_t steps;    // 4 bytes (0-4.2 billion)
};
struct LaserCommand {
    uint8_t state;     // 1 byte  (0 = off, 1 = on)
};
#pragma pack(pop)

// --- Precision Delay Function ---
// This prevents Linux from putting the thread to sleep, fixing the 30,000 RPM bug!
void precise_sleep_us(long long microseconds) {
    auto start = std::chrono::high_resolution_clock::now();
    auto end = start + std::chrono::microseconds(microseconds);
    while (std::chrono::high_resolution_clock::now() < end) {
        // Spin lock: intentionally keep the CPU busy until exact time is reached
    }
}

void step_motor(gpiod::line_request& request, const MotorPins& pins, uint8_t direction, uint32_t rpm, uint32_t steps) {
    request.set_value(pins.dir_pin, direction == 1 ? gpiod::line::value::ACTIVE : gpiod::line::value::INACTIVE);
    if (rpm == 0) return;

    // The final speed we want to reach
    long long target_delay_us = 30000000 / (rpm * SPR * MICROSTEP);

    // The safe starting speed (e.g., 100 RPM) to prevent stalling
    long long current_delay_us = 30000000 / (300 * SPR * MICROSTEP);

    if (current_delay_us < target_delay_us) {
        current_delay_us = target_delay_us;
    }

    // How aggressively to accelerate (decrease delay by 10us per step)
    long long ramp_rate = 10;

    std::cout << "Motor " << (int)pins.step_pin << ": Accelerating to " << rpm << " RPM...\n";

    for (uint32_t i = 0; i < steps; ++i) {
        request.set_value(pins.step_pin, gpiod::line::value::ACTIVE);
        precise_sleep_us(current_delay_us);
        request.set_value(pins.step_pin, gpiod::line::value::INACTIVE);
        precise_sleep_us(current_delay_us);

        // Accelerate: Decrease the delay slightly every step until we hit the target
        if (current_delay_us > target_delay_us) {
            current_delay_us -= ramp_rate;
            if (current_delay_us < target_delay_us) {
                current_delay_us = target_delay_us; // Clamp it at max speed
            }
        }
    }
}

int main() {
    // --- 1. Initialize Hardware GPIO ---
    gpiod::chip chip("/dev/gpiochip4");
    gpiod::line_settings output_settings;
    output_settings.set_direction(gpiod::line::direction::OUTPUT);
    output_settings.set_output_value(gpiod::line::value::INACTIVE);

    // Request all GPIO pins for both motors and the laser
    gpiod::line_request request = chip.prepare_request()
        .set_consumer("motor_server")
        .add_line_settings({
            MOTOR_0.step_pin, MOTOR_0.dir_pin, MOTOR_0.enable_pin,
            MOTOR_1.step_pin, MOTOR_1.dir_pin, MOTOR_1.enable_pin,
            LASER_PIN
        }, output_settings)
        .do_request();

    std::cout << "Hardware GPIO Initialized\n";
    std::cout << "  Motor 0: STEP=" << MOTOR_0.step_pin << " DIR=" << MOTOR_0.dir_pin << " EN=" << MOTOR_0.enable_pin << "\n";
    std::cout << "  Motor 1: STEP=" << MOTOR_1.step_pin << " DIR=" << MOTOR_1.dir_pin << " EN=" << MOTOR_1.enable_pin << "\n";
    std::cout << "  Laser:   PIN=" << LASER_PIN << "\n";

    // --- 2. Initialize Socket Server ---
    int server_fd = socket(AF_INET, SOCK_STREAM, 0);
    sockaddr_in address{};
    address.sin_family = AF_INET;
    address.sin_addr.s_addr = INADDR_ANY;
    address.sin_port = htons(PORT);

    int opt = 1;
    setsockopt(server_fd, SOL_SOCKET, SO_REUSEADDR, &opt, sizeof(opt));

    bind(server_fd, (struct sockaddr*)&address, sizeof(address));
    listen(server_fd, 3);

    std::cout << "Binary Server listening on port " << PORT << "...\n";

    // --- 3. Main Listening Loop ---
    while (true) {
        int client_socket = accept(server_fd, nullptr, nullptr);

        // Read the message type byte first
        uint8_t msg_type;
        ssize_t bytes_read = read(client_socket, &msg_type, 1);

        if (bytes_read != 1) {
            std::cerr << "Warning: Failed to read message type byte.\n";
            close(client_socket);
            continue;
        }

        if (msg_type == MSG_MOTOR) {
            MotorCommand cmd;
            bytes_read = read(client_socket, &cmd, sizeof(MotorCommand));

            if (bytes_read == sizeof(MotorCommand)) {
                const MotorPins* pins = nullptr;
                if (cmd.motor_id == 0) {
                    pins = &MOTOR_0;
                } else if (cmd.motor_id == 1) {
                    pins = &MOTOR_1;
                }

                if (pins != nullptr) {
                    std::cout << "Command: Motor " << (int)cmd.motor_id
                              << " Dir=" << (int)cmd.direction
                              << " RPM=" << cmd.rpm
                              << " Steps=" << cmd.steps << "\n";
                    step_motor(request, *pins, cmd.direction, cmd.rpm, cmd.steps);
                    send(client_socket, "DONE", 4, 0);
                } else {
                    std::cerr << "Warning: Invalid motor_id " << (int)cmd.motor_id << ". Expected 0 or 1.\n";
                    send(client_socket, "ERR", 3, 0);
                }
            } else {
                std::cerr << "Warning: Malformed motor packet. Expected " << sizeof(MotorCommand) << " bytes, got " << bytes_read << "\n";
            }

        } else if (msg_type == MSG_LASER) {
            LaserCommand cmd;
            bytes_read = read(client_socket, &cmd, sizeof(LaserCommand));

            if (bytes_read == sizeof(LaserCommand)) {
                gpiod::line::value val = (cmd.state == 1) ? gpiod::line::value::ACTIVE : gpiod::line::value::INACTIVE;
                request.set_value(LASER_PIN, val);
                std::cout << "Laser: " << (cmd.state == 1 ? "ON" : "OFF") << "\n";
                send(client_socket, "DONE", 4, 0);
            } else {
                std::cerr << "Warning: Malformed laser packet. Expected " << sizeof(LaserCommand) << " bytes, got " << bytes_read << "\n";
            }

        } else {
            std::cerr << "Warning: Unknown message type 0x" << std::hex << (int)msg_type << std::dec << "\n";
            send(client_socket, "ERR", 3, 0);
        }

        close(client_socket);
    }
    return 0;
}