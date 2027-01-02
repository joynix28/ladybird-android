/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! Where the samples of a picture are in an output buffer, which depends on the chip, and their way into a video frame,
//! which has each plane by itself.

use libmedia_rust::gfx::IntSize;

// The colour formats of MediaCodecInfo.CodecCapabilities that are still seen where a buffer does not describe its planes.
pub const COLOR_FORMAT_YUV420_PLANAR: i32 = 19;
pub const COLOR_FORMAT_YUV420_SEMI_PLANAR: i32 = 21;
pub const COLOR_FORMAT_YUV_P010: i32 = 54;
pub const COLOR_FORMAT_YUV420_FLEXIBLE: i32 = 0x7f42_0888;

// How a buffer describes its planes, under "image-data" in its format: six numbers, then five for each of up to four
// planes. All take 32 bits.
const IMAGE_DATA_SIZE: usize = 104;
const IMAGE_TYPE_YUV: u32 = 1;

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Plane {
    pub offset: usize,
    // How far apart the samples of a row are, and the rows.
    pub column_stride: usize,
    pub row_stride: usize,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct OutputPicture {
    pub size: IntSize,
    pub bit_depth: u8,
    bytes_per_sample: usize,
    // Samples of more than 8 bits are at the top of their two bytes.
    unused_low_bits: u32,
    // The chroma planes have half the rows and half the columns.
    planes: [Plane; 3],
}

// The edges of what is shown, of which the right and bottom ones are within.
pub type Crop = [i32; 4];

struct Numbers<'a>(&'a [[u8; 4]]);

impl Numbers<'_> {
    fn at(&self, index: usize) -> Option<u32> {
        self.0.get(index).map(|bytes| u32::from_ne_bytes(*bytes))
    }

    fn size_at(&self, index: usize) -> Option<usize> {
        usize::try_from(self.at(index)?).ok()
    }
}

impl OutputPicture {
    pub fn from_image_data(image_data: &[u8], crop: Option<Crop>) -> Option<Self> {
        if image_data.len() < IMAGE_DATA_SIZE {
            return None;
        }
        let numbers = Numbers(image_data.as_chunks::<4>().0);
        if numbers.at(0)? != IMAGE_TYPE_YUV || numbers.at(1)? != 3 {
            return None;
        }
        let width = i32::try_from(numbers.at(2)?).ok()?;
        let height = i32::try_from(numbers.at(3)?).ok()?;
        let bit_depth = numbers.at(4)?;
        let allocated_bits = numbers.at(5)?;
        if !matches!((bit_depth, allocated_bits), (8, 8) | (10, 16)) {
            return None;
        }

        let mut planes = [Plane::default(); 3];
        for (index, plane) in planes.iter_mut().enumerate() {
            let first = index.checked_mul(5)?.checked_add(6)?;
            *plane = Plane {
                offset: numbers.size_at(first)?,
                column_stride: numbers.size_at(first.checked_add(1)?)?,
                row_stride: numbers.size_at(first.checked_add(2)?)?,
            };
            let subsampling = if index == 0 { 1 } else { 2 };
            if numbers.at(first.checked_add(3)?)? != subsampling || numbers.at(first.checked_add(4)?)? != subsampling {
                return None;
            }
        }
        Self {
            size: IntSize::new(width, height),
            bit_depth: u8::try_from(bit_depth).ok()?,
            bytes_per_sample: usize::try_from(allocated_bits / 8).ok()?,
            unused_low_bits: allocated_bits.checked_sub(bit_depth)?,
            planes,
        }
        .cropped(crop)
    }

