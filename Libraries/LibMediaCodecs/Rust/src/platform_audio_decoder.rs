/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The audio decoders of the platform, which are only needed for protected audio. FFmpeg decodes all other audio, where it
//! is played from.

use ak::time::Duration;
use libmedia_rust::codec_id::CodecID;
use libmedia_rust::decoder_error::DecoderErrorOr;
#[cfg(not(target_os = "android"))]
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory};
use libmedia_rust::encryption::FrameEncryption;
use std::sync::Arc;

#[derive(Clone, Debug, PartialEq)]
pub struct DecodedAudio {
    pub timestamp: Duration,
    pub sample_rate: u32,
    pub channel_count: u32,
    // Interleaved 32-bit floats, in the order of the bytes that messages have.
    pub samples: Vec<u8>,
}

pub trait PlatformAudioDecoder: Send {
    // What the decoder outputs by then is added to the output, which can be from earlier frames.
    fn decode(
        &mut self,
        data: &[u8],
        timestamp: Duration,
        new_configuration: Option<&[u8]>,
        encryption: Option<&Arc<FrameEncryption>>,
        output: &mut Vec<DecodedAudio>,
    ) -> DecoderErrorOr<()>;
    // Adds all that the decoder still has to the output. Frames may follow, as the start of another stream.
    fn drain(&mut self, output: &mut Vec<DecodedAudio>);
    fn flush(&mut self);
}

#[cfg(target_os = "android")]
pub fn create_platform_audio_decoder(
    codec_id: CodecID,
    sample_rate: u32,
    channel_count: u32,
    configuration: &[u8],
) -> DecoderErrorOr<Box<dyn PlatformAudioDecoder>> {
    use crate::media_codec::media_codec_audio_decoder::MediaCodecAudioDecoder;

    Ok(Box::new(MediaCodecAudioDecoder::try_create(
        codec_id,
        sample_rate,
        channel_count,
        configuration,
    )?))
}

#[cfg(not(target_os = "android"))]
pub fn create_platform_audio_decoder(
    codec_id: CodecID,
    _: u32,
    _: u32,
    _: &[u8],
) -> DecoderErrorOr<Box<dyn PlatformAudioDecoder>> {
    Err(DecoderError::format(
        DecoderErrorCategory::NotImplemented,
        format_args!("The platform is not asked to decode {codec_id}"),
    ))
}
