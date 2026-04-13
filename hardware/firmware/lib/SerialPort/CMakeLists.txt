# lib/SerialPort/CMakeLists.txt

# Create a static library named "SerialPort"
add_library(SerialPort STATIC
        SerialPort.cpp
        SerialPort.h
)

# Define the include directory.
# PUBLIC means: "I need this folder to build myself, AND anyone
# linking to me needs this folder to find my header files."
target_include_directories(SerialPort PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})