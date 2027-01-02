/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What a decoder of Android has to know of a stream before it is started.

use super::annex_b;
use libmedia_rust::codec_id::CodecID;
use libmedia_rust::codecs::av1;
use libmedia_rust::codecs::nal_unit::NALUnitFraming;
use libmedia_rust::codecs::stream_format_tracker::{StreamFormatTracker, StreamFormatTrackerImplementation};
use libmedia_rust::color::coding_independent_code_points::CodingIndependentCodePoints;
use libmedia_rust::gfx::IntSize;

// What a stream is taken to be as long as it does not say, which is when all of it is encrypted.
const USUAL_SIZE: IntSize = IntSize::new(1920, 1080);

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct StreamFormat {
    pub mime_type: &'static str,
    pub size: IntSize,
    pub bit_depth: u8,
    pub cicp: CodingIndependentCodePoints,
    pub codec_specific_data: Vec<Vec<u8>>,
}

pub fn mime_type_of_video_codec(codec_id: CodecID) -> Option<&'static str> {
    match codec_id {
        CodecID::H264 => Some("video/avc"),
        CodecID::H265 => Some("video/hevc"),
        CodecID::VP9 => Some("video/x-vnd.on2.vp9"),
        CodecID::AV1 => Some("video/av01"),
        _ => None,
    }
}

impl StreamFormat {
    // Returns nothing as long as the stream lacks something that a decoder cannot do without.
    pub fn of_stream(tracker: &StreamFormatTracker, configuration: &[u8]) -> Option<Self> {
        let mut format = Self {
            mime_type: mime_type_of_video_codec(tracker.codec_id())?,
            size: USUAL_SIZE,
            bit_depth: 8,
            cicp: CodingIndependentCodePoints::default(),
            codec_specific_data: Vec::new(),
        };
        match tracker.implementation() {
            StreamFormatTrackerImplementation::H264(tracker) => {
                let parameter_sets = tracker.parameter_sets();
                let sequence = parameter_sets.sequence_parameter_sets();
                let first = &sequence.first()?.parameters;
                format.size = tracker
                    .picture_size()
                    .or(size_from(first.width, first.height))
                    .unwrap_or(USUAL_SIZE);
                format.bit_depth = first.bit_depth_luma;
                format.cicp = first.cicp;
                let sequence: Vec<&[u8]> = sequence.iter().map(|set| set.nal_unit.as_ref()).collect();
                let picture = parameter_sets.picture_parameter_sets();
                let picture: Vec<&[u8]> = picture.iter().map(|set| set.nal_unit.as_ref()).collect();
                if picture.is_empty() {
                    return None;
                }
                format.codec_specific_data = vec![annex_b::join(&sequence), annex_b::join(&picture)];
            }
            StreamFormatTrackerImplementation::H265(tracker) => {
                let parameter_sets = tracker.parameter_sets();
                let first = &parameter_sets.sequence_parameter_sets().first()?.parameters;
                format.size = tracker
                    .picture_size()
                    .or(size_from(first.width, first.height))
                    .unwrap_or(USUAL_SIZE);
                format.bit_depth = first.bit_depth_luma;
                format.cicp = first.cicp;
                if parameter_sets.picture_parameter_sets().is_empty() {
                    return None;
                }
                let mut sets: Vec<&[u8]> = Vec::new();
                let video = parameter_sets.video_parameter_sets();
                sets.extend(video.iter().map(|set| &*set.nal_unit));
                let sequence = parameter_sets.sequence_parameter_sets();
                sets.extend(sequence.iter().map(|set| &*set.nal_unit));
                let picture = parameter_sets.picture_parameter_sets();
                sets.extend(picture.iter().map(|set| &*set.nal_unit));
                format.codec_specific_data = vec![annex_b::join(&sets)];
            }
            StreamFormatTrackerImplementation::VP9(tracker) => {
                if let Some(header) = tracker.frame_header() {
                    format.size = tracker.picture_size().unwrap_or(USUAL_SIZE);
                    format.bit_depth = header.bit_depth;
                    format.cicp = header.color_parameters.cicp;
                }
            }
            StreamFormatTrackerImplementation::AV1(tracker) => {
                if let Some(header) = tracker.sequence_header() {
                    format.size = header.max_frame_size;
                    format.bit_depth = header.parameters.bit_depth;
                    format.cicp = header.parameters.optional_fields.cicp;
                    format.codec_specific_data = vec![if configuration.is_empty() {
                        av1::configuration_record(&header.parameters).to_vec()
                    } else {
                        configuration.to_vec()
                    }];
                }
            }
            _ => return None,
        }
        Some(format)
    }

