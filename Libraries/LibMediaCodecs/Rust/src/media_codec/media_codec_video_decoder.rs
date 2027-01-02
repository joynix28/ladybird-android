/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

use super::crypto::{crypto_info, open_crypto};
use super::ndk::{BUFFER_FLAG_END_OF_STREAM, BUFFER_FLAG_KEY_FRAME, BufferInfo, Codec, CodecEvents, Format};
use super::output_picture::{COLOR_FORMAT_YUV_P010, COLOR_FORMAT_YUV420_FLEXIBLE, OutputPicture};
use super::stream_format::{StreamFormat, length_size_of_nal_units, mime_type_of_video_codec};
use super::{annex_b, is_software_preferred_for_clear_video};
use crate::ffi::VideoFramePool;
use crate::ready_outputs::ReadyOutputs;
use crate::video_bitstream_analysis::VideoBitstreamAnalysis;
use ak::time::Duration;
use libmedia_rust::codec_id::CodecID;
use libmedia_rust::codec_parameters::ParsedCodec;
use libmedia_rust::codecs::stream_format_tracker::{StreamFormatTracker, StreamFormatTrackerImplementation};
use libmedia_rust::coded_frame::CodedFrame;
use libmedia_rust::color::color_metadata::ColorMetadata;
use libmedia_rust::decoder_capabilities::DecoderCapabilities;
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr, try_copy_bytes};
use libmedia_rust::encryption::{FrameEncryption, PlatformKey, Subsample};
use libmedia_rust::limits::video_frame_exceeds_limits;
use libmedia_rust::subsampling::Subsampling;
use libmedia_rust::video_bitstream_metadata::VideoBitstreamMetadata;
use libmedia_rust::video_decoder::{
    DecodeCompletedCallback, DecodeCompletion, DecodeIntent, StorageFreedCallback, VideoDecoder,
};
use libmedia_rust::video_frame::VideoFrame;
use libmedia_rust::video_frame_metadata::frame_plane_layout;
use std::collections::{HashMap, VecDeque};
use std::sync::{Arc, Condvar, Mutex, MutexGuard, OnceLock};
use std::thread::JoinHandle;
use std::time::Instant;

// The codec has buffers of its own for the frames ahead of the one that it decodes. Once it has no more of them, a few
// frames wait here, and after that our caller.
const MAXIMUM_FRAMES_AWAITING_INPUT: usize = 2;

// A codec does not say whether it is still decoding a frame or holds it back, until later ones tell in which order they
// come out. After this long, it is taken to hold the frames that it has.
const TIME_UNTIL_FRAMES_ARE_HELD_BACK: std::time::Duration = std::time::Duration::from_millis(100);

// A codec that has done nothing for this long although it has something to do is not going to.
const TIME_UNTIL_CODEC_IS_STUCK: std::time::Duration = std::time::Duration::from_secs(3);

// Frames that never came out, such as those that a codec drops, are forgotten once this many later ones have gone in.
const MAXIMUM_FRAMES_BEHIND: u64 = 64;

// What a codec calls a frame is its time in microseconds, which decoders go by for how fast they have to run. The bits
// above those tell which flush the frame came after.
const BITS_OF_FRAME_TIME: u32 = 40;
const MAXIMUM_FLUSH_COUNT: i64 = 1 << 22;

fn time_of_frame(timestamp: Duration) -> i64 {
    timestamp.to_microseconds() & ((1 << BITS_OF_FRAME_TIME) - 1)
}

// What goes out with the picture of a frame.
struct Picture {
    sequence_number: u64,
    timestamp: Duration,
    duration: Duration,
    intent: DecodeIntent,
    color_metadata: ColorMetadata,
}

struct InputFrame {
    data: Vec<u8>,
    subsamples: Vec<Subsample>,
    encryption: Option<Arc<FrameEncryption>>,
    is_keyframe: bool,
    // What the codec has to be started with, unless it already is.
    format: Arc<StreamFormat>,
    picture: Picture,
}

impl InputFrame {
    fn key(&self) -> Option<&Arc<PlatformKey>> {
        self.encryption.as_ref()?.key.as_ref()
    }
}

enum Input {
    Frame(Box<InputFrame>),
    EndOfStream,
}

#[derive(Default)]
struct State {
    // What our caller wants.
    inputs: VecDeque<Input>,
    flush_is_requested: bool,
    exit_is_requested: bool,
    end_of_stream_was_signaled: bool,
    caller_is_waiting: bool,
    decode_completed_callback: Option<DecodeCompletedCallback>,

