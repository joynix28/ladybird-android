/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use super::crypto::{crypto_info, open_crypto};
use super::ndk::{BUFFER_FLAG_END_OF_STREAM, BufferInfo, Codec, Format, Output};
use crate::platform_audio_decoder::{DecodedAudio, PlatformAudioDecoder};
use ak::time::Duration;
use libmedia_rust::codec_id::CodecID;
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr};
use libmedia_rust::encryption::{FrameEncryption, PlatformKey};
use std::collections::VecDeque;
use std::sync::Arc;
use std::time::Instant;

// The values of AudioFormat.ENCODING_*.
const PCM_16_BITS: i32 = 2;
const PCM_FLOAT: i32 = 4;

const TIME_UNTIL_CODEC_IS_STUCK: std::time::Duration = std::time::Duration::from_secs(2);
const TIME_BETWEEN_LOOKS: std::time::Duration = std::time::Duration::from_millis(5);

// Encoded audio is small, however many channels it has.
const MAXIMUM_INPUT_SIZE: i32 = 256 * 1024;

// How many frames a codec may have at a time. The times of older ones are forgotten.
const MAXIMUM_TIMESTAMP_COUNT: usize = 64;

fn mime_type_of_audio_codec(codec_id: CodecID) -> Option<&'static str> {
    match codec_id {
        CodecID::AAC => Some("audio/mp4a-latm"),
        CodecID::Opus => Some("audio/opus"),
        CodecID::FLAC => Some("audio/flac"),
        CodecID::MP3 => Some("audio/mpeg"),
        _ => None,
    }
}

// What a decoder wants to know before the first frame, in the buffers that it wants it in.
fn codec_specific_data(codec_id: CodecID, configuration: &[u8]) -> Vec<Vec<u8>> {
    if configuration.is_empty() {
        return Vec::new();
    }
    let mut data = vec![configuration.to_vec()];
    // RFC 7845, 5.1: How many samples come before the first that is played, at 48 kHz, follows the version and the count
    // of channels. Android wants it in nanoseconds, and after it how long a decoder takes until it sounds right.
    if codec_id == CodecID::Opus
        && let Some([low, high]) = configuration.get(10..12)
    {
        let sample_count = i64::from(u16::from_le_bytes([*low, *high]));
        let nanoseconds = sample_count.saturating_mul(1_000_000_000) / 48_000;
        data.push(nanoseconds.to_ne_bytes().to_vec());
        data.push(80_000_000i64.to_ne_bytes().to_vec());
    }
    data
}

struct StartedCodec {
    codec: Codec,
    key: Option<Arc<PlatformKey>>,
    has_output_anything: bool,
}

// Decodes protected audio, given the session of a key system that has its keys.
pub struct MediaCodecAudioDecoder {
    codec_id: CodecID,
    sample_rate: u32,
    channel_count: u32,
    configuration: Vec<u8>,
    codec: Option<StartedCodec>,
    // The times of the frames in the codec, which only keeps them in microseconds.
    timestamps: VecDeque<Duration>,
}

impl MediaCodecAudioDecoder {
    pub fn try_create(
        codec_id: CodecID,
        sample_rate: u32,
        channel_count: u32,
        configuration: &[u8],
    ) -> DecoderErrorOr<Self> {
        let Some(mime_type) = mime_type_of_audio_codec(codec_id) else {
            return Err(DecoderError::format(
                DecoderErrorCategory::NotImplemented,
                format_args!("No decoder of the system is used for {codec_id}"),
            ));
        };
        // There has to be a decoder, even if it is only started once the first frame tells what keys it needs.
        drop(Codec::for_mime_type(mime_type)?);
        Ok(Self {
            codec_id,
            sample_rate,
            channel_count,
            configuration: configuration.to_vec(),
            codec: None,
            timestamps: VecDeque::new(),
        })
    }

    fn start(&mut self, key: Option<Arc<PlatformKey>>) -> DecoderErrorOr<&mut StartedCodec> {
        let mime_type = mime_type_of_audio_codec(self.codec_id).unwrap_or_default();
        let mut codec = Codec::for_mime_type(mime_type)?;
        let mut format = Format::new()?;
        format.set_string(c"mime", &std::ffi::CString::new(mime_type).unwrap_or_default());
        format.set_integer(c"sample-rate", i32::try_from(self.sample_rate).unwrap_or(48_000));
        format.set_integer(c"channel-count", i32::try_from(self.channel_count).unwrap_or(2));
        format.set_integer(c"max-input-size", MAXIMUM_INPUT_SIZE);
        format.set_integer(c"pcm-encoding", PCM_FLOAT);
        for (name, data) in [c"csd-0", c"csd-1", c"csd-2"]
            .iter()
            .zip(codec_specific_data(self.codec_id, &self.configuration))
        {
            format.set_bytes(name, &data);
        }
        let crypto = key.as_deref().map(open_crypto).transpose()?;
        codec.start(&format, crypto, None)?;
        ak::dbgln!("MediaCodec: {} decodes protected audio", codec.name());
        self.timestamps.clear();
        Ok(self.codec.insert(StartedCodec {
            codec,
            key,
            has_output_anything: false,
        }))
    }

