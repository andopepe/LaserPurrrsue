cmake_minimum_required(VERSION 3.16)
project(NekoFirmware)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(PkgConfig REQUIRED)
pkg_check_modules(GPIOD REQUIRED IMPORTED_TARGET libgpiodcxx libgpiod)

add_executable(NekoFirmware main.cpp)
target_link_libraries(NekoFirmware PRIVATE PkgConfig::GPIOD)