    // What the codec and the frame pool told.
    free_input_buffers: VecDeque<usize>,
    filled_output_buffers: VecDeque<(usize, BufferInfo)>,
    codec_failure: Option<DecoderError>,
    freed_slot_count: u64,

    // What the worker has done.
    outputs: ReadyOutputs<Arc<VideoFrame>>,
    is_waiting_for_slot: bool,
    frames_in_codec: usize,
    frames_are_held_back: bool,
    worker_has_ended: bool,
    codec_name: Option<String>,

    // Every change that the worker may have to act on raises this.
    event_count: u64,
}

impl State {
    fn has_any_decode_in_progress(&self) -> bool {
        if !self.outputs.is_empty() || !self.filled_output_buffers.is_empty() {
            return true;
        }
        (!self.inputs.is_empty() || self.frames_in_codec > 0) && !self.frames_are_held_back
    }
}

struct Shared {
    state: Mutex<State>,
    changed: Condvar,
}

impl Shared {
    fn lock(&self) -> MutexGuard<'_, State> {
        self.state.lock().unwrap()
    }

    // Makes a change that the worker has to hear of.
    fn change(&self, change: impl FnOnce(&mut State)) {
        let mut state = self.lock();
        change(&mut state);
        state.event_count = state.event_count.wrapping_add(1);
        self.changed.notify_all();
    }

    // Makes a change that our caller has to hear of.
    fn report(&self, completion: DecodeCompletion, change: impl FnOnce(&mut State)) {
        let mut state = self.lock();
        change(&mut state);
        self.changed.notify_all();
        if !state.caller_is_waiting
            && let Some(callback) = &state.decode_completed_callback
        {
            callback(completion);
        }
    }
}

impl CodecEvents for Shared {
    fn input_buffer_is_free(&self, index: usize) {
        self.change(|state| state.free_input_buffers.push_back(index));
    }

    fn output_buffer_is_filled(&self, index: usize, info: BufferInfo) {
        self.change(|state| state.filled_output_buffers.push_back((index, info)));
    }

    fn codec_failed(&self, error: DecoderError) {
        self.change(|state| state.codec_failure = Some(error));
    }
}

struct StartedCodec {
    codec: Codec,
    format: Arc<StreamFormat>,
    key: Option<Arc<PlatformKey>>,
    end_of_stream_was_queued: bool,
    has_output_anything: bool,
}

enum OutputBufferUse {
    Done,
    NeedsSlot,
}

// Does everything that a codec is needed for, on a thread of its own.
struct Worker {
    shared: Arc<Shared>,
    frame_pool: Arc<VideoFramePool>,
    unstarted_codec: Option<Codec>,
    codec: Option<StartedCodec>,
    pictures: HashMap<i64, Picture>,
    flush_count: i64,
    last_progress: Instant,
}

impl Worker {
    fn run(mut self) {
        loop {
            let seen_event_count;
            {
                let state = self.shared.lock();
                if state.exit_is_requested {
                    break;
                }
                seen_event_count = state.event_count;
                if state.flush_is_requested {
                    drop(state);
                    self.flush();
                    continue;
                }
            }
            match self.make_progress() {
                Ok(true) => {
                    self.last_progress = Instant::now();
                    self.shared.lock().frames_are_held_back = false;
                }
                Ok(false) => self.wait_for_event(seen_event_count),
                Err(error) => {
                    self.fail(error);
                    self.wait_for_event(seen_event_count);
                }
            }
        }
        // NB: The codec goes first, as it tells the shared state of its buffers until then.
        self.codec = None;
        self.unstarted_codec = None;
        let mut state = self.shared.lock();
        state.worker_has_ended = true;
        self.shared.changed.notify_all();
    }

    fn make_progress(&mut self) -> DecoderErrorOr<bool> {
        if let Some(failure) = self.shared.lock().codec_failure.take() {
            return Err(failure);
        }
        let has_taken_output = self.take_output()?;
        let has_given_input = self.give_input()?;
        Ok(has_taken_output || has_given_input)
    }

