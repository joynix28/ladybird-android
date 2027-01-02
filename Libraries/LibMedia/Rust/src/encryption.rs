/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! How the media of a protected stream is encrypted, as ISO/IEC 23001-7, Common Encryption, has it.

use libipc_rust::wire::{Decode, Encode};
use std::sync::Arc;

pub const BLOCK_SIZE: usize = 16;

pub type KeyID = [u8; BLOCK_SIZE];

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Encode, Decode)]
#[repr(u8)]
pub enum EncryptionScheme {
    // 'cenc': AES in counter mode.
    Counter,
    // 'cens': AES in counter mode, of some of the blocks.
    CounterWithPattern,
    // 'cbc1': AES with chained blocks.
    BlockChaining,
    // 'cbcs': AES with chained blocks, of some of the blocks, each subsample from the same initialization vector.
    BlockChainingWithPattern,
}

impl EncryptionScheme {
    pub fn from_scheme_type(scheme_type: [u8; 4]) -> Option<Self> {
        match &scheme_type {
            b"cenc" => Some(Self::Counter),
            b"cens" => Some(Self::CounterWithPattern),
            b"cbc1" => Some(Self::BlockChaining),
            b"cbcs" => Some(Self::BlockChainingWithPattern),
            _ => None,
        }
    }
}

// Of each run of blocks, the first are encrypted and the ones after them are not. No pattern encrypts every block.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Hash, Encode, Decode)]
#[repr(C)]
pub struct EncryptionPattern {
    pub encrypted_block_count: u8,
    pub clear_block_count: u8,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Hash, Encode, Decode)]
#[repr(C)]
pub struct Subsample {
    pub clear_size: u32,
    pub encrypted_size: u32,
}

// A key that a key system of the platform has, for the decoders of the platform, which never tell what it is.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct PlatformKey {
    // The UUID of the key system.
    pub key_system: [u8; 16],
    // The session of the key system that has the key.
    pub session_id: Vec<u8>,
}

// How the data of one coded frame is encrypted.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct FrameEncryption {
    pub scheme: EncryptionScheme,
    pub pattern: EncryptionPattern,
    pub key_id: KeyID,
    pub initialization_vector: [u8; BLOCK_SIZE],
    // The whole frame is encrypted if there are none.
    pub subsamples: Vec<Subsample>,
    // What a container cannot say. The frame can only be decoded with it.
    pub key: Option<Arc<PlatformKey>>,
}

// How the frames of a track are encrypted, unless they say otherwise themselves.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct TrackEncryption {
    pub scheme: EncryptionScheme,
    pub pattern: EncryptionPattern,
    pub is_protected: bool,
    pub default_key_id: KeyID,
    // The size of the initialization vectors that the frames bring with them, which is 0, 8 or 16.
    pub frame_initialization_vector_size: u8,
    // What the frames use if they bring none.
    pub constant_initialization_vector: Option<[u8; BLOCK_SIZE]>,
}

// An initialization vector of 8 bytes is followed by a count of the blocks, which starts at zero.
pub fn initialization_vector_from_bytes(bytes: &[u8]) -> Option<[u8; BLOCK_SIZE]> {
    let mut initialization_vector = [0u8; BLOCK_SIZE];
    if bytes.len() != 8 && bytes.len() != BLOCK_SIZE {
        return None;
    }
    initialization_vector[..bytes.len()].copy_from_slice(bytes);
    Some(initialization_vector)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn short_initialization_vectors_end_in_a_block_count() {
        assert_eq!(
            initialization_vector_from_bytes(&[1, 2, 3, 4, 5, 6, 7, 8]),
            Some([1, 2, 3, 4, 5, 6, 7, 8, 0, 0, 0, 0, 0, 0, 0, 0])
        );
        assert_eq!(initialization_vector_from_bytes(&[7; 16]), Some([7; 16]));
        assert_eq!(initialization_vector_from_bytes(&[7; 9]), None);
    }

    #[test]
    fn schemes_are_known_by_their_types() {
        assert_eq!(
            EncryptionScheme::from_scheme_type(*b"cenc"),
            Some(EncryptionScheme::Counter)
        );
        assert_eq!(
            EncryptionScheme::from_scheme_type(*b"cbcs"),
            Some(EncryptionScheme::BlockChainingWithPattern)
        );
        assert_eq!(EncryptionScheme::from_scheme_type(*b"piff"), None);
    }
}