    // For a buffer that only names its colour format.
    pub fn from_color_format(
        color_format: i32,
        size: IntSize,
        stride: Option<i32>,
        slice_height: Option<i32>,
        crop: Option<Crop>,
    ) -> Option<Self> {
        let bytes_per_sample = if color_format == COLOR_FORMAT_YUV_P010 { 2 } else { 1 };
        let width = usize::try_from(size.width()).ok()?;
        let positive = |value: Option<i32>| {
            value
                .and_then(|value| usize::try_from(value).ok())
                .filter(|value| *value > 0)
        };
        let row_stride = positive(stride).unwrap_or(width.checked_mul(bytes_per_sample)?);
        let row_count = positive(slice_height).unwrap_or(usize::try_from(size.height()).ok()?);
        let luma_size = row_stride.checked_mul(row_count)?;
        let luma = Plane {
            offset: 0,
            column_stride: bytes_per_sample,
            row_stride,
        };
        let (first_chroma, second_chroma) = match color_format {
            COLOR_FORMAT_YUV420_PLANAR => {
                let chroma_row_stride = row_stride.div_ceil(2);
                let chroma_size = chroma_row_stride.checked_mul(row_count.div_ceil(2))?;
                let plane = |offset| Plane {
                    offset,
                    column_stride: bytes_per_sample,
                    row_stride: chroma_row_stride,
                };
                (plane(luma_size), plane(luma_size.checked_add(chroma_size)?))
            }
            COLOR_FORMAT_YUV420_SEMI_PLANAR | COLOR_FORMAT_YUV420_FLEXIBLE | COLOR_FORMAT_YUV_P010 => {
                let plane = |offset| Plane {
                    offset,
                    column_stride: if bytes_per_sample == 2 { 4 } else { 2 },
                    row_stride,
                };
                (plane(luma_size), plane(luma_size.checked_add(bytes_per_sample)?))
            }
            _ => return None,
        };
        let is_wide = bytes_per_sample == 2;
        Self {
            size,
            bit_depth: if is_wide { 10 } else { 8 },
            bytes_per_sample,
            unused_low_bits: if is_wide { 6 } else { 0 },
            planes: [luma, first_chroma, second_chroma],
        }
        .cropped(crop)
    }

    // NB: The planes of some chips are already those of what is shown, whose edges then lie outside.
    fn cropped(mut self, crop: Option<Crop>) -> Option<Self> {
        if let Some([left, top, right, bottom]) = crop
            && left >= 0
            && top >= 0
            && right >= left
            && bottom >= top
        {
            let size = IntSize::new(
                right.checked_sub(left)?.checked_add(1)?,
                bottom.checked_sub(top)?.checked_add(1)?,
            );
            if right < self.size.width() && bottom < self.size.height() {
                for (index, plane) in self.planes.iter_mut().enumerate() {
                    let (column, row) = if index == 0 { (left, top) } else { (left / 2, top / 2) };
                    let column = usize::try_from(column).ok()?;
                    let row = usize::try_from(row).ok()?;
                    plane.offset = plane
                        .offset
                        .checked_add(column.checked_mul(plane.column_stride)?)?
                        .checked_add(row.checked_mul(plane.row_stride)?)?;
                }
                self.size = size;
            } else {
                self.size = IntSize::new(
                    size.width().min(self.size.width()),
                    size.height().min(self.size.height()),
                );
            }
        }
        (self.size.width() > 0 && self.size.height() > 0).then_some(self)
    }

    // Hands each row of each plane to the writer, without what lies between its samples, for it to write at the offset in
    // the frame. The offsets are those of the planes in the frame. Returns nothing if the picture is not within the
    // buffer.
    pub fn copy(&self, buffer: &[u8], plane_offsets: [usize; 3], mut write: impl FnMut(usize, &[u8])) -> Option<()> {
        let width = usize::try_from(self.size.width()).ok()?;
        let height = usize::try_from(self.size.height()).ok()?;
        let mut row_of_samples = vec![0u8; width.checked_mul(self.bytes_per_sample)?];
        for (index, (plane, plane_offset)) in self.planes.iter().zip(plane_offsets).enumerate() {
            let (width, height) = if index == 0 {
                (width, height)
            } else {
                (width.div_ceil(2), height.div_ceil(2))
            };
            let size_of_samples = width.checked_mul(self.bytes_per_sample)?;
            let samples = row_of_samples.get_mut(..size_of_samples)?;
            let size_of_row = width
                .checked_sub(1)?
                .checked_mul(plane.column_stride)?
                .checked_add(self.bytes_per_sample)?;
            let are_samples_in_place = plane.column_stride == self.bytes_per_sample && self.unused_low_bits == 0;
            for row in 0..height {
                let start = row.checked_mul(plane.row_stride)?.checked_add(plane.offset)?;
                let source = buffer.get(start..start.checked_add(size_of_row)?)?;
                let destination = row.checked_mul(size_of_samples)?.checked_add(plane_offset)?;
                if are_samples_in_place {
                    write(destination, source);
                    continue;
                }
                match (self.bytes_per_sample, plane.column_stride) {
                    (1, 2) => take_samples::<2>(source, samples),
                    (2, 2) => take_wide_samples::<2>(source, samples, self.unused_low_bits),
                    (2, 4) => take_wide_samples::<4>(source, samples, self.unused_low_bits),
                    _ => return None,
                }
                write(destination, samples);
            }
        }
        Some(())
    }
}

