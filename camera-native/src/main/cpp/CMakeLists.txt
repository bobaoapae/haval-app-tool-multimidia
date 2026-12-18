cmake_minimum_required(VERSION 3.22.1)
project(impulsecam LANGUAGES C)

# The AVM camera straight from the vendor AIS client (see ais_camera.c). Separate from the
# CarPlay bridge's CMake on purpose: the two features stay isolated.
add_library(impulsecam SHARED ais_camera.c)
target_compile_options(impulsecam PRIVATE -Wall -Wextra -Werror -Wno-unused-parameter)
target_link_libraries(impulsecam PRIVATE android nativewindow EGL GLESv2 log dl)
