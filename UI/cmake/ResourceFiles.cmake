set(FONTS
    NotoEmoji.ttf
    SerenitySans-Regular.ttf
)
list(TRANSFORM FONTS PREPEND "${LADYBIRD_SOURCE_DIR}/Base/res/fonts/")

# NB: The application has its own screens for what Ladybird shows on pages of its own, such as its settings, its history and
#     its bookmarks. Those pages stay out of it, so nothing opens them by their addresses either.
set(16x16_ICONS
    open-parent-directory.png
    page-licenses.svg
)
set(32x32_ICONS
    filetype-folder.png
    filetype-unknown.png
)
list(TRANSFORM 16x16_ICONS PREPEND "${LADYBIRD_SOURCE_DIR}/Base/res/icons/16x16/")
list(TRANSFORM 32x32_ICONS PREPEND "${LADYBIRD_SOURCE_DIR}/Base/res/icons/32x32/")

set(INTERNAL_RESOURCES
    ladybird.css
    utils.js
    WebCompat.json
)
list(TRANSFORM INTERNAL_RESOURCES PREPEND "${LADYBIRD_SOURCE_DIR}/Base/res/ladybird/")
if (NOTO_EMOJI_FONT)
    list(APPEND INTERNAL_RESOURCES "${NOTO_EMOJI_FONT}")
endif()

set(ABOUT_PAGES "${LADYBIRD_SOURCE_DIR}/Base/res/ladybird/about-pages/licenses.html")

set(THEMES
    Default.ini
    Dark.ini
)
list(TRANSFORM THEMES PREPEND "${LADYBIRD_SOURCE_DIR}/Base/res/themes/")

function(copy_resource_set subdir)
    cmake_parse_arguments(PARSE_ARGV 1 "COPY" "" "TARGET;DESTINATION" "RESOURCES")
    set(inputs ${COPY_RESOURCES})

    if (NOT inputs)
        return()
    endif()

    set(outputs "")
    foreach (input IN LISTS inputs)
        get_filename_component(input_name "${input}" NAME)
        list(APPEND outputs "${COPY_DESTINATION}/${subdir}/${input_name}")
    endforeach()

    add_custom_command(
        OUTPUT ${outputs}
        DEPENDS ${inputs}
        COMMAND "${CMAKE_COMMAND}" -E make_directory "${COPY_DESTINATION}/${subdir}"
        COMMAND "${CMAKE_COMMAND}" -E copy_if_different "${inputs}" "${COPY_DESTINATION}/${subdir}"
        COMMAND_EXPAND_LISTS
        VERBATIM
    )
    string(REPLACE "/" "_" subdir_underscores "${subdir}")
    set(target_name "copy_${subdir_underscores}_resources_to_build")
    while (TARGET ${target_name})
        set(target_name "${target_name}_")
    endwhile()
    add_custom_target(${target_name} DEPENDS ${outputs})
    add_dependencies(ladybird_codegen_accumulator ${target_name})
    add_dependencies("${COPY_TARGET}_build_resource_files" ${target_name})
endfunction()

function(copy_resources_to_build base_directory bundle_target)
    add_custom_target("${bundle_target}_build_resource_files")

    copy_resource_set(fonts RESOURCES ${FONTS}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    copy_resource_set(icons/16x16 RESOURCES ${16x16_ICONS}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    copy_resource_set(icons/32x32 RESOURCES ${32x32_ICONS}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    copy_resource_set(themes RESOURCES ${THEMES}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    copy_resource_set(ladybird RESOURCES ${INTERNAL_RESOURCES}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    set_source_files_properties("${LADYBIRD_LICENSES_FILE}" PROPERTIES GENERATED TRUE)
    copy_resource_set(ladybird RESOURCES "${LADYBIRD_LICENSES_FILE}"
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )
    add_dependencies(${bundle_target} generate_licenses)

    copy_resource_set(ladybird/about-pages RESOURCES ${ABOUT_PAGES}
        DESTINATION ${base_directory} TARGET ${bundle_target}
    )

    add_dependencies(${bundle_target} "${bundle_target}_build_resource_files")
endfunction()

function(install_ladybird_resources destination component)
    install(FILES ${FONTS} DESTINATION "${destination}/fonts" COMPONENT ${component})
    install(FILES ${16x16_ICONS} DESTINATION "${destination}/icons/16x16" COMPONENT ${component})
    install(FILES ${32x32_ICONS} DESTINATION "${destination}/icons/32x32" COMPONENT ${component})
    install(FILES ${THEMES} DESTINATION "${destination}/themes" COMPONENT ${component})
    install(FILES ${INTERNAL_RESOURCES} "${LADYBIRD_LICENSES_FILE}" DESTINATION "${destination}/ladybird"
        COMPONENT ${component})
    install(FILES ${ABOUT_PAGES} DESTINATION "${destination}/ladybird/about-pages" COMPONENT ${component})
endfunction()
