cmake_minimum_required(VERSION 3.22.1)
project("native_webp" C CXX)

# Images are far too slow to process without optimization, so debug builds are optimized as well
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