fn take_samples<const STRIDE: usize>(source: &[u8], samples: &mut [u8]) {
    let (steps, last_sample) = source.as_chunks::<STRIDE>();
    for (sample, step) in samples.iter_mut().zip(steps) {
        *sample = step[0];
    }
    if let Some(byte) = last_sample.first()
        && let Some(sample) = samples.get_mut(steps.len())
    {
        *sample = *byte;
    }
}

fn take_wide_samples<const STRIDE: usize>(source: &[u8], samples: &mut [u8], unused_low_bits: u32) {
    let value = |low: u8, high: u8| (u16::from_le_bytes([low, high]).wrapping_shr(unused_low_bits)).to_le_bytes();
    let (steps, last_sample) = source.as_chunks::<STRIDE>();
    let samples = samples.as_chunks_mut::<2>().0;
    for (sample, step) in samples.iter_mut().zip(steps) {
        *sample = value(step[0], step[1]);
    }
    if let [low, high, ..] = last_sample
        && let Some(sample) = samples.get_mut(steps.len())
    {
        *sample = value(*low, *high);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn image_data(size: [u32; 2], bits: [u32; 2], planes: [[u32; 3]; 3]) -> Vec<u8> {
        let mut numbers = vec![1, 3, size[0], size[1], bits[0], bits[1]];
        for (index, plane) in planes.iter().enumerate() {
            let subsampling = if index == 0 { 1 } else { 2 };
            numbers.extend_from_slice(plane);
            numbers.extend_from_slice(&[subsampling, subsampling]);
        }
        numbers.extend_from_slice(&[0; 5]);
        numbers.iter().flat_map(|number| number.to_ne_bytes()).collect()
    }

    fn copied(picture: &OutputPicture, buffer: &[u8], plane_offsets: [usize; 3], size: usize) -> Option<Vec<u8>> {
        let mut frame = vec![0xee; size];
        picture.copy(buffer, plane_offsets, |offset, bytes| {
            frame[offset..offset + bytes.len()].copy_from_slice(bytes);
        })?;
        Some(frame)
    }

    #[test]
    fn interleaved_chroma_is_taken_apart() {
        // 4x2 samples in rows of 6 bytes, with the chroma after them.
        let description = image_data([4, 2], [8, 8], [[0, 1, 6], [12, 2, 6], [13, 2, 6]]);
        let picture = OutputPicture::from_image_data(&description, None).unwrap();
        let buffer = [1, 2, 3, 4, 0, 0, 5, 6, 7, 8, 0, 0, 20, 30, 21, 31];
        assert_eq!(
            copied(&picture, &buffer, [0, 8, 10], 12).unwrap(),
            [1, 2, 3, 4, 5, 6, 7, 8, 20, 21, 30, 31]
        );
    }

    #[test]
    fn samples_of_ten_bits_are_moved_down() {
        let description = image_data([2, 2], [10, 16], [[0, 2, 4], [8, 4, 4], [10, 4, 4]]);
        let picture = OutputPicture::from_image_data(&description, None).unwrap();
        assert_eq!(picture.bit_depth, 10);
        let wide: Vec<u8> = [1023u16, 1, 2, 3, 512, 513]
            .iter()
            .flat_map(|sample| (sample << 6).to_le_bytes())
            .collect();
        let expected: Vec<u8> = [1023u16, 1, 2, 3, 512, 513]
            .iter()
            .flat_map(|sample| sample.to_le_bytes())
            .collect();
        assert_eq!(copied(&picture, &wide, [0, 8, 10], 12).unwrap(), expected);
    }

    #[test]
    fn only_what_is_shown_is_taken() {
        let description = image_data([4, 4], [8, 8], [[0, 1, 4], [16, 2, 4], [17, 2, 4]]);
        let picture = OutputPicture::from_image_data(&description, Some([2, 2, 3, 3])).unwrap();
        assert_eq!(picture.size, IntSize::new(2, 2));
        let buffer: Vec<u8> = (0..24).collect();
        assert_eq!(
            copied(&picture, &buffer, [0, 4, 5], 6).unwrap(),
            [10, 11, 14, 15, 22, 23]
        );
    }

    #[test]
    fn edges_outside_of_the_planes_only_give_the_size() {
        let description = image_data([4, 2], [8, 8], [[0, 1, 4], [8, 2, 4], [9, 2, 4]]);
        let picture = OutputPicture::from_image_data(&description, Some([8, 8, 11, 9])).unwrap();
        assert_eq!(picture.size, IntSize::new(4, 2));
        assert_eq!(picture.planes[0].offset, 0);
    }

    #[test]
    fn a_picture_past_the_end_of_its_buffer_is_refused() {
        let description = image_data([4, 2], [8, 8], [[0, 1, 6], [12, 2, 6], [13, 2, 6]]);
        let picture = OutputPicture::from_image_data(&description, None).unwrap();
        assert!(copied(&picture, &[0; 15], [0, 8, 10], 12).is_none());
        assert!(copied(&picture, &[0; 16], [0, 8, 10], 12).is_some());
    }

    #[test]
    fn descriptions_that_make_no_sense_are_refused() {
        assert!(OutputPicture::from_image_data(&[0; 50], None).is_none());
        assert!(OutputPicture::from_image_data(&[0; 104], None).is_none());
        let of_twelve_bits = image_data([4, 2], [12, 16], [[0, 2, 8], [16, 4, 8], [18, 4, 8]]);
        assert!(OutputPicture::from_image_data(&of_twelve_bits, None).is_none());
        let empty = image_data([0, 2], [8, 8], [[0, 1, 6], [12, 2, 6], [13, 2, 6]]);
        assert!(OutputPicture::from_image_data(&empty, None).is_none());
    }

    #[test]
    fn color_formats_have_known_planes() {
        let size = IntSize::new(4, 2);
        let planar =
            OutputPicture::from_color_format(COLOR_FORMAT_YUV420_PLANAR, size, Some(8), Some(4), None).unwrap();
        assert_eq!(planar.planes[1].offset, 32);
        assert_eq!(planar.planes[1].row_stride, 4);
        assert_eq!(planar.planes[2].offset, 40);
        let semi_planar =
            OutputPicture::from_color_format(COLOR_FORMAT_YUV420_SEMI_PLANAR, size, None, None, None).unwrap();
        assert_eq!(semi_planar.planes[1].offset, 8);
        assert_eq!(semi_planar.planes[2].offset, 9);
        let wide = OutputPicture::from_color_format(COLOR_FORMAT_YUV_P010, size, None, None, None).unwrap();
        assert_eq!(wide.bit_depth, 10);
        assert_eq!(wide.planes[1].offset, 16);
        assert_eq!(wide.planes[2].offset, 18);
        assert!(OutputPicture::from_color_format(16, size, None, None, None).is_none());
    }

    #[test]
    fn odd_sizes_keep_their_last_chroma_samples() {
        let description = image_data([3, 3], [8, 8], [[0, 1, 4], [12, 2, 4], [13, 2, 4]]);
        let picture = OutputPicture::from_image_data(&description, None).unwrap();
        let buffer: Vec<u8> = (0..20).collect();
        assert_eq!(
            copied(&picture, &buffer, [0, 9, 13], 17).unwrap(),
            [0, 1, 2, 4, 5, 6, 8, 9, 10, 12, 14, 16, 18, 13, 15, 17, 19]
        );
    }
}