    fn wait_for_event(&mut self, seen_event_count: u64) {
        let mut state = self.shared.lock();
        while state.event_count == seen_event_count {
            let is_draining = self.codec.as_ref().is_some_and(|codec| codec.end_of_stream_was_queued);
            let has_work = is_draining || !state.inputs.is_empty();
            let has_frames = state.frames_in_codec > 0 || !state.inputs.is_empty();
            let time_limit = if state.is_waiting_for_slot {
                None
            } else if has_frames && !state.frames_are_held_back {
                Some(TIME_UNTIL_FRAMES_ARE_HELD_BACK)
            } else if has_work {
                Some(TIME_UNTIL_CODEC_IS_STUCK)
            } else {
                None
            };
            let Some(time_limit) = time_limit else {
                state = self.shared.changed.wait(state).unwrap();
                continue;
            };
            let time_left = time_limit.saturating_sub(self.last_progress.elapsed());
            if !time_left.is_zero() {
                state = self.shared.changed.wait_timeout(state, time_left).unwrap().0;
                continue;
            }
            if time_limit == TIME_UNTIL_FRAMES_ARE_HELD_BACK {
                drop(state);
                self.shared.report(DecodeCompletion::ProducedNothing, |state| {
                    state.frames_are_held_back = true;
                });
                state = self.shared.lock();
                continue;
            }
            drop(state);
            self.last_progress = Instant::now();
            if is_draining {
                // All that it had is taken to have come out.
                self.finish_codec();
            } else {
                self.fail(DecoderError::with_description(
                    DecoderErrorCategory::NotImplemented,
                    "The decoder of the system takes no more frames",
                ));
            }
            return;
        }
    }

    // Gives up on the frames so far. Our caller goes on with another decoder, if it has one.
    fn fail(&mut self, error: DecoderError) {
        let is_encrypted = self.codec.as_ref().is_some_and(|codec| codec.key.is_some())
            || matches!(self.shared.lock().inputs.front(), Some(Input::Frame(frame)) if frame.encryption.is_some());
        ak::dbgln!("MediaCodec: {error}");
        let category = if is_encrypted {
            DecoderErrorCategory::Invalid
        } else {
            DecoderErrorCategory::NotImplemented
        };
        let error = DecoderError::format(category, format_args!("{error}"));
        self.codec = None;
        self.pictures.clear();
        let mut discarded_inputs = VecDeque::new();
        self.shared.report(DecodeCompletion::ProducedOutput, |state| {
            discarded_inputs = std::mem::take(&mut state.inputs);
            state.free_input_buffers.clear();
            state.filled_output_buffers.clear();
            state.frames_in_codec = 0;
            state.is_waiting_for_slot = false;
            state.outputs.push_failure(error);
        });
    }

    fn flush(&mut self) {
        self.pictures.clear();
        self.flush_count = self.flush_count.wrapping_add(1) % MAXIMUM_FLUSH_COUNT;
        // NB: A codec forgets what it was started with if it is flushed before its first output. The end of a stream that
        //     comes out after the flush could not be told from that of the next one.
        if let Some(started) = &mut self.codec
            && (!started.has_output_anything || started.end_of_stream_was_queued || started.codec.flush().is_err())
        {
            self.codec = None;
        }
        let discarded = {
            let mut state = self.shared.lock();
            state.free_input_buffers.clear();
            state.filled_output_buffers.clear();
            state.codec_failure = None;
            (std::mem::take(&mut state.inputs), std::mem::take(&mut state.outputs))
        };
        // NB: This frees slots, which changes the state.
        drop(discarded);
        if let Some(started) = &mut self.codec
            && started.codec.resume().is_err()
        {
            self.codec = None;
        }
        self.last_progress = Instant::now();
        let mut state = self.shared.lock();
        state.flush_is_requested = false;
        state.is_waiting_for_slot = false;
        state.frames_in_codec = 0;
        state.frames_are_held_back = false;
        self.shared.changed.notify_all();
    }

    fn is_interrupted(state: &State) -> bool {
        state.flush_is_requested || state.exit_is_requested
    }

    fn take_output(&mut self) -> DecoderErrorOr<bool> {
        let mut has_taken_output = false;
        loop {
            let ((index, info), freed_slot_count) = {
                let state = self.shared.lock();
                if Self::is_interrupted(&state) {
                    return Ok(has_taken_output);
                }
                let Some(output) = state.filled_output_buffers.front().copied() else {
                    return Ok(has_taken_output);
                };
                (output, state.freed_slot_count)
            };
            match self.use_output_buffer(index, &info)? {
                OutputBufferUse::Done => {
                    has_taken_output = true;
                    // NB: The buffers of a codec that is done were forgotten with it.
                    let frames_in_codec = self.pictures.len();
                    self.shared.report(DecodeCompletion::ProducedNothing, |state| {
                        if state
                            .filled_output_buffers
                            .front()
                            .is_some_and(|(front, _)| *front == index)
                        {
                            state.filled_output_buffers.pop_front();
                        }
                        state.frames_in_codec = frames_in_codec;
                        state.is_waiting_for_slot = false;
                    });
                }
                OutputBufferUse::NeedsSlot => {
                    // A slot that was freed since may be the one.
                    if self.shared.lock().freed_slot_count != freed_slot_count {
                        continue;
                    }
                    self.shared.report(DecodeCompletion::ProducedNothing, |state| {
                        state.is_waiting_for_slot = state.freed_slot_count == freed_slot_count;
                    });
                    return Ok(has_taken_output);
                }
            }
        }
    }

