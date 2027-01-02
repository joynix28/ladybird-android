/*
 * Copyright (c) 2025, stelar7 <dudedbz@gmail.com>
 * Copyright (c) 2026-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use ak::Utf16String;
use serde_json::Value as Json;

use super::encrypted_media_extensions::MediaKeyRestrictions;
use super::media_key_system_access::MediaKeySystemConfiguration;
use crate::media_source_extensions::media_source::type_is_supported;

pub(crate) trait KeySystem {
    fn supports_init_data_type(&self, init_data_type: &Utf16String) -> bool;
    fn supports_encryption_scheme(&self, encryption_scheme: &Utf16String) -> bool;
    fn supports_robustness(&self, robustness: &Utf16String) -> bool;
    fn definitely_supports_playback(
        &self,
        container: &str,
        media_types: &str,
        encryption_scheme: Option<&Utf16String>,
        robustness: &Utf16String,
        accumulated_configuration: &MediaKeySystemConfiguration,
        restrictions: &MediaKeyRestrictions,
    ) -> bool;
}

/// A key system of the platform, as the application that holds it describes it.
#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub(crate) struct PlatformKeySystem {
    pub(crate) uuid: Vec<u8>,
    init_data_types: Vec<String>,
    encryption_schemes: Vec<String>,
    robustness_levels: Vec<String>,
}

fn strings_of(value: &Json) -> Vec<String> {
    value
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|string| string.as_str().map(str::to_owned))
        .collect()
}

fn names(list: &[String], name: &Utf16String) -> bool {
    list.iter().any(|listed| *name == *listed.as_str())
}

impl PlatformKeySystem {
    /// What the answer of the application to the question for access says, or nothing if it makes no sense.
    pub(crate) fn from_answer(answer: &Json) -> Option<Self> {
        Some(Self {
            uuid: super::host::decode(&answer["uuid"]).filter(|uuid| uuid.len() == 16)?,
            init_data_types: strings_of(&answer["initDataTypes"]),
            encryption_schemes: strings_of(&answer["encryptionSchemes"]),
            robustness_levels: strings_of(&answer["robustness"]),
        })
    }
}

impl KeySystem for PlatformKeySystem {
    fn supports_init_data_type(&self, init_data_type: &Utf16String) -> bool {
        names(&self.init_data_types, init_data_type)
    }

    fn supports_encryption_scheme(&self, encryption_scheme: &Utf16String) -> bool {
        names(&self.encryption_schemes, encryption_scheme)
    }

    fn supports_robustness(&self, robustness: &Utf16String) -> bool {
        robustness.is_empty() || names(&self.robustness_levels, robustness)
    }

    fn definitely_supports_playback(
        &self,
        container: &str,
        media_types: &str,
        _encryption_scheme: Option<&Utf16String>,
        _robustness: &Utf16String,
        _accumulated_configuration: &MediaKeySystemConfiguration,
        _restrictions: &MediaKeyRestrictions,
    ) -> bool {
        // NB: Only the ISO base media file format says here how its media is encrypted.
        if container != "video/mp4" && container != "audio/mp4" {
            return false;
        }
        // NB: Each codec is asked for by itself, as a container may name several.
        media_types.split(',').all(|codec| {
            let codec = codec.trim();
            !codec.contains(['"', '\\'])
                && type_is_supported(&Utf16String::from_utf8(&format!("{container}; codecs=\"{codec}\"")))
        })
    }
}
