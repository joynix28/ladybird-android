/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use crate::ipc_types::{Media_DecodedAudio, video_decoder_server};
use crate::media_keys::encryption_to_send;
use crate::remote_video_decoder::VideoDecoderClientConnection;
use ak::time::Duration;
use libaudio_rust::channel_map::ChannelMap;
use libaudio_rust::sample_specification::SampleSpecification;
use libmedia_rust::audio_block::AudioBlock;
use libmedia_rust::audio_decoder::AudioDecoder;
use libmedia_rust::codec_id::CodecID;
use libmedia_rust::coded_frame::CodedFrame;
use libmedia_rust::decoder_error::{
    DecoderError, DecoderErrorCategory, DecoderErrorOr, is_stream_control_flow, try_copy_bytes,
};
use libmedia_rust::thread_safe_weakable::ThreadSafeWeakRef;
use std::collections::VecDeque;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::mpsc::{Receiver, RecvTimeoutError, SyncSender, sync_channel};

static NEXT_DECODER_ID: AtomicU64 = AtomicU64::new(1);

const TIME_UNTIL_SERVER_IS_STUCK: std::time::Duration = std::time::Duration::from_secs(10);

const MAXIMUM_SAMPLE_RATE: u32 = 384_000;

// Samples that the server decoded, which are handed out in blocks.
struct DecodedSamples {
    sample_specification: SampleSpecification,
    timestamp: Duration,
    interleaved: Vec<f32>,
    next_frame: usize,
}

impl DecodedSamples {
    fn from_message(audio: &Media_DecodedAudio) -> Option<Self> {
        let channel_count = usize::try_from(audio.channel_count).ok()?;
        if audio.sample_rate == 0 || audio.sample_rate > MAXIMUM_SAMPLE_RATE {
            return None;
        }
        let channel_map = ChannelMap::default_for_channel_count(channel_count)?;
        if !channel_map.is_valid() || channel_count == 0 {
            return None;
        }
        let (samples, rest) = audio.samples.as_chunks::<4>();
        if !rest.is_empty() || !samples.len().is_multiple_of(channel_count) {
            return None;
        }
        Some(Self {
            sample_specification: SampleSpecification::new(audio.sample_rate, channel_map),
            timestamp: audio.timestamp,
            interleaved: samples.iter().map(|bytes| f32::from_le_bytes(*bytes)).collect(),
            next_frame: 0,
        })
    }

    fn channel_count(&self) -> usize {
        usize::from(self.sample_specification.channel_count()).max(1)
    }

    fn frames_left(&self) -> usize {
        self.interleaved
            .len()
            .checked_div(self.channel_count())
            .unwrap_or(0)
            .saturating_sub(self.next_frame)
    }

    fn write_next_block(&mut self, block: &mut AudioBlock) {
        let channel_count = self.channel_count();
        let frame_count = self.frames_left().min(AudioBlock::max_frame_count(channel_count));
        let sample_rate = i64::from(self.sample_specification.sample_rate()).max(1);
        let frames_before = i64::try_from(self.next_frame).unwrap_or(i64::MAX);
        let nanoseconds_before = frames_before
            .saturating_mul(1_000_000_000)
            .checked_div(sample_rate)
            .unwrap_or(0);
        block.initialize_at_media_time(
            self.sample_specification,
            self.timestamp + Duration::from_nanoseconds(nanoseconds_before),
            frame_count,
        );
        let first_sample = self.next_frame.saturating_mul(channel_count);
        for (channel, samples) in block.all_channel_data_mut().enumerate() {
            let source = self.interleaved[first_sample..]
                .iter()
                .skip(channel)
                .step_by(channel_count);
            for (sample, source) in samples.iter_mut().zip(source) {
                *sample = if source.is_finite() { *source } else { 0.0 };
            }
        }
        self.next_frame = self.next_frame.saturating_add(frame_count);
    }
}

// Decodes encrypted audio in the VideoDecoderServer, which reaches the decoders of the platform that have the keys. Each
// frame waits for the server to have taken it, which also brings what it decoded by then.
pub struct RemoteAudioDecoder {
    decoder_id: u64,
    connection: ThreadSafeWeakRef<VideoDecoderClientConnection>,
    decoded: VecDeque<DecodedSamples>,
    reached_end_of_stream: bool,
}

fn server_was_lost() -> DecoderError {
    DecoderError::with_description(
        DecoderErrorCategory::NeedsResubmission,
        "The server that decodes encrypted audio was lost",
    )
}