    fn use_output_buffer(&mut self, index: usize, info: &BufferInfo) -> DecoderErrorOr<OutputBufferUse> {
        let Some(started) = &mut self.codec else {
            return Ok(OutputBufferUse::Done);
        };
        let is_end_of_stream = info.flags & BUFFER_FLAG_END_OF_STREAM != 0;
        if info.size > 0 && info.presentation_time_us >> BITS_OF_FRAME_TIME != self.flush_count {
            // The codec told of it before it was flushed, which took the buffer back.
            return Ok(OutputBufferUse::Done);
        }
        if info.size > 0
            && let Some(picture) = self.pictures.get(&info.presentation_time_us)
        {
            if picture.intent == DecodeIntent::Output {
                let Some(frame) = Self::copy_picture(started, index, info, picture, &self.frame_pool)? else {
                    return Ok(OutputBufferUse::NeedsSlot);
                };
                if let Some(frame) = frame {
                    self.shared
                        .report(DecodeCompletion::ProducedOutput, |state| state.outputs.push(frame));
                }
            }
            let sequence_number = picture.sequence_number;
            self.pictures.remove(&info.presentation_time_us);
            self.pictures
                .retain(|_, picture| picture.sequence_number.saturating_add(MAXIMUM_FRAMES_BEHIND) >= sequence_number);
        }
        started.has_output_anything = true;
        if is_end_of_stream {
            self.finish_codec();
        } else {
            started.codec.release_output_buffer(index);
        }
        Ok(OutputBufferUse::Done)
    }

