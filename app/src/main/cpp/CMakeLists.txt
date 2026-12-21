cmake_minimum_required(VERSION 3.22.1)
project("forge3d_native")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    forge3d_native
    SHARED
    Mesh.cpp
    Engine.cpp
    native_bridge.cpp
)

find_library(log-lib log)
find_library(gles3-lib GLESv3)
find_library(android-lib android)

target_link_libraries(
    forge3d_native
    ${gles3-lib}
    ${android-lib}
    ${log-lib}
)
