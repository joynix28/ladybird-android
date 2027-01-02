/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The interface of `content_blocker` to C++, for the rules of this module.

use super::SiteRules;
use crate::rust_panic::abort_on_panic;
use liburl_rust::BasicParseOptions;
use liburl_rust::Url;
use liburl_rust::basic_parse;
use std::ffi::c_void;

#[repr(C)]
#[derive(Default)]
pub struct ContentBlockerString {
    data: *mut u8,
    length: usize,
}

#[repr(C)]
#[derive(Default)]
pub struct ContentBlockerResult {
    blocked: bool,
    rewritten_url: ContentBlockerString,
    redirect: ContentBlockerString,
}

/// The rules, under the name that C++ has for them.
pub struct ContentBlockerEngine(SiteRules);

/// The bytes as a URL, or none where they are not one.
fn as_url(bytes: ak::Span<'_, u8>) -> Option<Url> {
    basic_parse(std::str::from_utf8(bytes.as_slice()).ok()?, BasicParseOptions::new())
}

fn string_to_ffi(string: String) -> ContentBlockerString {
    if string.is_empty() {
        return ContentBlockerString {
            data: std::ptr::null_mut(),
            length: 0,
        };
    }
    let bytes = string.into_bytes().into_boxed_slice();
    let length = bytes.len();
    ContentBlockerString {
        data: Box::into_raw(bytes).cast(),
        length,
    }
}

/// The form in which every process of the engine gets the rules, which is that of the application. Empty where the rules are not
/// UTF-8. C++ frees it with `rust_content_blocker_free_string`.
#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_compile(rules: ak::Span<'_, u8>) -> ContentBlockerString {
    abort_on_panic(|| match std::str::from_utf8(rules.as_slice()) {
        Ok(rules) => string_to_ffi(rules.to_owned()),
        Err(_) => ContentBlockerString::default(),
    })
}

/// Rules that C++ frees with `rust_content_blocker_free`, or null where they are not UTF-8. Calls `release` with `context` before
/// it returns.
///
/// # Safety
/// - `data` must be valid for reads of `length` bytes, which must not change, until `release` is called with `context`
#[unsafe(no_mangle)]
pub unsafe extern "C" fn rust_content_blocker_create(
    data: *const u8,
    length: usize,
    context: *mut c_void,
    release: unsafe extern "C" fn(*mut c_void),
) -> *mut ContentBlockerEngine {
    abort_on_panic(|| {
        // SAFETY: The caller promises that these bytes are valid until `release`.
        let rules = std::str::from_utf8(unsafe { ak::slice_from_raw_parts(data, length) })
            .ok()
            .map(SiteRules::from_lines);
        // SAFETY: The caller promises that `release` takes `context`, and nothing reads the bytes any more.
        unsafe { release(context) };
        rules.map_or(std::ptr::null_mut(), |rules| {
            Box::into_raw(Box::new(ContentBlockerEngine(rules)))
        })
    })
}

/// # Safety
/// - `engine` must be null or a valid pointer returned by `rust_content_blocker_create`
#[unsafe(no_mangle)]
pub unsafe extern "C" fn rust_content_blocker_free(engine: *mut ContentBlockerEngine) {
    abort_on_panic(|| {
        if !engine.is_null() {
            // SAFETY: The caller promises that this is a pointer from `rust_content_blocker_create`.
            drop(unsafe { Box::from_raw(engine) });
        }
    });
}

#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_csp_directives(
    engine: Option<&ContentBlockerEngine>,
    url: ak::Span<'_, u8>,
    source_url: ak::Span<'_, u8>,
    request_type: ak::Span<'_, u8>,
    _method: ak::Span<'_, u8>,
) -> ContentBlockerString {
    abort_on_panic(|| {
        let (Some(ContentBlockerEngine(rules)), Some(url), Ok(kind)) =
            (engine, as_url(url), std::str::from_utf8(request_type.as_slice()))
        else {
            return ContentBlockerString::default();
        };
        string_to_ffi(rules.policy(&url, as_url(source_url).as_ref(), kind))
    })
}

#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_check(
    engine: Option<&ContentBlockerEngine>,
    url: ak::Span<'_, u8>,
    source_url: ak::Span<'_, u8>,
    request_type: ak::Span<'_, u8>,
    _method: ak::Span<'_, u8>,
) -> ContentBlockerResult {
    abort_on_panic(|| {
        let (Some(ContentBlockerEngine(rules)), Some(url), Ok(kind)) =
            (engine, as_url(url), std::str::from_utf8(request_type.as_slice()))
        else {
            return ContentBlockerResult::default();
        };
        ContentBlockerResult {
            blocked: rules.blocks(&url, as_url(source_url).as_ref(), kind),
            ..Default::default()
        }
    })
}

#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_has_cosmetic_rules(engine: Option<&ContentBlockerEngine>) -> bool {
    abort_on_panic(|| engine.is_some_and(|ContentBlockerEngine(rules)| rules.has_styles()))
}

/// NB: The style is for the whole page, so the classes and IDs in it make no difference.
#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_cosmetic_css(
    engine: Option<&ContentBlockerEngine>,
    url: ak::Span<'_, u8>,
    _classes: ak::Span<'_, u8>,
    _ids: ak::Span<'_, u8>,
) -> ContentBlockerString {
    abort_on_panic(|| match (engine, as_url(url)) {
        (Some(ContentBlockerEngine(rules)), Some(url)) => string_to_ffi(rules.style(&url)),
        _ => ContentBlockerString::default(),
    })
}

#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_removal_rules(
    _engine: Option<&ContentBlockerEngine>,
    _url: ak::Span<'_, u8>,
    _context: *mut c_void,
    _append: extern "C" fn(*mut c_void, ak::Span<'_, u8>, ak::Span<'_, u8>, bool, bool, bool),
) {
}

#[unsafe(no_mangle)]
pub extern "C" fn rust_content_blocker_has_generic_cosmetic_selectors(
    _engine: Option<&ContentBlockerEngine>,
    _url: ak::Span<'_, u8>,
    _classes: ak::Span<'_, u8>,
    _ids: ak::Span<'_, u8>,
) -> bool {
    false
}

/// # Safety
/// - `data` and `length` must match a string returned by this module
#[unsafe(no_mangle)]
pub unsafe extern "C" fn rust_content_blocker_free_string(data: *mut u8, length: usize) {
    abort_on_panic(|| {
        if !data.is_null() {
            // SAFETY: The caller promises that this is a string from `string_to_ffi`.
            drop(unsafe { Box::from_raw(std::ptr::slice_from_raw_parts_mut(data, length)) });
        }
    });
}
