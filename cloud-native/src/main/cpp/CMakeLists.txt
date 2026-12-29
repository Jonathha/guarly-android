cmake_minimum_required(VERSION 3.22.1)
project(guarly_native_features LANGUAGES CXX)

# Motor isolado do UserService; mantém o guard de integridade independente.
add_library(guarly_manual_touch SHARED
    guarly_touch/guarly_touch_worker.cpp
    guarly_touch/bridge_jni.cpp
    guarly_touch/discovery_jni.cpp
)
target_compile_features(guarly_manual_touch PRIVATE cxx_std_17)
target_compile_options(guarly_manual_touch PRIVATE
    -Wall -Wextra -Werror
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -fstack-protector-strong
)
target_link_options(guarly_manual_touch PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,--no-undefined
    -Wl,-z,max-page-size=16384
)
