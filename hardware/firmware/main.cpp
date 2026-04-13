#include <arpa/inet.h>
#include <fcntl.h>
#include <gpiod.hpp>
#include <linux/i2c-dev.h>
#include <netinet/in.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <unistd.h>

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <iostream>
#include <stdexcept>
#include <thread>

const int PORT = 65432;
const int I2C_BUS = 1;
const int PCA9685_ADDR = 0x40;

const int SERVO_PITCH_CHANNEL = 0;
const int SERVO_YAW_CHANNEL = 1;

const unsigned int LASER_PIN = 26;

// Per-axis PWM ranges
// Pitch is mechanically constrained in your setup.
const int PITCH_SERVO_MIN_TICK = 300;
const int PITCH_SERVO_MAX_TICK = 750;

// Tune yaw separately for maximum safe pan range.
const int YAW_SERVO_MIN_TICK = 300;
const int YAW_SERVO_MAX_TICK = 750;

double current_angles[2] = {90.0, 90.0};

// --- Message Types ---
const uint8_t MSG_MOTOR = 0x01;
const uint8_t MSG_LASER = 0x02;

#pragma pack(push, 1)
struct MotorCommand {
    uint8_t motor_id;
    uint8_t direction;  // 0 = negative, 1 = positive
    uint32_t rpm;       // reused as speed hint
    uint32_t steps;     // reused as move amount
};

struct LaserCommand {
    uint8_t state;
};
#pragma pack(pop)

int i2c_fd = -1;

bool read_exact(int fd, void* buffer, size_t len) {
    auto* ptr = static_cast<uint8_t*>(buffer);
    size_t total = 0;
    while (total < len) {
        ssize_t n = read(fd, ptr + total, len - total);
        if (n <= 0) {
            return false;
        }
        total += static_cast<size_t>(n);
    }
    return true;
}

void write_reg(uint8_t reg, uint8_t value) {
    uint8_t buf[2] = {reg, value};
    if (write(i2c_fd, buf, 2) != 2) {
        throw std::runtime_error("Failed writing PCA9685 register");
    }
}

void set_pwm(int channel, int on, int off) {
    uint8_t reg = static_cast<uint8_t>(0x06 + 4 * channel);
    uint8_t buf[5] = {
        reg,
        static_cast<uint8_t>(on & 0xFF),
        static_cast<uint8_t>((on >> 8) & 0x0F),
        static_cast<uint8_t>(off & 0xFF),
        static_cast<uint8_t>((off >> 8) & 0x0F),
    };
    if (write(i2c_fd, buf, 5) != 5) {
        throw std::runtime_error("Failed writing PCA9685 PWM data");
    }
}

void init_pca9685() {
    i2c_fd = open("/dev/i2c-1", O_RDWR);
    if (i2c_fd < 0) {
        throw std::runtime_error("Failed to open /dev/i2c-1");
    }

    if (ioctl(i2c_fd, I2C_SLAVE, PCA9685_ADDR) < 0) {
        throw std::runtime_error("Failed to select PCA9685 I2C address");
    }

    // Sleep
    write_reg(0x00, 0x10);
    // Prescale for ~50 Hz
    write_reg(0xFE, 121);
    // Wake + auto-increment
    write_reg(0x00, 0x20);
    std::this_thread::sleep_for(std::chrono::milliseconds(10));
}

int angle_to_tick(double angle, int min_tick, int max_tick) {
    angle = std::clamp(angle, 0.0, 180.0);
    const double normalized = angle / 180.0;
    return static_cast<int>(std::lround(
        min_tick + normalized * (max_tick - min_tick)
    ));
}

void set_servo_angle(int servo_id, int channel, double angle) {
    int tick = 0;

    if (servo_id == 0) { // pitch
        tick = angle_to_tick(angle, PITCH_SERVO_MIN_TICK, PITCH_SERVO_MAX_TICK);
    } else { // yaw
        tick = angle_to_tick(angle, YAW_SERVO_MIN_TICK, YAW_SERVO_MAX_TICK);
    }

    set_pwm(channel, 0, tick);
}

void print_angles() {
    std::cout << "[ANGLES] pitch=" << current_angles[0]
              << " yaw=" << current_angles[1] << "\n";
}

double step_to_angle_delta(uint32_t steps) {
    // Tune this. Current mapping: max 40 steps -> max 10 degrees.
    return std::min(steps * 0.25, 10.0);
}

int rpm_to_delay_ms(uint32_t rpm) {
    if (rpm >= 1000) return 5;
    if (rpm >= 700) return 8;
    if (rpm >= 400) return 12;
    return 18;
}

