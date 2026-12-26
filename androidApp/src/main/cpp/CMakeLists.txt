cmake_minimum_required(VERSION 3.22.1)
project(chorus_guard LANGUAGES C CXX)

add_library(chorus_guard SHARED
    native_guard.cpp
)

set_target_properties(chorus_guard PROPERTIES
    CXX_STANDARD 20
    CXX_STANDARD_REQUIRED ON
    C_VISIBILITY_PRESET hidden
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN ON
)

target_compile_options(chorus_guard PRIVATE
    -O3
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -fstack-protector-strong
    -D_FORTIFY_SOURCE=2
    -ffunction-sections
    -fdata-sections
    -fno-rtti
    -fno-exceptions
)

# Strip symbols and hide static library symbols from the final .so
target_link_options(chorus_guard PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,-s
    -Wl,-z,relro,-z,now
    -Wl,-z,noexecstack
)

find_library(log-lib log)
target_link_libraries(chorus_guard ${log-lib})
