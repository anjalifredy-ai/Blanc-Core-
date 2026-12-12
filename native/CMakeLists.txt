cmake_minimum_required(VERSION 3.22)
project(blanccore C CXX)

add_library(blanccore SHARED jvm_launcher.c egl_bridge.c)

find_library(log-lib log)
target_link_libraries(blanccore ${log-lib} dl EGL android)

# ---------------------------------------------------------------------------
# gl4es renderer (MIT), pinned to v1.1.6 = commit c9895df34cd466c23bc60c2bd3db3d87e98fcbe7
#
# Source is taken from third_party/gl4es if present (unzip the official release there,
# and delete its traces/ folder, ~45 MB of test data). Otherwise it is fetched from GitHub.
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

# ---------------------------------------------------------------------------
# libpojavexec: Amethyst/PojavLauncher native bridge (LGPL-3.0)
#   - EGL/GL context bridge, GLFW/input bridge, JVM launcher (JLI), logging
# Sources are fetched (sparse, jni folder only) from AngelAuraMC/Amethyst-Android at a pinned
# commit; nothing is copied into this repository.
# Not built yet: exithook (needs bytehook), linkerhook (Turnip), glxshim, AWT bridge.
# ---------------------------------------------------------------------------
set(AME_COMMIT 9423d6054115767b56de7ed0b83ed18fc1eba3c2)
set(AME_DIR "${CMAKE_BINARY_DIR}/amethyst-src")
set(AME_JNI "${AME_DIR}/app_pojavlauncher/src/main/jni")
if(NOT EXISTS "${AME_JNI}/egl_bridge.c")
    find_package(Git REQUIRED)
    file(REMOVE_RECURSE "${AME_DIR}")
    execute_process(COMMAND ${GIT_EXECUTABLE} clone --quiet --filter=blob:none --no-checkout
        https://github.com/AngelAuraMC/Amethyst-Android.git "${AME_DIR}" RESULT_VARIABLE AME_R1)
    execute_process(COMMAND ${GIT_EXECUTABLE} -C "${AME_DIR}" sparse-checkout set --no-cone
        app_pojavlauncher/src/main/jni RESULT_VARIABLE AME_R2)
    execute_process(COMMAND ${GIT_EXECUTABLE} -C "${AME_DIR}" checkout --quiet ${AME_COMMIT}
        RESULT_VARIABLE AME_R3)
    if(NOT AME_R1 EQUAL 0 OR NOT AME_R2 EQUAL 0 OR NOT AME_R3 EQUAL 0)
        message(FATAL_ERROR "Could not fetch Amethyst native sources (${AME_R1} ${AME_R2} ${AME_R3})")
    endif()
endif()

# androidnsbypass (linker namespace bypass), pinned. Its own CMakeLists cannot be used with
# add_subdirectory (it names its target after CMAKE_PROJECT_NAME), so its sources are built here.
include(FetchContent)
FetchContent_Declare(nsbypass
    GIT_REPOSITORY https://github.com/alexytomi/androidnsbypass.git
    GIT_TAG 9f57982abf007aacc45becfc9328ae06fa6bbe3b)
FetchContent_GetProperties(nsbypass)
if(NOT nsbypass_POPULATED)
    FetchContent_Populate(nsbypass)
endif()
set(NSB_CPP "${nsbypass_SOURCE_DIR}/src/main/cpp")
add_library(androidnsbypass SHARED
    ${NSB_CPP}/jni.c
    ${NSB_CPP}/elf_soname_patcher.c
    ${NSB_CPP}/nsbypass.c
    ${NSB_CPP}/nsbypass_dlfcn.c
    ${NSB_CPP}/utils.c
    ${NSB_CPP}/android_linker_ns.cpp)
set_target_properties(androidnsbypass PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_include_directories(androidnsbypass PUBLIC ${NSB_CPP}/include)
target_link_libraries(androidnsbypass ${log-lib})

set(POJAV_SRCS
    bigcoreaffinity.c
    egl_bridge.c
    ctxbridges/loader_dlopen.c
    ctxbridges/gl_bridge.c
    ctxbridges/osm_bridge.c
    ctxbridges/egl_loader.c
    ctxbridges/osmesa_loader.c
    ctxbridges/swap_interval_no_egl.c
    environ/environ.c
    jvm_hooks/emui_iterator_fix_hook.c
    jvm_hooks/java_exec_hooks.c
    jvm_hooks/lwjgl_dlopen_hook.c
    input_bridge_v3.c
    jre_launcher.c
    utils.c
    stdio_is.c)
list(TRANSFORM POJAV_SRCS PREPEND "${AME_JNI}/")
add_library(pojavexec SHARED ${POJAV_SRCS})
target_include_directories(pojavexec PRIVATE "${AME_JNI}" "${AME_JNI}/include")
target_compile_definitions(pojavexec PRIVATE ADRENO_POSSIBLE)
target_link_libraries(pojavexec androidnsbypass ${log-lib} dl android)
