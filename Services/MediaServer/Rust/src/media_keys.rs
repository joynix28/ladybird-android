/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The keys that the key systems of the platform have for the media of this process.

use crate::ipc_types::{Media_CodedFrameEncryption, Media_PlatformMediaKey};
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr};
use libmedia_rust::encryption::{FrameEncryption, KeyID, PlatformKey};
use std::collections::HashMap;
use std::sync::{Arc, Mutex, OnceLock};

// A page can ask for keys without end, and the ones that it asked for last are those it plays with.
const MAXIMUM_KEY_COUNT: usize = 1024;

fn known_keys() -> &'static Mutex<HashMap<KeyID, Arc<PlatformKey>>> {
    static KNOWN_KEYS: OnceLock<Mutex<HashMap<KeyID, Arc<PlatformKey>>>> = OnceLock::new();
    KNOWN_KEYS.get_or_init(Mutex::default)
}

pub(crate) fn platform_key_from_message(key: &Media_PlatformMediaKey) -> Option<(KeyID, PlatformKey)> {
    Some((
        key.key_id.as_slice().try_into().ok()?,
        PlatformKey {
            key_system: key.key_system.as_slice().try_into().ok()?,
            session_id: key.session_id.clone(),
        },
    ))
}

pub(crate) fn remember_platform_keys(keys: Vec<(KeyID, PlatformKey)>) {
    let mut known_keys = known_keys().lock().unwrap();
    if known_keys.len().saturating_add(keys.len()) > MAXIMUM_KEY_COUNT {
        known_keys.clear();
    }
    for (key_id, key) in keys.into_iter().take(MAXIMUM_KEY_COUNT) {
        known_keys.insert(key_id, Arc::new(key));
    }
}

// How a frame is encrypted, with the key that a decoder of the platform finds.
pub(crate) fn encryption_to_send(encryption: &FrameEncryption) -> DecoderErrorOr<Media_CodedFrameEncryption> {
    let Some(key) = known_keys().lock().unwrap().get(&encryption.key_id).cloned() else {
        return Err(DecoderError::with_description(
            DecoderErrorCategory::Invalid,
            "No key system has the key of a frame",
        ));
    };
    Ok(Media_CodedFrameEncryption {
        scheme: encryption.scheme,
        pattern: encryption.pattern,
        key_id: encryption.key_id.to_vec(),
        initialization_vector: encryption.initialization_vector.to_vec(),
        subsamples: encryption.subsamples.clone(),
        key_system: key.key_system.to_vec(),
        session_id: key.session_id.clone(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use libmedia_rust::encryption::{EncryptionPattern, EncryptionScheme, Subsample};

    fn encryption_with_key(key_id: KeyID) -> FrameEncryption {
        FrameEncryption {
            scheme: EncryptionScheme::Counter,
            pattern: EncryptionPattern::default(),
            key_id,
            initialization_vector: [7; 16],
            subsamples: vec![Subsample {
                clear_size: 5,
                encrypted_size: 32,
            }],
            key: None,
        }
    }

    #[test]
    fn a_frame_is_sent_with_the_session_of_its_key() {
        let key = Media_PlatformMediaKey {
            key_id: vec![1; 16],
            key_system: vec![2; 16],
            session_id: vec![3, 4],
        };
        remember_platform_keys(vec![platform_key_from_message(&key).unwrap()]);
        let sent = encryption_to_send(&encryption_with_key([1; 16])).unwrap();
        assert_eq!(sent.key_system, [2; 16]);
        assert_eq!(sent.session_id, [3, 4]);
        assert_eq!(sent.subsamples.len(), 1);
    }

    #[test]
    fn a_frame_without_a_key_is_not_sent() {
        assert!(encryption_to_send(&encryption_with_key([9; 16])).is_err());
    }

    #[test]
    fn a_key_of_another_size_is_none() {
        let key = Media_PlatformMediaKey {
            key_id: vec![1; 15],
            key_system: vec![2; 16],
            session_id: Vec::new(),
        };
        assert!(platform_key_from_message(&key).is_none());
    }
}
