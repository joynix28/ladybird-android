# The browser runs on Android alone: Gradle builds it in UI/Android. On a computer, the engine builds without an application,
# for its tests (Documentation/Testing.md), which find the resources here.
include(cmake/ResourceFiles.cmake)

add_custom_target(ladybird)
copy_resources_to_build("${CMAKE_BINARY_DIR}/${IN_BUILD_PREFIX}${CMAKE_INSTALL_DATADIR}/Lagom" ladybird)
add_dependencies(ladybird ${ladybird_helper_processes})
set_target_properties(${ladybird_helper_processes} PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/${IN_BUILD_PREFIX}${CMAKE_INSTALL_LIBEXECDIR}"
)