impl RemoteAudioDecoder {
    pub fn try_create(
        codec_id: CodecID,
        sample_specification: &SampleSpecification,
        codec_initialization_data: &[u8],
    ) -> DecoderErrorOr<Box<dyn AudioDecoder>> {
        let connection = VideoDecoderClientConnection::acquire().map_err(|error| {
            DecoderError::format(
                DecoderErrorCategory::NotImplemented,
                format_args!("Could not reach the server that decodes encrypted audio: {error}"),
            )
        })?;
        let decoder = Self {
            decoder_id: NEXT_DECODER_ID.fetch_add(1, Ordering::Relaxed),
            connection,
            decoded: VecDeque::new(),
            reached_end_of_stream: false,
        };
        let message = video_decoder_server::messages::CreateAudioDecoder {
            decoder_id: decoder.decoder_id,
            codec_id,
            sample_rate: sample_specification.sample_rate(),
            channel_count: u32::from(sample_specification.channel_count()),
            codec_initialization_data: try_copy_bytes(codec_initialization_data)?.into_vec(),
        };
        let response = decoder.call(|connection, sender| {
            connection
                .call(message, move |response| {
                    let _ = sender.send(response.ok().map(|response| response.error));
                })
                .is_ok()
        })?;
        match response {
            Some(error) => Err(Self::checked_error(error)),
            None => Ok(Box::new(decoder)),
        }
    }

    // What a media stream reports is not for a decoder to say.
    fn checked_error(error: DecoderError) -> DecoderError {
        if is_stream_control_flow(error.category())
            || matches!(
                error.category(),
                DecoderErrorCategory::NeedsMoreInput
                    | DecoderErrorCategory::TryAgain
                    | DecoderErrorCategory::EndOfStream
            )
        {
            return DecoderError::with_description(
                DecoderErrorCategory::Invalid,
                "The server that decodes encrypted audio misbehaved",
            );
        }
        error
    }

    // Waits for the answer to a request, which the callback makes and has sent to the channel.
    fn call<T: Send + 'static>(
        &self,
        request: impl FnOnce(&crate::remote_video_decoder::ServerConnection, SyncSender<Option<T>>) -> bool,
    ) -> DecoderErrorOr<T> {
        let (sender, answer): (SyncSender<Option<T>>, Receiver<Option<T>>) = sync_channel(1);
        let was_sent = self
            .connection
            .with_target(|connection| request(connection.server(), sender));
        if was_sent != Some(true) {
            return Err(server_was_lost());
        }
        match answer.recv_timeout(TIME_UNTIL_SERVER_IS_STUCK) {
            Ok(Some(response)) => Ok(response),
            Ok(None) | Err(RecvTimeoutError::Disconnected) => Err(server_was_lost()),
            Err(RecvTimeoutError::Timeout) => {
                VideoDecoderClientConnection::disconnect_from_unresponsive_server(self.connection.clone());
                Err(server_was_lost())
            }
        }
    }

    fn take_output(&mut self, output: &[Media_DecodedAudio]) -> DecoderErrorOr<()> {
        for audio in output {
            let Some(samples) = DecodedSamples::from_message(audio) else {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::Invalid,
                    "The server decoded audio into something that cannot be played",
                ));
            };
            if samples.frames_left() > 0 {
                self.decoded.push_back(samples);
            }
        }
        Ok(())
    }
}

impl Drop for RemoteAudioDecoder {
    fn drop(&mut self) {
        let decoder_id = self.decoder_id;
        self.connection.with_target(|connection| {
            let _ = connection
                .server()
                .post(video_decoder_server::messages::DestroyAudioDecoder { decoder_id });
        });
    }
}

impl AudioDecoder for RemoteAudioDecoder {
    fn receive_coded_data(&mut self, coded_frame: &CodedFrame) -> DecoderErrorOr<()> {
        if self.reached_end_of_stream {
            return Err(DecoderError::with_description(
                DecoderErrorCategory::EndOfStream,
                "The decoder has been drained",
            ));
        }
        let message = video_decoder_server::messages::DecodeAudioFrame {
            decoder_id: self.decoder_id,
            data: try_copy_bytes(coded_frame.data())?.into_vec(),
            presentation_timestamp: coded_frame.presentation_timestamp(),
            new_codec_configuration: coded_frame
                .new_codec_configuration()
                .map(|configuration| try_copy_bytes(configuration).map(<[u8]>::into_vec))
                .transpose()?,
            encryption: coded_frame
                .encryption()
                .map(|encryption| encryption_to_send(encryption))
                .transpose()?,
        };
        let response = self.call(|connection, sender| {
            connection
                .call(message, move |response| {
                    let _ = sender.send(response.ok().map(|response| (response.error, response.output)));
                })
                .is_ok()
        })?;
        let (error, output) = response;
        self.take_output(&output)?;
        error.map_or(Ok(()), |error| Err(Self::checked_error(error)))
    }

