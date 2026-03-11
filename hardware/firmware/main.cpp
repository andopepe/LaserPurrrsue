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

// --- Binary Payload Structure ---
// Forces the compiler to pack this exactly as 1+4+4 = 9 bytes
#pragma pack(push, 1)
struct MotorCommand {
    uint8_t direction; // 1 byte  (0-255)
    uint32_t rpm;      // 4 bytes (0-4.2 billion)
    uint32_t steps;    // 4 bytes (0-4.2 billion)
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

void step_motor(gpiod::line_request& request, uint8_t direction, uint32_t rpm, uint32_t steps) {
    request.set_value(22, direction == 1 ? gpiod::line::value::ACTIVE : gpiod::line::value::INACTIVE);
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

    std::cout << "Accelerating to " << rpm << " RPM...\n";

    for (uint32_t i = 0; i < steps; ++i) {
        request.set_value(27, gpiod::line::value::ACTIVE);
        precise_sleep_us(current_delay_us);
        request.set_value(27, gpiod::line::value::INACTIVE);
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

    gpiod::line_request request = chip.prepare_request()
        .set_consumer("motor_server")
        .add_line_settings({27, 22, 5}, output_settings)
        .do_request();

    std::cout << "Hardware GPIO Initialized (Pins 27, 22, 5)\n";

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

    std::cout << "Binary Motor Server listening on port " << PORT << "...\n";

    // --- 3. Main Listening Loop ---
    while (true) {
        int client_socket = accept(server_fd, nullptr, nullptr);

        MotorCommand cmd;
        // Directly read the 9 raw bytes from the socket into our struct!
        ssize_t bytes_read = read(client_socket, &cmd, sizeof(MotorCommand));

        if (bytes_read == sizeof(MotorCommand)) {
            step_motor(request, cmd.direction, cmd.rpm, cmd.steps);
            send(client_socket, "DONE", 4, 0);
        } else {
            std::cerr << "Warning: Received malformed packet. Expected 9 bytes, got " << bytes_read << "\n";
        }
        close(client_socket);
    }
    return 0;
}