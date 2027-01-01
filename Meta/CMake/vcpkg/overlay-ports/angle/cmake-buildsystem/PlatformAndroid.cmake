# ANGLE draws with the OpenGL ES of the system, which every phone has.
list(APPEND ANGLE_DEFINITIONS USE_SYSTEM_EGL)
include(linux.cmake)

if (USE_ANGLE_EGL OR ENABLE_WEBGL)
    list(APPEND ANGLE_SOURCES
        ${gl_backend_sources}

        ${angle_dma_buf_sources}

        ${libangle_gpu_info_util_sources}
        ${libangle_gpu_info_util_android_sources}
    )

    list(APPEND ANGLE_DEFINITIONS
        ANGLE_ENABLE_OPENGL
    )
endif ()
