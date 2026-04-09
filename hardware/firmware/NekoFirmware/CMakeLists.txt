cmake_minimum_required(VERSION 3.31.6)
project(NekoFirmware)

set(CMAKE_CXX_STANDARD 20)
find_package(PkgConfig REQUIRED)

pkg_check_modules(GPIOD REQUIRED IMPORTED_TARGET libgpiodcxx libgpiod)
add_subdirectory(lib/SerialPort)
add_executable(NekoFirmware main.cpp)
target_link_libraries(NekoFirmware PRIVATE PkgConfig::GPIOD SerialPort)
