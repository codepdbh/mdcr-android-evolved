# The native part of the APK: SDL2 from source, then the game (the repo's own
# CMakeLists.txt) as libmain.so, which SDL's activity loads (ADR 0010).
cmake_minimum_required(VERSION 3.16)
# Optimised in every variant: a debug APK differs in its Java side only.
# Gradle's debug variant asks for Debug, which built the runtime (renderer,
# kernel, audio) at -O0 -- far too slow on a Switch's CPU.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)
project(mcdub3_android C CXX)

# SDL2, shared: libSDL2.so, loaded by SDLActivity before libmain.so.
set(SDL_SHARED ON CACHE BOOL "" FORCE)
set(SDL_STATIC OFF CACHE BOOL "" FORCE)
set(SDL_TEST OFF CACHE BOOL "" FORCE)
if(CMAKE_SIZEOF_VOID_P EQUAL 4)         # the game has files over 2 GB
    add_compile_definitions(_FILE_OFFSET_BITS=64)
endif()
add_subdirectory(${MC3_SDL_DIR} SDL2)
if(NOT TARGET SDL2::SDL2)
    add_library(SDL2::SDL2 ALIAS SDL2)
endif()
# find_package(SDL2) in the toolkit: the target above already is SDL2.
file(WRITE ${CMAKE_BINARY_DIR}/sdl2cfg/SDL2Config.cmake "set(SDL2_FOUND TRUE)\n")
set(SDL2_DIR ${CMAKE_BINARY_DIR}/sdl2cfg CACHE PATH "" FORCE)

# Profile-guided: MC3_PGO=gen builds the recording game (it writes
# files/mdcr.profraw when it leaves the screen), MC3_PGO=<x.profdata> the one
# laid out and inlined after it. tools/pgo.sh does both.
if(MC3_PGO STREQUAL "gen")
    add_compile_options(-fprofile-generate)
    add_compile_definitions(MC3_PGO_GEN)
    add_link_options(-fprofile-generate)
elseif(MC3_PGO AND EXISTS "${MC3_PGO}")
    add_compile_options(-fprofile-use=${MC3_PGO} -ffunction-sections
        -Wno-profile-instr-unprofiled -Wno-profile-instr-out-of-date -Wno-backend-plugin)
    set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${MC3_PGO}")
endif()
add_subdirectory(${MC3_REPO} mcdub3)
