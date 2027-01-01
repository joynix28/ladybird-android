/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! Matches installed fonts by the list of fonts of Android.

use super::android_font_list::{FontList, ListedFont};
use super::matcher::{SystemFontMatch, load, loadable_file};
use crate::face::FfiFaceStyle;
use crate::font::FfiFontRequest;
use ak::Utf16FlyString;
use std::sync::LazyLock;

/// The list of the system. It never changes while the system runs, as the system partition is read-only.
static FONT_LIST: LazyLock<FontList> = LazyLock::new(|| {
    // Android 15 split the list and keeps the older file for applications that read it.
    ["/system/etc/font_fallback.xml", "/system/etc/fonts.xml"]
        .into_iter()
        .find_map(|path| std::fs::read_to_string(path).ok())
        .map_or_else(FontList::default, |xml| FontList::parse(&xml))
});

fn match_of(font: &ListedFont) -> Option<SystemFontMatch> {
    let path = [b"/system/fonts/", font.file_name.as_bytes()].concat();
    loadable_file(&path, font.ttc_index).map(SystemFontMatch::File)
}

pub(super) fn match_family_style(family: &Utf16FlyString, style: FfiFaceStyle) -> Option<SystemFontMatch> {
    FONT_LIST
        .family(&family.to_utf8())?
        .font_for_style(style.weight, style.slope != 0)
        .and_then(match_of)
}

/// NB: The list has no fallback fonts per family, so the base family does not matter.
pub(super) fn match_code_point(
    code_point: u32,
    _base_family: &Utf16FlyString,
    style: FfiFaceStyle,
    prefer_color_emoji: bool,
) -> Option<SystemFontMatch> {
    FONT_LIST.fallback_families(prefer_color_emoji).find_map(|family| {
        let font = match_of(family.font_for_style(style.weight, style.slope != 0)?)?;
        load(font.clone())?
            .font_for(&FfiFontRequest::at_size(16.0))
            .contains_glyph(code_point)
            .then_some(font)
    })
}

/// The family that the font names itself, which is the one that the catalog of the installed fonts lists it under.
pub(super) fn resolve_family(family: &Utf16FlyString, weight: u16, slope: u8) -> Option<Utf16FlyString> {
    let style = FfiFaceStyle {
        weight,
        width: 5,
        slope,
    };
    Some(load(match_family_style(family, style)?)?.facts().family.clone())
}