void move_servo_relative(int servo_id, int channel, uint8_t direction, uint32_t rpm, uint32_t steps) {
    double delta = step_to_angle_delta(steps);
    if (direction == 0) {
        delta = -delta;
    }

    double target = std::clamp(current_angles[servo_id] + delta, 0.0, 180.0);
    int delay_ms = rpm_to_delay_ms(rpm);

    std::cout
        << "Servo " << servo_id
        << " dir=" << static_cast<int>(direction)
        << " rpm=" << rpm
        << " steps=" << steps
        << " current=" << current_angles[servo_id]
        << " target=" << target
        << "\n";

    while (std::abs(current_angles[servo_id] - target) > 0.5) {
        if (current_angles[servo_id] < target) {
            current_angles[servo_id] += 1.0;
        } else {
            current_angles[servo_id] -= 1.0;
        }

        set_servo_angle(servo_id, channel, current_angles[servo_id]);
        print_angles();
        std::this_thread::sleep_for(std::chrono::milliseconds(delay_ms));
    }

    current_angles[servo_id] = target;
    set_servo_angle(servo_id, channel, current_angles[servo_id]);
    print_angles();
}

int main() {
    try {
        std::cout.setf(std::ios::unitbuf);

        init_pca9685();

        gpiod::chip chip("/dev/gpiochip4");
        gpiod::line_settings output_settings;
        output_settings.set_direction(gpiod::line::direction::OUTPUT);
        output_settings.set_output_value(gpiod::line::value::INACTIVE);

        gpiod::line_request laser_request = chip.prepare_request()
            .set_consumer("laser_server")
            .add_line_settings(LASER_PIN, output_settings)
            .do_request();

        // Center servos on startup
        set_servo_angle(0, SERVO_PITCH_CHANNEL, current_angles[0]);
        set_servo_angle(1, SERVO_YAW_CHANNEL, current_angles[1]);

        std::cout << "PCA9685 + laser initialized\n";
        std::cout << "  Pitch channel: " << SERVO_PITCH_CHANNEL << "\n";
        std::cout << "  Yaw channel:   " << SERVO_YAW_CHANNEL << "\n";
        std::cout << "  Laser pin:     " << LASER_PIN << "\n";
        print_angles();

        int server_fd = socket(AF_INET, SOCK_STREAM, 0);
        if (server_fd < 0) {
            throw std::runtime_error("Failed to create socket");
        }

        int opt = 1;
        setsockopt(server_fd, SOL_SOCKET, SO_REUSEADDR, &opt, sizeof(opt));

        sockaddr_in address{};
        address.sin_family = AF_INET;
        address.sin_addr.s_addr = INADDR_ANY;
        address.sin_port = htons(PORT);

        if (bind(server_fd, reinterpret_cast<sockaddr*>(&address), sizeof(address)) < 0) {
            throw std::runtime_error("Failed to bind socket");
        }

        if (listen(server_fd, 8) < 0) {
            throw std::runtime_error("Failed to listen on socket");
        }

        std::cout << "Servo server listening on port " << PORT << "...\n";

        while (true) {
            int client_socket = accept(server_fd, nullptr, nullptr);
            if (client_socket < 0) {
                std::cerr << "accept() failed\n";
                continue;
            }

            uint8_t msg_type = 0;
            if (!read_exact(client_socket, &msg_type, 1)) {
                close(client_socket);
                continue;
            }

            if (msg_type == MSG_MOTOR) {
                MotorCommand cmd{};
                if (!read_exact(client_socket, &cmd, sizeof(cmd))) {
                    send(client_socket, "ERR", 3, 0);
                    close(client_socket);
                    continue;
                }

                if (cmd.motor_id == 0) {
                    // Pitch inverted because up/down was backwards
                    move_servo_relative(0, SERVO_PITCH_CHANNEL, cmd.direction ? 0 : 1, cmd.rpm, cmd.steps);
                    send(client_socket, "DONE", 4, 0);
                } else if (cmd.motor_id == 1) {
                    // Yaw left/right was already correct, so do not invert it
                    move_servo_relative(1, SERVO_YAW_CHANNEL, cmd.direction, cmd.rpm, cmd.steps);
                    send(client_socket, "DONE", 4, 0);
                } else {
                    std::cerr << "Invalid motor_id: " << static_cast<int>(cmd.motor_id) << "\n";
                    send(client_socket, "ERR", 3, 0);
                }
            } else if (msg_type == MSG_LASER) {
                LaserCommand cmd{};
                if (!read_exact(client_socket, &cmd, sizeof(cmd))) {
                    send(client_socket, "ERR", 3, 0);
                    close(client_socket);
                    continue;
                }

                laser_request.set_value(
                    LASER_PIN,
                    cmd.state ? gpiod::line::value::ACTIVE : gpiod::line::value::INACTIVE
                );
                std::cout << "Laser: " << (cmd.state ? "ON" : "OFF") << "\n";
                send(client_socket, "DONE", 4, 0);
            } else {
                std::cerr << "Unknown message type: 0x"
                          << std::hex << static_cast<int>(msg_type) << std::dec << "\n";
                send(client_socket, "ERR", 3, 0);
            }

            close(client_socket);
        }
    } catch (const std::exception& e) {
        std::cerr << "Fatal error: " << e.what() << "\n";
        return 1;
    }
}