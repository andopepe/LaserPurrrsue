//
// Created by Shane McKelvey on 2/18/26.
//

#ifndef NEKOFIRMWARE_SERIALPORT_H
#define NEKOFIRMWARE_SERIALPORT_H


/**
 * @file SerialPort.h
 * @brief Simple C++ wrapper for Linux UART (termios) communications.
 * Modeled after the Arduino Serial library for ease of use.
 */

#ifndef SERIALPORT_H
#define SERIALPORT_H

#include <string>
#include <termios.h>

class SerialPort {
public:
    SerialPort();
    ~SerialPort();

    /**
     * @brief Opens and configures the serial port.
     * @param device Path to the device (e.g., "/dev/serial0", "/dev/ttyUSB0").
     * @param baudRate Speed (e.g., 9600, 115200).
     * @return true on success, false on failure.
     */
    bool begin(const std::string& device, unsigned int baudRate);

    /**
     * @brief Closes the serial port.
     */
    void end();

    /**
     * @brief Returns the number of bytes available to read.
     * @return Number of bytes, or -1 on error.
     */
    int available();

    /**
     * @brief Reads a single byte.
     * @param buffer Pointer to char to store the result.
     * @return 1 on success, 0 if no data, -1 on error.
     */
    int read(char* buffer);

    /**
     * @brief Reads multiple bytes into a buffer.
     * @param buffer Storage buffer.
     * @param length Maximum bytes to read.
     * @return Number of bytes actually read.
     */
    int readBytes(char* buffer, size_t length);

    /**
     * @brief Writes a single raw byte.
     */
    int write(char data);

    /**
     * @brief Writes a raw buffer.
     */
    int write(const char* buffer, size_t length);

    /**
     * @brief Prints a string (no newline).
     */
    int print(const std::string& data);

    /**
     * @brief Prints a string followed by a newline.
     */
    int println(const std::string& data);

    /**
     * @brief Flushes input and output buffers.
     */
    void flush();

    bool isOpen() const;

private:
    int fileDescriptor;
    bool connected;
    struct termios options;

    speed_t getBaudRate(unsigned int baudRate);
};

#endif // SERIALPORT_H

#endif //NEKOFIRMWARE_SERIALPORT_H