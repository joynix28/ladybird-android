# Finds the libraries for WebP images, as the targets WebP::webp, WebP::webpdecoder and WebP::webpdemux.

find_path(WebP_INCLUDE_DIR webp/decode.h)
set(_webp_variables WebP_INCLUDE_DIR)
foreach (library IN ITEMS webp webpdecoder webpdemux)
    find_library(WebP_${library}_LIBRARY NAMES ${library} lib${library})
    list(APPEND _webp_variables WebP_${library}_LIBRARY)
endforeach ()

include(FindPackageHandleStandardArgs)
find_package_handle_standard_args(WebP REQUIRED_VARS ${_webp_variables})
mark_as_advanced(${_webp_variables})

if (WebP_FOUND)
    foreach (library IN ITEMS webp webpdecoder webpdemux)
        if (NOT TARGET WebP::${library})
            add_library(WebP::${library} UNKNOWN IMPORTED GLOBAL)
            set_target_properties(WebP::${library} PROPERTIES
                IMPORTED_LOCATION "${WebP_${library}_LIBRARY}"
                INTERFACE_INCLUDE_DIRECTORIES "${WebP_INCLUDE_DIR}"
            )
        endif ()
    endforeach ()
    # The other two are made of parts of the first.
    target_link_libraries(WebP::webpdecoder INTERFACE WebP::webp)
    target_link_libraries(WebP::webpdemux INTERFACE WebP::webp)
endif ()
unset(_webp_variables)