    fn signal_end_of_stream(&mut self) {
        if self.reached_end_of_stream {
            return;
        }
        self.reached_end_of_stream = true;
        let message = video_decoder_server::messages::DrainAudioDecoder {
            decoder_id: self.decoder_id,
        };
        // A server that is lost has nothing more to give.
        let output = self
            .call(|connection, sender| {
                connection
                    .call(message, move |response| {
                        let _ = sender.send(response.ok().map(|response| response.output));
                    })
                    .is_ok()
            })
            .unwrap_or_default();
        let _ = self.take_output(&output);
    }

    fn write_next_block(&mut self, block: &mut AudioBlock) -> DecoderErrorOr<()> {
        let Some(samples) = self.decoded.front_mut() else {
            return Err(if self.reached_end_of_stream {
                DecoderError::with_description(DecoderErrorCategory::EndOfStream, "The decoder has been drained")
            } else {
                DecoderError::with_description(DecoderErrorCategory::NeedsMoreInput, "The decoder needs more input")
            });
        };
        samples.write_next_block(block);
        if samples.frames_left() == 0 {
            self.decoded.pop_front();
        }
        Ok(())
    }

    fn flush(&mut self) {
        self.decoded.clear();
        self.reached_end_of_stream = false;
        let decoder_id = self.decoder_id;
        self.connection.with_target(|connection| {
            let _ = connection
                .server()
                .post(video_decoder_server::messages::FlushAudioDecoder { decoder_id });
        });
    }

    fn decodes_encrypted_frames(&self) -> bool {
        true
    }

    fn name(&self) -> String {
        "MediaCodec, protected".into()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn audio(channel_count: u32, samples: &[f32]) -> Media_DecodedAudio {
        Media_DecodedAudio {
            timestamp: Duration::from_milliseconds(500),
            sample_rate: 48_000,
            channel_count,
            samples: samples.iter().flat_map(|sample| sample.to_le_bytes()).collect(),
        }
    }

    #[test]
    fn samples_are_handed_out_by_channel() {
        let mut samples = DecodedSamples::from_message(&audio(2, &[0.1, 0.2, 0.3, 0.4])).unwrap();
        let mut block = AudioBlock::default();
        samples.write_next_block(&mut block);
        assert_eq!(block.channel_data(0), [0.1, 0.3]);
        assert_eq!(block.channel_data(1), [0.2, 0.4]);
        assert_eq!(block.media_time_start(), Duration::from_milliseconds(500));
        assert_eq!(samples.frames_left(), 0);
    }

    #[test]
    fn long_audio_fills_several_blocks() {
        let mut samples = DecodedSamples::from_message(&audio(1, &vec![0.5; 5000])).unwrap();
        let mut block = AudioBlock::default();
        samples.write_next_block(&mut block);
        assert_eq!(block.frame_count(), 4096);
        samples.write_next_block(&mut block);
        assert_eq!(block.frame_count(), 904);
        assert!(block.media_time_start() > Duration::from_milliseconds(585));
    }

    #[test]
    fn audio_that_makes_no_sense_is_refused() {
        assert!(DecodedSamples::from_message(&audio(2, &[0.1, 0.2, 0.3])).is_none());
        assert!(DecodedSamples::from_message(&audio(0, &[])).is_none());
        let mut without_rate = audio(1, &[0.1]);
        without_rate.sample_rate = 0;
        assert!(DecodedSamples::from_message(&without_rate).is_none());
    }

    #[test]
    fn samples_that_are_no_numbers_are_silent() {
        let mut samples = DecodedSamples::from_message(&audio(1, &[f32::NAN, 0.25])).unwrap();
        let mut block = AudioBlock::default();
        samples.write_next_block(&mut block);
        assert_eq!(block.channel_data(0), [0.0, 0.25]);
    }
}