    // Returns nothing if no slot is free, and no frame if the buffer was taken back by a flush.
    fn copy_picture(
        started: &mut StartedCodec,
        index: usize,
        info: &BufferInfo,
        picture: &Picture,
        frame_pool: &VideoFramePool,
    ) -> DecoderErrorOr<Option<Option<Arc<VideoFrame>>>> {
        let size_of_stream = started.format.size;
        let has_slot = started.codec.with_output_buffer(index, info, |format, bytes| {
            let crop = format.rectangle(c"crop");
            let layout_in_buffer = format
                .bytes(c"image-data")
                .and_then(|image_data| OutputPicture::from_image_data(&image_data, crop))
                .or_else(|| {
                    OutputPicture::from_color_format(
                        format.integer(c"color-format")?,
                        libmedia_rust::gfx::IntSize::new(
                            format.integer(c"width").unwrap_or(size_of_stream.width()),
                            format.integer(c"height").unwrap_or(size_of_stream.height()),
                        ),
                        format.integer(c"stride"),
                        format.integer(c"slice-height"),
                        crop,
                    )
                });
            let Some(layout_in_buffer) = layout_in_buffer else {
                return Err(DecoderError::format(
                    DecoderErrorCategory::NotImplemented,
                    format_args!(
                        "The decoder of the system outputs color format {:?}, which is not known",
                        format.integer(c"color-format")
                    ),
                ));
            };
            let size = layout_in_buffer.size;
            if video_frame_exceeds_limits(
                u64::from(size.width().unsigned_abs()),
                u64::from(size.height().unsigned_abs()),
            ) {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::NotImplemented,
                    "A picture is larger than what is supported",
                ));
            }
            let layout = frame_plane_layout(size, layout_in_buffer.bit_depth, Subsampling::yuv420(), false).map_err(
                |error| {
                    DecoderError::format(
                        DecoderErrorCategory::Invalid,
                        format_args!("Failed to compute video frame plane layout: {error}"),
                    )
                },
            )?;
            let Some(mut slot) = frame_pool.try_acquire(layout.total_byte_count) else {
                return Ok(None);
            };
            if layout.total_byte_count > slot.size() {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::Memory,
                    "Video frame format does not fit its buffer",
                ));
            }
            let was_copied = layout_in_buffer.copy(bytes, [0, layout.u_offset, layout.v_offset], |offset, samples| {
                slot.copy_from(offset, samples);
            });
            if was_copied.is_none() {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::NotImplemented,
                    "The decoder of the system output a picture that is not within its buffer",
                ));
            }
            Ok(Some(Arc::new(VideoFrame::new(
                picture.timestamp,
                picture.duration,
                size.to_type(),
                layout_in_buffer.bit_depth,
                Subsampling::yuv420(),
                picture.color_metadata,
                slot.into_storage(),
                None,
            ))))
        })?;
        Ok(match has_slot {
            None => Some(None),
            Some(None) => None,
            Some(Some(frame)) => Some(Some(frame)),
        })
    }

    // Lets go of a codec that has output the end of its stream, or is taken to have.
    fn finish_codec(&mut self) {
        self.codec = None;
        self.pictures.clear();
        self.shared.report(DecodeCompletion::ProducedNothing, |state| {
            state.free_input_buffers.clear();
            state.filled_output_buffers.clear();
            state.frames_in_codec = 0;
            // The stream only goes on if there are frames left, which another codec then decodes.
            if matches!(state.inputs.front(), Some(Input::EndOfStream)) {
                state.inputs.pop_front();
                state.outputs.mark_end_of_stream();
            }
        });
    }

    fn give_input(&mut self) -> DecoderErrorOr<bool> {
        let mut has_given_input = false;
        loop {
            let mut state = self.shared.lock();
            if Self::is_interrupted(&state) {
                return Ok(has_given_input);
            }
            let is_end_of_stream = match state.inputs.front() {
                None => return Ok(has_given_input),
                Some(Input::EndOfStream) => true,
                Some(Input::Frame(frame)) => {
                    // A change of what the codec was started with ends the stream that it has.
                    self.codec.as_ref().is_some_and(|started| {
                        started.format != frame.format
                            || (frame.encryption.is_some() && started.key.as_ref() != frame.key())
                    })
                }
            };

            if is_end_of_stream {
                let Some(started) = &mut self.codec else {
                    drop(state);
                    self.finish_codec();
                    return Ok(true);
                };
                if started.end_of_stream_was_queued {
                    return Ok(has_given_input);
                }
                if self.pictures.is_empty() {
                    // It has nothing left to output.
                    drop(state);
                    self.finish_codec();
                    has_given_input = true;
                    continue;
                }
                let Some(index) = state.free_input_buffers.pop_front() else {
                    return Ok(has_given_input);
                };
                drop(state);
                let time = self.flush_count << BITS_OF_FRAME_TIME;
                if started
                    .codec
                    .queue_input(index, &[], None, time, BUFFER_FLAG_END_OF_STREAM)?
                {
                    started.end_of_stream_was_queued = true;
                    has_given_input = true;
                }
                continue;
            }

            let Some(started) = &mut self.codec else {
                let Some(Input::Frame(frame)) = state.inputs.front() else {
                    return Ok(has_given_input);
                };
                let format = frame.format.clone();
                let key = frame.key().cloned();
                drop(state);
                self.start_codec(format, key)?;
                has_given_input = true;
                continue;
            };
            let Some(index) = state.free_input_buffers.pop_front() else {
                return Ok(has_given_input);
            };
            let Some(Input::Frame(frame)) = state.inputs.pop_front() else {
                return Ok(has_given_input);
            };
            drop(state);

            let mut time = (self.flush_count << BITS_OF_FRAME_TIME) | time_of_frame(frame.picture.timestamp);
            while self.pictures.contains_key(&time) {
                time = time.wrapping_add(1);
            }
            let info = match &frame.encryption {
                Some(encryption) => Some(crypto_info(encryption, &frame.subsamples, frame.data.len())?),
                None => None,
            };
            let flags = if frame.is_keyframe { BUFFER_FLAG_KEY_FRAME } else { 0 };
            if !started
                .codec
                .queue_input(index, &frame.data, info.as_ref(), time, flags)?
            {
                // The buffer was not ours after all, so the frame waits for another.
                self.shared.lock().inputs.push_front(Input::Frame(frame));
                continue;
            }
            self.pictures.insert(time, frame.picture);
            has_given_input = true;
            let frames_in_codec = self.pictures.len();
            self.shared.report(DecodeCompletion::ProducedNothing, |state| {
                state.frames_in_codec = frames_in_codec;
            });
        }
    }

    fn start_codec(&mut self, format: Arc<StreamFormat>, key: Option<Arc<PlatformKey>>) -> DecoderErrorOr<()> {
        let mut codec = match self.unstarted_codec.take() {
            Some(codec) => codec,
            None => Codec::for_mime_type(format.mime_type)?,
        };
        if key.is_none() {
            // FFmpeg is the faster one of two programs, and the only one that is known to keep pictures of more than 8 bits.
            if !codec.is_hardware() || format.bit_depth != 8 || is_software_preferred_for_clear_video() {
                return Err(DecoderError::format(
                    DecoderErrorCategory::NotImplemented,
                    format_args!("{} is not used for this video", codec.name()),
                ));
            }
        }

        let mut description = Format::new()?;
        let mime_type = std::ffi::CString::new(format.mime_type).unwrap_or_default();
        description.set_string(c"mime", &mime_type);
        description.set_integer(c"width", format.size.width());
        description.set_integer(c"height", format.size.height());
        description.set_integer(c"max-input-size", format.maximum_input_size());
        description.set_integer(
            c"color-format",
            if format.bit_depth > 8 {
                COLOR_FORMAT_YUV_P010
            } else {
                COLOR_FORMAT_YUV420_FLEXIBLE
            },
        );
        // Video plays in real time.
        description.set_integer(c"priority", 0);
        for (name, data) in [c"csd-0", c"csd-1"].iter().zip(&format.codec_specific_data) {
            description.set_bytes(name, data);
        }
        let crypto = key.as_deref().map(open_crypto).transpose()?;
        codec.start(&description, crypto, Some(self.shared.clone()))?;

        let name = codec.name().to_owned();
        self.codec = Some(StartedCodec {
            codec,
            format,
            key,
            end_of_stream_was_queued: false,
            has_output_anything: false,
        });
        self.shared.lock().codec_name = Some(name);
        Ok(())
    }
}

