#!/usr/bin/env bash
# Builds the Ladybird engine for Android, and packages it for the application in UI/Android.
#
# Usage: Meta/Android/build-engine.sh <configure|build|package|all> <arm64-v8a|x86_64>
#
# Needs ANDROID_NDK_HOME, which names an NDK of version 29 or newer. VCPKG_ROOT names a checkout of vcpkg, which is made
# if it is missing. Documentation/Android/Building.md lists the packages that the build machine needs.

set -euo pipefail

script_directory=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
source_directory=$(cd -- "${script_directory}/../.." && pwd)

usage() {
    echo "Usage: $0 <configure|build|package|all> <arm64-v8a|x86_64>" >&2
    exit 1
}

[[ $# -eq 2 ]] || usage
step=$1
abi=$2

case "${abi}" in
    arm64-v8a)
        vcpkg_triplet=arm64-android
        rust_target=aarch64-linux-android
        ;;
    x86_64)
        vcpkg_triplet=x64-android
        rust_target=x86_64-linux-android
        ;;
    *)
        usage
        ;;
esac

: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the directory of an Android NDK of version 29 or newer}"
export ANDROID_NDK_HOME
export VCPKG_ROOT="${VCPKG_ROOT:-${source_directory}/Build/android/vcpkg}"
export VCPKG_DISABLE_METRICS=1

# The sources of the dependencies come from the mirror of the Ladybird project first, which spares flaky hosts.
export X_VCPKG_ASSET_SOURCES="${X_VCPKG_ASSET_SOURCES:-clear;x-azurl,https://vcpkg-assets.ladybird.org/source-assets/,,read}"

build_directory="${source_directory}/Build/android/${abi}"
package_directory="${source_directory}/UI/Android/engine/${abi}"

# What the browser calls itself to sites and to extensions. The application has its name in UI/Android/app/src/main/res.
browser_name=Lagon

# The oldest Android that the application runs on. The triplets in Meta/CMake/vcpkg/android-triplets name it too.
minimum_api_level=31

# The library that the application loads, and the programs of the browser besides the application itself. Android installs
# only files that are named like libraries, so each of the programs goes into the package as lib<name>.so.
targets=(
    androidui
    AudioServer
    CameraServer
    Compositor
    Hub
    ImageDecoder
    MediaServer
    RequestServer
    SystemProbe
    VideoDecoderServer
    WebContent
    WebRTCClient
)

set_up_vcpkg() {
    local baseline
    baseline=$(python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))["builtin-baseline"])' "${source_directory}/vcpkg.json")

    if [[ ! -d "${VCPKG_ROOT}/.git" ]]; then
        mkdir -p "${VCPKG_ROOT}"
        git -C "${VCPKG_ROOT}" init --quiet
        git -C "${VCPKG_ROOT}" remote add origin https://github.com/microsoft/vcpkg.git
    fi
    if [[ "$(git -C "${VCPKG_ROOT}" rev-parse HEAD 2>/dev/null || true)" != "${baseline}" ]]; then
        # vcpkg reads the versions of its ports from the history, so this fetches all of it.
        git -C "${VCPKG_ROOT}" fetch --quiet origin "${baseline}"
        git -C "${VCPKG_ROOT}" checkout --quiet --force "${baseline}"
    fi
    if [[ ! -x "${VCPKG_ROOT}/vcpkg" ]]; then
        local attempt
        for attempt in 1 2 3; do
            "${VCPKG_ROOT}/bootstrap-vcpkg.sh" -disableMetrics && break
            [[ "${attempt}" -lt 3 ]] || exit 1
            sleep 10
        done
    fi
}

configure() {
    set_up_vcpkg
    rustup target add --toolchain "$(cd "${source_directory}" && rustup show active-toolchain | cut -d' ' -f1)" "${rust_target}"

    cmake -S "${source_directory}" -B "${build_directory}" -G Ninja \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_TOOLCHAIN_FILE="${VCPKG_ROOT}/scripts/buildsystems/vcpkg.cmake" \
        -DVCPKG_CHAINLOAD_TOOLCHAIN_FILE="${ANDROID_NDK_HOME}/build/cmake/android.toolchain.cmake" \
        -DVCPKG_OVERLAY_TRIPLETS="${source_directory}/Meta/CMake/vcpkg/android-triplets" \
        -DVCPKG_TARGET_TRIPLET="${vcpkg_triplet}" \
        -DVCPKG_HOST_TRIPLET=x64-linux-release \
        -DVCPKG_INSTALL_OPTIONS="--no-print-usage;--clean-after-build" \
        -DANDROID_ABI="${abi}" \
        -DANDROID_PLATFORM="android-${minimum_api_level}" \
        -DANDROID_STL=c++_static \
        -DRUST_TARGET_TRIPLE="${rust_target}" \
        -DENABLE_GUI_TARGETS=ON \
        -DENABLE_INSTALL_HEADERS=OFF \
        -DLADYBIRD_ENABLE_UPDATE_CHECK=OFF \
        -DLADYBIRD_BROWSER_NAME="${browser_name}" \
        "${LADYBIRD_ANDROID_CMAKE_OPTIONS[@]}"
}

build() {
    # Every error is worth knowing when a build takes hours, so the build goes on with what does not depend on a failure.
    cmake --build "${build_directory}" --target "${targets[@]}" -- -k 0
}

package() {
    local strip="${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
    local libraries="${package_directory}/jniLibs/${abi}"

    # The names of the functions, which a profile and the trace of a crash need: see Documentation/Android/Building.md.
    local symbols="${build_directory}/symbols"
    local objcopy="${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-objcopy"

    rm -rf "${package_directory}" "${symbols}"
    mkdir -p "${libraries}" "${symbols}"

    "${strip}" --strip-unneeded -o "${libraries}/libandroidui.so" "${build_directory}/bin/libandroidui.so"
    "${objcopy}" --only-keep-debug "${build_directory}/bin/libandroidui.so" "${symbols}/libandroidui.so"
    local executable
    for executable in "${build_directory}"/bin/ladybird-*; do
        [[ -f "${executable}" && -x "${executable}" ]] || continue
        "${strip}" --strip-unneeded -o "${libraries}/lib$(basename "${executable}").so" "${executable}"
        "${objcopy}" --only-keep-debug "${executable}" "${symbols}/lib$(basename "${executable}").so"
    done
    # An application without one of these starts, and then cannot open a page.
    local program
    for program in hub render net image media gpu; do
        [[ -f "${libraries}/libladybird-${program}.so" ]] || { echo "The engine has no ladybird-${program}" >&2; exit 1; }
    done

    cmake --install "${build_directory}" --component ladybird_AndroidResources --prefix "${build_directory}/resources"
    python3 "${script_directory}/package-resources.py" "${build_directory}/resources" "${package_directory}/assets/engine-resources.zip"
    ls -l "${libraries}" "${package_directory}/assets"
}

# Options for CMake that a developer adds, separated by spaces.
read -r -a LADYBIRD_ANDROID_CMAKE_OPTIONS <<< "${LADYBIRD_ANDROID_CMAKE_FLAGS:-}"

case "${step}" in
    configure) configure ;;
    build) build ;;
    package) package ;;
    all)
        configure
        build
        package
        ;;
    *) usage ;;
esac
