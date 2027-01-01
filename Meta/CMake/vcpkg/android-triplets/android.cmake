# What the Android triplets share. Static libraries keep each helper a single file, which is what the package manager of
# Android installs, and only the release flavour is built.
include("${CMAKE_CURRENT_LIST_DIR}/../base-triplets/serialize-tool-acquisition.cmake" OPTIONAL)

set(VCPKG_CRT_LINKAGE static)
set(VCPKG_LIBRARY_LINKAGE static)
set(VCPKG_BUILD_TYPE release)
set(VCPKG_CMAKE_SYSTEM_NAME Android)

# The oldest Android that the application supports, which is Android 12.
set(VCPKG_CMAKE_SYSTEM_VERSION 31)

# Devices with memory pages of 16 KiB only load libraries that are aligned to them.
set(VCPKG_LINKER_FLAGS "-Wl,-z,max-page-size=16384")

# Ports that use Meson build tools for the build machine while they cross-compile, and vcpkg names none of its compilers.
set(VCPKG_MESON_NATIVE_FILE "${CMAKE_CURRENT_LIST_DIR}/meson-build-machine.ini")
list(APPEND VCPKG_HASH_ADDITIONAL_FILES "${CMAKE_CURRENT_LIST_FILE}" "${VCPKG_MESON_NATIVE_FILE}")