// Decodes with the decoders of Android, mostly on the chip. They also decode protected video, given the session of a key
// system that has its keys.
pub struct MediaCodecVideoDecoder {
    shared: Arc<Shared>,
    worker: Option<JoinHandle<()>>,
    frame_pool: Arc<VideoFramePool>,

    tracker: Box<StreamFormatTracker>,
    configuration: Vec<u8>,
    format: Option<Arc<StreamFormat>>,
    format_may_have_changed: bool,
    bitstream_analysis: VideoBitstreamAnalysis,
    next_sequence_number: u64,
}

impl MediaCodecVideoDecoder {
    pub fn capabilities(codec: &ParsedCodec) -> Option<DecoderCapabilities> {
        // Starting a decoder is what tells whether there is one, which takes too long to do for each question.
        static DECODERS: OnceLock<[Option<bool>; 4]> = OnceLock::new();
        let decoders = DECODERS.get_or_init(|| {
            [CodecID::H264, CodecID::H265, CodecID::VP9, CodecID::AV1].map(|codec_id| {
                let codec = Codec::for_mime_type(mime_type_of_video_codec(codec_id)?).ok()?;
                ak::dbgln!("MediaCodec: {codec_id} is decoded by {}", codec.name());
                Some(codec.is_hardware())
            })
        });
        let is_hardware = match codec.codec_id() {
            CodecID::H264 => decoders[0],
            CodecID::H265 => decoders[1],
            CodecID::VP9 => decoders[2],
            CodecID::AV1 => decoders[3],
            _ => None,
        }?;
        Some(DecoderCapabilities {
            smooth: true,
            power_efficient: is_hardware,
        })
    }

