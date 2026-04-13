//
// Created by Shane McKelvey on 2/18/26.
//

#include "SerialPort.h"

/**
 * @file SerialPort.cpp
 * @brief Implementation of the SerialPort class.
 */

#include "SerialPort.h"
#include <fcntl.h>      // File control definitions
#include <unistd.h>     // UNIX standard function definitions
#include <sys/ioctl.h>  // IOCTL calls (for available bytes)
#include <iostream>
#include <cstring>      // memset

SerialPort::SerialPort() : fileDescriptor(-1), connected(false) {}

SerialPort::~SerialPort() {
    end();
}

bool SerialPort::begin(const std::string& device, unsigned int baudRate) {
    // Open the device
    // O_RDWR: Read/Write access
    // O_NOCTTY: Do not make this the controlling terminal
    // O_NDELAY: Open immediately (don't care about DCD signal)
    fileDescriptor = open(device.c_str(), O_RDWR | O_NOCTTY | O_NDELAY);

    if (fileDescriptor == -1) {
        perror("SerialPort: Unable to open port");
        return false;
    }

    // Configure the port
    tcgetattr(fileDescriptor, &options);

    // Set Baud Rate
    speed_t speed = getBaudRate(baudRate);
    cfsetispeed(&options, speed);
    cfsetospeed(&options, speed);

    // c_cflag: Control Options
    options.c_cflag |= (CLOCAL | CREAD); // Enable receiver, ignore modem lines
    options.c_cflag &= ~PARENB;          // No parity
    options.c_cflag &= ~CSTOPB;          // 1 stop bit
    options.c_cflag &= ~CSIZE;           // Clear size bits
    options.c_cflag |= CS8;              // 8 data bits
    options.c_cflag &= ~CRTSCTS;         // Disable hardware flow control (RTS/CTS)

    // c_lflag: Local Options (Canonical vs Raw)
    // Disable canonical mode (line-by-line), echo, and signals
    options.c_lflag &= ~(ICANON | ECHO | ECHOE | ISIG);

    // c_iflag: Input Options
    // Disable software flow control (XON/XOFF)
    options.c_iflag &= ~(IXON | IXOFF | IXANY);
    // Disable special handling of CR, NL, etc.
    options.c_iflag &= ~(ICRNL | INLCR | IGNCR | ISTRIP);

    // c_oflag: Output Options
    options.c_oflag &= ~OPOST; // Raw output

    // c_cc: Timeouts
    // VMIN = 0, VTIME = 1: Read returns immediately if data exists,
    // or waits up to 0.1 seconds if buffer is empty.
    options.c_cc[VMIN] = 0;
    options.c_cc[VTIME] = 1;

    // Apply settings
    if (tcsetattr(fileDescriptor, TCSANOW, &options) != 0) {
        perror("SerialPort: Failed to set attributes");
        close(fileDescriptor);
        return false;
    }

    // Reset O_NDELAY so reads block according to VMIN/VTIME settings
    fcntl(fileDescriptor, F_SETFL, 0);

    connected = true;
    return true;
}

void SerialPort::end() {
    if (connected && fileDescriptor != -1) {
        close(fileDescriptor);
        fileDescriptor = -1;
        connected = false;
    }
}

int SerialPort::available() {
    if (!connected) return -1;

    int bytesAvailable = 0;
    // FIONREAD gets the number of bytes in the input buffer
    if (ioctl(fileDescriptor, FIONREAD, &bytesAvailable) == -1) {
        return -1;
    }
    return bytesAvailable;
}

int SerialPort::read(char* buffer) {
    if (!connected) return -1;
    return ::read(fileDescriptor, buffer, 1);
}

int SerialPort::readBytes(char* buffer, size_t length) {
    if (!connected) return -1;
    return ::read(fileDescriptor, buffer, length);
}

int SerialPort::write(char data) {
    if (!connected) return -1;
    return ::write(fileDescriptor, &data, 1);
}

int SerialPort::write(const char* buffer, size_t length) {
    if (!connected) return -1;
    return ::write(fileDescriptor, buffer, length);
}

int SerialPort::print(const std::string& data) {
    return write(data.c_str(), data.length());
}

int SerialPort::println(const std::string& data) {
    std::string temp = data + "\n";
    return write(temp.c_str(), temp.length());
}

void SerialPort::flush() {
    if (connected) {
        tcflush(fileDescriptor, TCIOFLUSH);
    }
}

bool SerialPort::isOpen() const {
    return connected;
}

speed_t SerialPort::getBaudRate(unsigned int baudRate) {
    switch (baudRate) {
        case 9600: return B9600;
        case 19200: return B19200;
        case 38400: return B38400;
        case 57600: return B57600;
        case 115200: return B115200;
        case 230400: return B230400;
        case 460800: return B460800;
        case 921600: return B921600;
        default:
            std::cerr << "SerialPort: Warning: Custom baudrate " << baudRate << " not explicitly handled. Defaulting to B9600." << std::endl;
            return B9600;
    }
}