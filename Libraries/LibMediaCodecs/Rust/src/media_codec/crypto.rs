/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use super::ndk::{Crypto, CryptoInfo, CryptoMode};
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr};
use libmedia_rust::encryption::{EncryptionScheme, FrameEncryption, PlatformKey, Subsample};

pub fn open_crypto(key: &PlatformKey) -> DecoderErrorOr<Crypto> {
    Crypto::new(&key.key_system, &key.session_id)
}

// Tells a decoder how a frame is encrypted. The parts of the frame have to cover all of its data.
pub fn crypto_info(
    encryption: &FrameEncryption,
    subsamples: &[Subsample],
    data_size: usize,
) -> DecoderErrorOr<CryptoInfo> {
    let mut clear_sizes: Vec<usize> = subsamples.iter().map(|part| part.clear_size as usize).collect();
    let mut encrypted_sizes: Vec<usize> = subsamples.iter().map(|part| part.encrypted_size as usize).collect();
    if subsamples.is_empty() {
        clear_sizes.push(0);
        encrypted_sizes.push(data_size);
    }
    let covered_size = clear_sizes
        .iter()
        .chain(&encrypted_sizes)
        .try_fold(0usize, |sum, size| sum.checked_add(*size));
    if covered_size != Some(data_size) {
        return Err(DecoderError::corrupted(
            "The encrypted parts of a frame do not make up the frame",
        ));
    }
    let (mode, has_pattern) = match encryption.scheme {
        EncryptionScheme::Counter => (CryptoMode::Counter, false),
        EncryptionScheme::CounterWithPattern => (CryptoMode::Counter, true),
        EncryptionScheme::BlockChaining => (CryptoMode::BlockChaining, false),
        EncryptionScheme::BlockChainingWithPattern => (CryptoMode::BlockChaining, true),
    };
    let pattern = if has_pattern {
        (
            encryption.pattern.encrypted_block_count,
            encryption.pattern.clear_block_count,
        )
    } else {
        (0, 0)
    };
    if encryption.key.is_none() {
        return Err(DecoderError::with_description(
            DecoderErrorCategory::Invalid,
            "An encrypted frame came without its key",
        ));
    }
    CryptoInfo::new(
        &encryption.key_id,
        &encryption.initialization_vector,
        mode,
        pattern,
        &clear_sizes,
        &encrypted_sizes,
    )
}