    pub fn try_create(codec_id: CodecID, codec_initialization_data: &[u8]) -> DecoderErrorOr<Box<dyn VideoDecoder>> {
        let Some(mime_type) = mime_type_of_video_codec(codec_id) else {
            return Err(DecoderError::format(
                DecoderErrorCategory::NotImplemented,
                format_args!("No decoder of the system is used for {codec_id}"),
            ));
        };
        let codec = Codec::for_mime_type(mime_type)?;
        let mut tracker = StreamFormatTracker::create(&ParsedCodec::new(codec_id), codec_initialization_data)?;
        tracker.track_reference_frame_sizes();
        let frame_pool = Arc::new(VideoFramePool::create().map_err(|error| {
            DecoderError::format(
                DecoderErrorCategory::Memory,
                format_args!("Failed to create a video frame pool: {error}"),
            )
        })?);
        let shared = Arc::new(Shared {
            state: Mutex::new(State {
                codec_name: Some(codec.name().to_owned()),
                ..State::default()
            }),
            changed: Condvar::new(),
        });
        let worker = Worker {
            shared: shared.clone(),
            frame_pool: frame_pool.clone(),
            unstarted_codec: Some(codec),
            codec: None,
            pictures: HashMap::new(),
            flush_count: 0,
            last_progress: Instant::now(),
        };
        let worker = libmedia_rust::decoder_try_alloc!(
            std::thread::Builder::new()
                .name("MediaCodec".to_string())
                .spawn(move || worker.run())
        );
        let mut decoder = Self {
            shared,
            worker: Some(worker),
            frame_pool,
            tracker,
            configuration: try_copy_bytes(codec_initialization_data)?.into_vec(),
            format: None,
            format_may_have_changed: true,
            bitstream_analysis: VideoBitstreamAnalysis::new(
                codec_id,
                codec_initialization_data,
                codec_id == CodecID::H265,
            )?,
            next_sequence_number: 0,
        };
        decoder.set_storage_freed_callback(None);
        Ok(Box::new(decoder))
    }

    // Takes what the frame says of the format of the stream, which nothing but its configuration does if all of the frame
    // is encrypted.
    fn follow_format(&mut self, coded_frame: &CodedFrame) -> DecoderErrorOr<Arc<StreamFormat>> {
        if let Some(configuration) = coded_frame.new_codec_configuration() {
            self.configuration = try_copy_bytes(configuration)?.into_vec();
            self.format_may_have_changed |= self.tracker.apply_configuration(configuration)?;
        }
        let is_all_encrypted = coded_frame
            .encryption()
            .is_some_and(|encryption| encryption.subsamples.is_empty());
        if !is_all_encrypted {
            self.format_may_have_changed |= self.tracker.apply_frame_data(coded_frame.data())?;
        }
        if let StreamFormatTrackerImplementation::VP9(tracker) = self.tracker.implementation()
            && !is_all_encrypted
            && tracker.frame_scales_references()
        {
            return Err(DecoderError::with_description(
                DecoderErrorCategory::NotImplemented,
                "The frame predicts from a reference frame of another size",
            ));
        }
        if self.format_may_have_changed
            && let Some(format) = StreamFormat::of_stream(&self.tracker, &self.configuration)
        {
            if self.format.as_deref() != Some(&format) {
                self.format = Some(Arc::new(format));
            }
            self.format_may_have_changed = false;
        }
        self.format
            .clone()
            .ok_or_else(|| DecoderError::corrupted("The stream has not said what its format is"))
    }
}

impl Drop for MediaCodecVideoDecoder {
    fn drop(&mut self) {
        self.shared.change(|state| {
            state.exit_is_requested = true;
            state.decode_completed_callback = None;
        });
        if let Some(worker) = self.worker.take() {
            let _ = worker.join();
        }
        // NB: The pool keeps its callback, as pictures can still be on the screen. All that it holds of ours is a weak reference.
        let outputs = std::mem::take(&mut self.shared.lock().outputs);
        drop(outputs);
        self.frame_pool.shed_storage();
    }
}

impl VideoDecoder for MediaCodecVideoDecoder {
    fn set_storage_freed_callback(&mut self, callback: Option<StorageFreedCallback>) {
        let shared = Arc::downgrade(&self.shared);
        self.frame_pool.set_slot_freed_callback(Some(Box::new(move || {
            // NB: The worker hears of it before our caller does, which comes back for what the worker puts in the slot.
            if let Some(shared) = shared.upgrade() {
                shared.change(|state| {
                    state.freed_slot_count = state.freed_slot_count.wrapping_add(1);
                    state.is_waiting_for_slot = false;
                });
            }
            if let Some(callback) = &callback {
                callback();
            }
        })));
    }

    fn set_decode_completed_callback(&mut self, callback: Option<DecodeCompletedCallback>) {
        self.shared.lock().decode_completed_callback = callback;
    }

    fn has_any_decode_in_progress(&self) -> bool {
        self.shared.lock().has_any_decode_in_progress()
    }

    fn restricts_to_base_layer(&self) -> bool {
        self.bitstream_analysis.restricts_to_base_layer()
    }