    // How large the buffers for the frames have to be. Even the frames that compress the worst stay below half of the size
    // of their picture.
    pub fn maximum_input_size(&self) -> i32 {
        let pixel_count = self.size.width().saturating_mul(self.size.height());
        (pixel_count / 4)
            .saturating_mul(if self.bit_depth > 8 { 4 } else { 3 })
            .clamp(512 * 1024, 16 * 1024 * 1024)
    }
}

fn size_from(width: u32, height: u32) -> Option<IntSize> {
    let size = IntSize::new(i32::try_from(width).ok()?, i32::try_from(height).ok()?);
    (size.width() > 0 && size.height() > 0).then_some(size)
}

// How many bytes the length before each NAL unit of a frame takes, if there are lengths.
pub fn length_size_of_nal_units(tracker: &StreamFormatTracker) -> Option<u8> {
    let framing = match tracker.implementation() {
        StreamFormatTrackerImplementation::H264(tracker) => tracker.nal_unit_framing(),
        StreamFormatTrackerImplementation::H265(tracker) => tracker.nal_unit_framing(),
        _ => return None,
    };
    match framing {
        NALUnitFraming::LengthPrefixed(length_size) => Some(length_size),
        NALUnitFraming::AnnexB => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use libmedia_rust::codec_parameters::ParsedCodec;
    use libmedia_rust::codecs::{h264, h265};

    fn format_of(codec_id: CodecID, configuration: &[u8]) -> Option<StreamFormat> {
        let tracker = StreamFormatTracker::create(&ParsedCodec::new(codec_id), configuration).unwrap();
        StreamFormat::of_stream(&tracker, configuration)
    }

    #[test]
    fn parameter_sets_come_from_the_configuration() {
        let record = h264::representative_configuration_record_for_profile(h264::Profile::High);
        let format = format_of(CodecID::H264, record).unwrap();
        assert_eq!(format.mime_type, "video/avc");
        assert_eq!(format.codec_specific_data.len(), 2);
        assert!(format.codec_specific_data[0].starts_with(&[0, 0, 0, 1, 0x67]));
        assert!(format.codec_specific_data[1].starts_with(&[0, 0, 0, 1, 0x68]));
        assert!(format.size.width() > 0);

        let record = h265::representative_configuration_record_for_profile(h265::Profile::Main);
        let format = format_of(CodecID::H265, record).unwrap();
        assert_eq!(format.mime_type, "video/hevc");
        assert_eq!(format.codec_specific_data.len(), 1);
        assert!(format.codec_specific_data[0].starts_with(&[0, 0, 0, 1, 0x40]));
    }

    #[test]
    fn a_stream_without_parameter_sets_has_no_format() {
        assert_eq!(format_of(CodecID::H264, &[]), None);
        assert_eq!(format_of(CodecID::H265, &[]), None);
        assert_eq!(format_of(CodecID::VP8, &[]), None);
    }

    #[test]
    fn a_stream_that_says_nothing_has_the_usual_size() {
        assert_eq!(format_of(CodecID::VP9, &[]).unwrap().size, USUAL_SIZE);
        assert_eq!(format_of(CodecID::AV1, &[]).unwrap().size, USUAL_SIZE);
    }

    #[test]
    fn input_buffers_hold_the_largest_frames() {
        let mut format = format_of(CodecID::VP9, &[]).unwrap();
        assert_eq!(format.maximum_input_size(), 1_555_200);
        format.size = IntSize::new(64, 64);
        assert_eq!(format.maximum_input_size(), 512 * 1024);
        format.size = IntSize::new(16384, 16384);
        assert_eq!(format.maximum_input_size(), 16 * 1024 * 1024);
    }
}