    // Takes what the codec has output by now. Returns whether the stream has ended.
    fn take_outputs(
        &mut self,
        timeout: std::time::Duration,
        output: &mut Vec<DecodedAudio>,
    ) -> DecoderErrorOr<(bool, bool)> {
        let Some(started) = &mut self.codec else {
            return Ok((false, true));
        };
        let mut has_taken_any = false;
        let mut timeout = timeout;
        loop {
            match started.codec.take_output(timeout)? {
                Output::NotYet => return Ok((has_taken_any, false)),
                Output::FormatChanged => {}
                Output::Buffer(index, info) => {
                    has_taken_any = true;
                    timeout = std::time::Duration::ZERO;
                    started.has_output_anything = true;
                    if info.size > 0 {
                        let timestamp = take_timestamp(&mut self.timestamps, info.presentation_time_us);
                        let (sample_rate, channel_count) = (self.sample_rate, self.channel_count);
                        let audio = started.codec.with_output_buffer(index, &info, |format, bytes| {
                            decoded_audio(format, bytes, &info, timestamp, sample_rate, channel_count)
                        })?;
                        output.extend(audio);
                    }
                    started.codec.release_output_buffer(index);
                    if info.flags & BUFFER_FLAG_END_OF_STREAM != 0 {
                        return Ok((has_taken_any, true));
                    }
                }
            }
        }
    }

    fn give_input(
        &mut self,
        data: &[u8],
        encryption: Option<&Arc<FrameEncryption>>,
        time: i64,
        flags: u32,
        output: &mut Vec<DecodedAudio>,
    ) -> DecoderErrorOr<()> {
        let info = match encryption {
            Some(encryption) => Some(crypto_info(encryption, &encryption.subsamples, data.len())?),
            None => None,
        };
        let start = Instant::now();
        loop {
            let Some(started) = &mut self.codec else {
                return Ok(());
            };
            if let Some(index) = started.codec.take_input_buffer(TIME_BETWEEN_LOOKS)? {
                started.codec.queue_input(index, data, info.as_ref(), time, flags)?;
                return Ok(());
            }
            // A codec takes no more input as long as its output is not taken.
            self.take_outputs(std::time::Duration::ZERO, output)?;
            if start.elapsed() > TIME_UNTIL_CODEC_IS_STUCK {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::Invalid,
                    "The decoder of the system takes no more audio",
                ));
            }
        }
    }
}

// The time that the codec was given for what it outputs. That is the closest one before it, as some codecs cut frames up.
fn take_timestamp(timestamps: &mut VecDeque<Duration>, microseconds: i64) -> Duration {
    let position = timestamps
        .iter()
        .position(|timestamp| timestamp.to_microseconds() == microseconds);
    match position {
        Some(position) => {
            let timestamp = timestamps[position];
            timestamps.drain(..=position);
            timestamp
        }
        None => Duration::from_microseconds(microseconds),
    }
}

fn decoded_audio(
    format: &Format,
    bytes: &[u8],
    info: &BufferInfo,
    timestamp: Duration,
    sample_rate: u32,
    channel_count: u32,
) -> DecoderErrorOr<DecodedAudio> {
    let bytes = usize::try_from(info.size)
        .ok()
        .and_then(|size| bytes.get(..size))
        .unwrap_or_default();
    let samples = match format.integer(c"pcm-encoding").unwrap_or(PCM_16_BITS) {
        PCM_FLOAT => bytes.to_vec(),
        PCM_16_BITS => floats_of_integers(bytes),
        encoding => {
            return Err(DecoderError::format(
                DecoderErrorCategory::Invalid,
                format_args!("The decoder of the system outputs audio of encoding {encoding}, which is not known"),
            ));
        }
    };
    let number = |name, otherwise| {
        format
            .integer(name)
            .and_then(|value| u32::try_from(value).ok())
            .filter(|value| *value > 0)
            .unwrap_or(otherwise)
    };
    Ok(DecodedAudio {
        timestamp,
        sample_rate: number(c"sample-rate", sample_rate),
        channel_count: number(c"channel-count", channel_count),
        samples,
    })
}

fn floats_of_integers(bytes: &[u8]) -> Vec<u8> {
    bytes
        .as_chunks::<2>()
        .0
        .iter()
        .flat_map(|sample| (f32::from(i16::from_ne_bytes(*sample)) / 32768.0).to_le_bytes())
        .collect()
}

impl PlatformAudioDecoder for MediaCodecAudioDecoder {
    fn decode(
        &mut self,
        data: &[u8],
        timestamp: Duration,
        new_configuration: Option<&[u8]>,
        encryption: Option<&Arc<FrameEncryption>>,
        output: &mut Vec<DecodedAudio>,
    ) -> DecoderErrorOr<()> {
        if let Some(configuration) = new_configuration
            && configuration != self.configuration
        {
            self.drain(output);
            self.configuration = configuration.to_vec();
        }
        let key = encryption.and_then(|encryption| encryption.key.clone());
        if encryption.is_some() && self.codec.as_ref().is_some_and(|started| started.key != key) {
            self.drain(output);
        }
        if self.codec.is_none() {
            self.start(key)?;
        }
        self.give_input(data, encryption, timestamp.to_microseconds(), 0, output)?;
        self.timestamps.push_back(timestamp);
        while self.timestamps.len() > MAXIMUM_TIMESTAMP_COUNT {
            self.timestamps.pop_front();
        }
        self.take_outputs(TIME_BETWEEN_LOOKS, output).map(|_| ())
    }

    fn drain(&mut self, output: &mut Vec<DecodedAudio>) {
        if self.codec.is_some() && self.give_input(&[], None, 0, BUFFER_FLAG_END_OF_STREAM, output).is_ok() {
            while let Ok((true, false)) = self.take_outputs(TIME_UNTIL_CODEC_IS_STUCK, output) {}
        }
        // It would have to be flushed before it takes anything else, which takes as long as to start another.
        self.codec = None;
    }

    fn flush(&mut self) {
        self.timestamps.clear();
        // NB: A codec forgets what it was started with if it is flushed before its first output.
        if let Some(started) = &mut self.codec
            && (!started.has_output_anything || started.codec.flush().is_err())
        {
            self.codec = None;
        }
    }
}
