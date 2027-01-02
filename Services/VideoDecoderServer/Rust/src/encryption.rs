/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use crate::ipc_types::Media_CodedFrameEncryption;
use libmedia_rust::encryption::{FrameEncryption, PlatformKey};
use std::sync::Arc;

// Returns nothing if the sizes of what it has are not those that they must have. Whether the parts of the frame make up
// the frame is for the decoder to check.
pub fn frame_encryption_from_message(message: Media_CodedFrameEncryption) -> Option<Arc<FrameEncryption>> {
    Some(Arc::new(FrameEncryption {
        scheme: message.scheme,
        pattern: message.pattern,
        key_id: message.key_id.try_into().ok()?,
        initialization_vector: message.initialization_vector.try_into().ok()?,
        subsamples: message.subsamples,
        key: Some(Arc::new(PlatformKey {
            key_system: message.key_system.try_into().ok()?,
            session_id: message.session_id,
        })),
    }))
}

#[cfg(test)]
mod tests {
    use super::*;
    use libmedia_rust::encryption::{EncryptionPattern, EncryptionScheme, Subsample};

    fn message() -> Media_CodedFrameEncryption {
        Media_CodedFrameEncryption {
            scheme: EncryptionScheme::BlockChainingWithPattern,
            pattern: EncryptionPattern {
                encrypted_block_count: 1,
                clear_block_count: 9,
            },
            key_id: vec![1; 16],
            initialization_vector: vec![2; 16],
            subsamples: vec![Subsample {
                clear_size: 5,
                encrypted_size: 32,
            }],
            key_system: vec![3; 16],
            session_id: vec![4, 5],
        }
    }

    #[test]
    fn encryption_comes_with_its_key() {
        let encryption = frame_encryption_from_message(message()).unwrap();
        assert_eq!(encryption.key_id, [1; 16]);
        assert_eq!(encryption.initialization_vector, [2; 16]);
        assert_eq!(encryption.subsamples.len(), 1);
        let key = encryption.key.as_ref().unwrap();
        assert_eq!(key.key_system, [3; 16]);
        assert_eq!(key.session_id, [4, 5]);
    }

    #[test]
    fn identifiers_of_other_sizes_are_refused() {
        for change in [
            |message: &mut Media_CodedFrameEncryption| message.key_id.truncate(8),
            |message: &mut Media_CodedFrameEncryption| message.initialization_vector.truncate(8),
            |message: &mut Media_CodedFrameEncryption| message.key_system.clear(),
        ] {
            let mut message = message();
            change(&mut message);
            assert!(frame_encryption_from_message(message).is_none());
        }
    }
}
