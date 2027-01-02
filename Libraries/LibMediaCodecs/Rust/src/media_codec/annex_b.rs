/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The decoders of Android take the byte stream format of Annex B, in which a start code comes before each NAL unit in
//! place of its length.

use libmedia_rust::encryption::Subsample;

const START_CODE: [u8; 4] = [0, 0, 0, 1];

// Puts a start code in place of each length, which takes the given number of bytes. The parts of an encrypted frame are
// moved along, whose lengths are never encrypted. Returns nothing if the lengths make no sense.
pub fn from_length_prefixed(
    mut data: Vec<u8>,
    length_size: u8,
    mut subsamples: Vec<Subsample>,
) -> Option<(Vec<u8>, Vec<Subsample>)> {
    let length_size = usize::from(length_size);
    if !(1..=4).contains(&length_size) {
        return None;
    }

    // NB: A length of four bytes, which nearly all streams have, leaves everything where it is.
    if length_size == START_CODE.len() {
        let mut position = 0usize;
        while position < data.len() {
            let prefix = data.get_mut(position..)?.first_chunk_mut::<4>()?;
            let length = u32::from_be_bytes(*prefix) as usize;
            *prefix = START_CODE;
            position = position.checked_add(4)?.checked_add(length)?;
        }
        return (position == data.len()).then_some((data, subsamples));
    }

    let mut converted = Vec::with_capacity(data.len().checked_add(64)?);
    let growth = u32::try_from(START_CODE.len().checked_sub(length_size)?).ok()?;
    let mut position = 0usize;
    while position < data.len() {
        let prefix = data.get(position..position.checked_add(length_size)?)?;
        let length = prefix
            .iter()
            .fold(0usize, |length, byte| (length << 8) | usize::from(*byte));
        let start = position.checked_add(length_size)?;
        let end = start.checked_add(length)?;
        if !subsamples.is_empty() {
            grow_part_at(&mut subsamples, converted.len(), growth)?;
        }
        converted.extend_from_slice(&START_CODE);
        converted.extend_from_slice(data.get(start..end)?);
        position = end;
    }
    Some((converted, subsamples))
}

// Makes the part that holds the position in the clear larger.
fn grow_part_at(subsamples: &mut [Subsample], position: usize, growth: u32) -> Option<()> {
    let mut start = 0usize;
    for part in subsamples {
        let end_of_clear = start.checked_add(part.clear_size as usize)?;
        if position >= start && position < end_of_clear {
            part.clear_size = part.clear_size.checked_add(growth)?;
            return Some(());
        }
        start = end_of_clear.checked_add(part.encrypted_size as usize)?;
    }
    None
}

// The NAL units, each after a start code.
pub fn join(nal_units: &[&[u8]]) -> Vec<u8> {
    let mut joined = Vec::new();
    for nal_unit in nal_units {
        joined.extend_from_slice(&START_CODE);
        joined.extend_from_slice(nal_unit);
    }
    joined
}

#[cfg(test)]
mod tests {
    use super::*;

    fn part(clear_size: u32, encrypted_size: u32) -> Subsample {
        Subsample {
            clear_size,
            encrypted_size,
        }
    }

    #[test]
    fn lengths_of_four_bytes_become_start_codes_in_place() {
        let data = vec![0, 0, 0, 2, 9, 8, 0, 0, 0, 1, 7];
        let (converted, parts) = from_length_prefixed(data, 4, vec![part(5, 1), part(5, 0)]).unwrap();
        assert_eq!(converted, [0, 0, 0, 1, 9, 8, 0, 0, 0, 1, 7]);
        assert_eq!(parts, [part(5, 1), part(5, 0)]);
    }

    #[test]
    fn shorter_lengths_make_the_clear_parts_longer() {
        let data = vec![0, 2, 9, 8, 0, 1, 7];
        let (converted, parts) = from_length_prefixed(data, 2, vec![part(3, 1), part(3, 0)]).unwrap();
        assert_eq!(converted, [0, 0, 0, 1, 9, 8, 0, 0, 0, 1, 7]);
        assert_eq!(parts, [part(5, 1), part(5, 0)]);
    }

    #[test]
    fn lengths_past_the_end_are_refused() {
        assert!(from_length_prefixed(vec![0, 0, 0, 9, 1], 4, Vec::new()).is_none());
        assert!(from_length_prefixed(vec![9, 1], 1, Vec::new()).is_none());
        assert!(from_length_prefixed(vec![0, 0, 1], 4, Vec::new()).is_none());
    }

    #[test]
    fn a_length_within_encrypted_data_is_refused() {
        assert!(from_length_prefixed(vec![0, 1, 7, 0, 1, 7], 2, vec![part(3, 3)]).is_none());
    }

    #[test]
    fn parameter_sets_are_joined_by_start_codes() {
        assert_eq!(join(&[&[1, 2], &[3]]), [0, 0, 0, 1, 1, 2, 0, 0, 0, 1, 3]);
    }
}
