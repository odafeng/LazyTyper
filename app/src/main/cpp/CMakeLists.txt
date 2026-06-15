cmake_minimum_required(VERSION 3.22.1)
project(lazytyper)

# libchewing is expected as a git submodule at <repo>/native/libchewing.
# Relative path from this file: app/src/main/cpp -> ../../../../native/libchewing
set(CHEWING_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../native/libchewing)

if(EXISTS ${CHEWING_DIR}/CMakeLists.txt)
    message(STATUS "LazyTyper: building with libchewing from ${CHEWING_DIR}")
    # libchewing ships its own CMake build; pull its targets in.
    add_subdirectory(${CHEWING_DIR} ${CMAKE_BINARY_DIR}/libchewing EXCLUDE_FROM_ALL)
    set(HAVE_CHEWING ON)
else()
    message(WARNING
        "LazyTyper: libchewing source NOT found at ${CHEWING_DIR}. "
        "Building JNI bridge in STUB mode (echoes Bopomofo, no conversion). "
        "Run `git submodule update --init --recursive` to enable real conversion.")
    set(HAVE_CHEWING OFF)
endif()

add_library(lazytyper SHARED chewing_jni.cpp)

if(HAVE_CHEWING)
    target_compile_definitions(lazytyper PRIVATE HAVE_CHEWING=1)
    target_include_directories(lazytyper PRIVATE ${CHEWING_DIR}/include)
    target_link_libraries(lazytyper chewing log)
else()
    target_link_libraries(lazytyper log)
endif()
