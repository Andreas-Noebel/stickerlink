cmake_minimum_required(VERSION 3.22.1)
project("native_webp" C CXX)

# Images and sounds are far too slow to process without optimization, so debug builds are optimized as well
add_compile_options($<$<CONFIG:Debug>:-O2>)

# Only the library is needed, not the command line tools of libwebp
foreach(TOOL ANIM_UTILS CWEBP DWEBP GIF2WEBP IMG2WEBP VWEBP WEBPINFO WEBPMUX EXTRAS)
    set(WEBP_BUILD_${TOOL} OFF CACHE BOOL "" FORCE)
endforeach()
set(BUILD_SHARED_LIBS OFF)
add_subdirectory(webp EXCLUDE_FROM_ALL)

add_library(native_webp SHARED webp_jni.cpp outline_jni.cpp)
target_link_options(native_webp PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
target_link_libraries(native_webp webp webpdemux libwebpmux jnigraphics)

# Its own build script is not used, because it needs many files for features that are switched off.
# The generic code is fast enough: a sound has at most 10 seconds.
file(GLOB OPUS_SOURCES CONFIGURE_DEPENDS
        opus/celt/*.c opus/silk/*.c opus/silk/float/*.c opus/src/*.c)
add_library(opus STATIC ${OPUS_SOURCES})
target_include_directories(opus PUBLIC opus/include PRIVATE opus opus/celt opus/silk opus/silk/float)
target_compile_definitions(opus PRIVATE
        OPUS_BUILD VAR_ARRAYS HAVE_LRINT HAVE_LRINTF ENABLE_HARDENING PACKAGE_VERSION="1.6.1")
target_compile_options(opus PRIVATE -ffunction-sections -fdata-sections -fvisibility=hidden)

add_library(native_opus SHARED opus_jni.cpp)
target_link_options(native_opus PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
target_link_libraries(native_opus opus)