    fn receive_coded_data(&mut self, coded_frame: &CodedFrame, intent: DecodeIntent) -> DecoderErrorOr<()> {
        let analyzed_frame = self.bitstream_analysis.analyze(coded_frame)?;
        let frame_to_send = analyzed_frame.restricted_frame.as_ref().unwrap_or(coded_frame);
        self.receive_analyzed_coded_data(frame_to_send, &analyzed_frame.bitstream_metadata, intent)
    }

    fn receive_analyzed_coded_data(
        &mut self,
        coded_frame: &CodedFrame,
        bitstream_metadata: &VideoBitstreamMetadata,
        intent: DecodeIntent,
    ) -> DecoderErrorOr<()> {
        let format = self.follow_format(coded_frame)?;
        let data = try_copy_bytes(coded_frame.data())?.into_vec();
        let encryption = coded_frame.encryption().cloned();
        let subsamples = encryption
            .as_ref()
            .map(|encryption| encryption.subsamples.clone())
            .unwrap_or_default();
        let (data, subsamples) = match length_size_of_nal_units(&self.tracker) {
            Some(length_size) => annex_b::from_length_prefixed(data, length_size, subsamples)
                .ok_or_else(|| DecoderError::corrupted("The lengths within a frame do not fit the frame"))?,
            None => (data, subsamples),
        };
        let mut color_metadata = bitstream_metadata.high_dynamic_range_metadata;
        color_metadata.cicp = format.cicp;
        let sequence_number = self.next_sequence_number;
        self.next_sequence_number = sequence_number.wrapping_add(1);
        let frame = InputFrame {
            data,
            subsamples,
            encryption,
            is_keyframe: coded_frame.is_keyframe(),
            format,
            picture: Picture {
                sequence_number,
                timestamp: coded_frame.presentation_timestamp(),
                duration: coded_frame.duration(),
                intent,
                color_metadata,
            },
        };
        self.shared.change(|state| {
            state.frames_are_held_back = false;
            state.inputs.push_back(Input::Frame(Box::new(frame)));
        });
        Ok(())
    }

    fn signal_end_of_stream(&mut self) {
        self.shared.change(|state| {
            if !state.end_of_stream_was_signaled {
                state.end_of_stream_was_signaled = true;
                state.frames_are_held_back = false;
                state.inputs.push_back(Input::EndOfStream);
            }
        });
    }

    fn take_next_output(
        &mut self,
        container_color_metadata: &ColorMetadata,
        _: Option<Duration>,
    ) -> DecoderErrorOr<Arc<VideoFrame>> {
        let mut state = self.shared.lock();
        let frame = loop {
            if let Some(output) = state.outputs.pop_front() {
                break output?;
            }
            if state.outputs.reached_end_of_stream() || state.worker_has_ended {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::EndOfStream,
                    "The decoder has been drained",
                ));
            }
            if state.is_waiting_for_slot {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::TryAgain,
                    "Every video frame slot is held elsewhere",
                ));
            }
            let has_to_wait = state.end_of_stream_was_signaled
                || !state.filled_output_buffers.is_empty()
                || state.inputs.len() >= MAXIMUM_FRAMES_AWAITING_INPUT;
            if !has_to_wait {
                return Err(DecoderError::with_description(
                    DecoderErrorCategory::NeedsMoreInput,
                    "The decoder has no finished frame to hand out",
                ));
            }
            state.caller_is_waiting = true;
            state = self.shared.changed.wait(state).unwrap();
            state.caller_is_waiting = false;
        };
        drop(state);

        let mut color_metadata = *container_color_metadata;
        color_metadata.adopt_specified_values(frame.color_metadata());
        if color_metadata == *frame.color_metadata() {
            return Ok(frame);
        }
        Ok(Arc::new(VideoFrame::new(
            frame.timestamp(),
            frame.duration(),
            frame.size(),
            frame.bit_depth(),
            frame.subsampling(),
            color_metadata,
            frame.storage().clone(),
            frame.alpha_type(),
        )))
    }

    fn flush(&mut self) {
        self.bitstream_analysis.forget_stream();
        self.tracker.forget_reference_frame_sizes();
        self.shared.change(|state| state.flush_is_requested = true);
        let mut state = self.shared.lock();
        while state.flush_is_requested && !state.worker_has_ended {
            state = self.shared.changed.wait(state).unwrap();
        }
        state.end_of_stream_was_signaled = false;
    }

    fn decodes_encrypted_frames(&self) -> bool {
        true
    }

    fn name(&self) -> String {
        match &self.shared.lock().codec_name {
            Some(name) => format!("MediaCodec, {name}"),
            None => "MediaCodec".into(),
        }
    }
}
