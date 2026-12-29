cmake_minimum_required(VERSION 3.22.1)
project(integrity_guard LANGUAGES CXX)

add_library(integrity_guard SHARED integrity_guard.cpp)

set(FF_RELEASE_OB_HEX "" CACHE STRING "UTF-8 hex of the inert release OB label")
string(LENGTH "${FF_RELEASE_OB_HEX}" FF_RELEASE_OB_HEX_LENGTH)
math(EXPR FF_RELEASE_OB_HEX_ODD "${FF_RELEASE_OB_HEX_LENGTH} % 2")
if(FF_RELEASE_OB_HEX MATCHES "[^0-9a-f]" OR FF_RELEASE_OB_HEX_LENGTH GREATER 400 OR FF_RELEASE_OB_HEX_ODD)
    message(FATAL_ERROR "Invalid release OB encoding")
endif()
target_compile_definitions(integrity_guard PRIVATE FF_RELEASE_OB_HEX="${FF_RELEASE_OB_HEX}")

target_compile_features(integrity_guard PRIVATE cxx_std_17)
target_compile_options(integrity_guard PRIVATE
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -fstack-protector-strong
    -D_FORTIFY_SOURCE=2
)
target_link_options(integrity_guard PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
)
