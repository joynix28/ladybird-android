# The engine's half of the Android application: a library that the application loads, through which it starts the Hub and
# is the Hub's UI. UI/Qt is the same for the other systems.

include(${LADYBIRD_SOURCE_DIR}/UI/cmake/ResourceFiles.cmake)

add_library(androidui SHARED
    Engine.cpp
    EngineEntryPoints.cpp
    FramePainter.cpp
    HubConnection.cpp
    JavaApplication.cpp
    PageSurface.cpp
    Tab.cpp
)
target_include_directories(androidui PRIVATE ${CMAKE_CURRENT_BINARY_DIR}/../../.. ${LADYBIRD_SOURCE_DIR} ${LADYBIRD_SOURCE_DIR}/Services)
# NB: ANGLE, which pages get WebGL from, has libraries of the same names. Those of the system are the shared ones.
target_link_libraries(androidui PRIVATE hubipc AK LibCore LibGfx LibHTTP LibIPC LibURL LibWebCommon LibWebView android log "-l:libEGL.so" "-l:libGLESv3.so")
# Only the functions that the application calls are visible outside of the library. The rest of it can then not be taken
# for, or replaced by, something of the same name in the libraries of the system that share the process.
target_link_options(androidui PRIVATE
    "LINKER:--exclude-libs,ALL"
    "LINKER:--version-script=${CMAKE_CURRENT_SOURCE_DIR}/exports.map"
    "LINKER:-Bsymbolic"
    "LINKER:--gc-sections"
)
set_target_properties(androidui PROPERTIES
    LINK_DEPENDS "${CMAKE_CURRENT_SOURCE_DIR}/exports.map"
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/bin"
)

# The package step of Meta/Android/build-engine.sh installs the resources from here into the application.
install_ladybird_resources("." ladybird_AndroidResources)
add_dependencies(androidui generate_licenses)
