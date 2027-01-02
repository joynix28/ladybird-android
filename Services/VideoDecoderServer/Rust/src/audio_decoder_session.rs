/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use crate::encryption::frame_encryption_from_message;
use crate::ipc_types::Media_DecodedAudio;
use crate::ipc_types::video_decoder_server::messages::{
    CreateAudioDecoder, CreateAudioDecoderResponse, DecodeAudioFrame, DecodeAudioFrameResponse,
    DrainAudioDecoderResponse,
};
use libipc_rust::Reply;
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr};
use libmediadecoders_rust::platform_audio_decoder::{
    DecodedAudio, PlatformAudioDecoder, create_platform_audio_decoder,
};
use std::sync::mpsc::{Receiver, Sender, channel};

enum Command {
    Decode(DecodeAudioFrame, Reply<DecodeAudioFrameResponse>),
    Drain(Reply<DrainAudioDecoderResponse>),
    Flush,
}

// An audio decoder on a thread of its own, which ends once the session is dropped and what was asked of it is done.
pub struct AudioDecoderSession {
    commands: Sender<Command>,
}

impl AudioDecoderSession {
    pub fn create(
        message: CreateAudioDecoder,
        reply: Reply<CreateAudioDecoderResponse>,
    ) -> std::io::Result<AudioDecoderSession> {
        let (commands, received_commands) = channel();
        std::thread::Builder::new()
            .name("Audio Decoder".to_string())
            .spawn(move || {
                let decoder = create_platform_audio_decoder(
                    message.codec_id,
                    message.sample_rate,
                    message.channel_count,
                    &message.codec_initialization_data,
                );
                match decoder {
                    Ok(decoder) => {
                        reply.send(CreateAudioDecoderResponse { error: None });
                        run(decoder, &received_commands);
                    }
                    Err(error) => reply.send(CreateAudioDecoderResponse { error: Some(error) }),
                }
            })?;
        Ok(AudioDecoderSession { commands })
    }

    // A decoder that could not be created has no thread anymore, so that what is asked of it goes unanswered. Its client
    // heard of that.
    pub fn decode(&self, message: DecodeAudioFrame, reply: Reply<DecodeAudioFrameResponse>) {
        let _ = self.commands.send(Command::Decode(message, reply));
    }

    pub fn drain(&self, reply: Reply<DrainAudioDecoderResponse>) {
        let _ = self.commands.send(Command::Drain(reply));
    }

    pub fn flush(&self) {
        let _ = self.commands.send(Command::Flush);
    }
}

fn run(mut decoder: Box<dyn PlatformAudioDecoder>, commands: &Receiver<Command>) {
    while let Ok(command) = commands.recv() {
        let mut output = Vec::new();
        match command {
            Command::Decode(message, reply) => {
                let error = decode(decoder.as_mut(), message, &mut output).err();
                reply.send(DecodeAudioFrameResponse {
                    error,
                    output: output_to_send(output),
                });
            }
            Command::Drain(reply) => {
                decoder.drain(&mut output);
                reply.send(DrainAudioDecoderResponse {
                    output: output_to_send(output),
                });
            }
            Command::Flush => decoder.flush(),
        }
    }
}

fn decode(
    decoder: &mut dyn PlatformAudioDecoder,
    message: DecodeAudioFrame,
    output: &mut Vec<DecodedAudio>,
) -> DecoderErrorOr<()> {
    let encryption = match message.encryption {
        Some(encryption) => Some(frame_encryption_from_message(encryption).ok_or_else(|| {
            DecoderError::with_description(
                DecoderErrorCategory::Invalid,
                "How an audio frame is encrypted makes no sense",
            )
        })?),
        None => None,
    };
    decoder.decode(
        &message.data,
        message.presentation_timestamp,
        message.new_codec_configuration.as_deref(),
        encryption.as_ref(),
        output,
    )
}

fn output_to_send(output: Vec<DecodedAudio>) -> Vec<Media_DecodedAudio> {
    output
        .into_iter()
        .map(|audio| Media_DecodedAudio {
            timestamp: audio.timestamp,
            sample_rate: audio.sample_rate,
            channel_count: audio.channel_count,
            samples: audio.samples,
        })
        .collect()
}
