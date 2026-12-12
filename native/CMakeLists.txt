cmake_minimum_required(VERSION 3.22)
project(blanccore C)

add_library(blanccore SHARED jvm_launcher.c egl_bridge.c)

find_library(log-lib log)
target_link_libraries(blanccore ${log-lib} dl EGL android)

# ---------------------------------------------------------------------------
# gl4es renderer (MIT), pinned to v1.1.6 = commit c9895df34cd466c23bc60c2bd3db3d87e98fcbe7
#
# Source is taken from third_party/gl4es if present (unzip the official release there,
# and delete its traces/ folder, ~45 MB of test data). Otherwise it is fetched from GitHub.
# NOT yet verified on a real NDK setup - see docs/GL4ES.md.
# ---------------------------------------------------------------------------
set(GL4ES_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../third_party/gl4es" CACHE PATH "gl4es source dir")
if(NOT EXISTS "${GL4ES_DIR}/CMakeLists.txt")
    include(FetchContent)
    FetchContent_Declare(gl4es
        GIT_REPOSITORY https://github.com/ptitSeb/gl4es.git
        GIT_TAG c9895df34cd466c23bc60c2bd3db3d87e98fcbe7)
    FetchContent_GetProperties(gl4es)
    if(NOT gl4es_POPULATED)
        FetchContent_Populate(gl4es)
    endif()
    set(GL4ES_DIR "${gl4es_SOURCE_DIR}")
endif()

# gl4es overwrites the output dirs with its own source dir; remember Gradle's.
set(BLANC_LIB_OUT "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")

set(ANDROID ON CACHE BOOL "" FORCE)
set(NOX11 ON CACHE BOOL "" FORCE)
set(USE_ANDROID_LOG ON CACHE BOOL "" FORCE)
add_subdirectory("${GL4ES_DIR}" gl4es-build)

# Default target name is GL with suffix .so.1, which Android packaging ignores.
set_target_properties(GL PROPERTIES
    OUTPUT_NAME gl4es
    SUFFIX ".so"
    LIBRARY_OUTPUT_DIRECTORY "${BLANC_LIB_OUT}")

# Recent NDK clang versions turn old-C issues in gl4es into hard errors; keep them warnings.
target_compile_options(GL PRIVATE
    -Wno-error=implicit-function-declaration
    -Wno-error=int-conversion
    -Wno-error=incompatible-function-pointer-types
    -Wno-error=implicit-int)
