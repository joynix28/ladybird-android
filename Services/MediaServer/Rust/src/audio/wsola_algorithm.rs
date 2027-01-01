/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! Changes the speed of sound and keeps its pitch, by WSOLA (waveform similarity overlap-add).
//!
//! The method is the one that W. Verhelst and S. Hejmans describe in "An overlap-add technique based on waveform
//! similarity (WSOLA) for high quality time-scale modification of speech", ICASSP 1993. The output is a row of segments
//! of the input that overlap by half, each of them faded in over the end of the one before. A segment comes from about
//! where the playback rate puts it. From all of the places nearby, it comes from the one where the input sounds the most
//! like what would follow the segment before, so that the waves of the two line up.

use crate::audio::audio_buffer::AudioBuffer;
use crate::audio::audio_ring_buffer::AudioRingBuffer;
use ak::math::sin;
use libaudio_rust::sample_specification::SampleSpecification;
use libmedia_rust::audio_block::AudioBlock;

/// The length of a segment, which holds a few periods of the lowest voices.
const SEGMENT_MILLISECONDS: usize = 20;

/// How far a segment may move from where the playback rate puts it. This reaches one period of a wave of 70 Hz.
const SEARCH_MILLISECONDS: usize = 15;

/// The search first compares every so many frames, which finds the best place to within that many frames.
const COARSE_STEP: usize = 4;

pub struct WSOLAAlgorithm {
    sample_specification: SampleSpecification,

    /// Half a segment: how much output each segment adds.
    hop: usize,
    search_radius: usize,
    /// How much of a segment there is over its first half, from nothing to all of it. The segment before has the rest.
    fade_in: Vec<f32>,

    input: AudioRingBuffer,
    /// Where the playback rate puts the input of the next output, counted from the first frame that `input` holds.
    position: f64,
    /// Where the input goes on after what the last segment took from it, unless there is no segment yet.
    continuation: Option<usize>,

    /// Output that is finished, of which the first frames went out already.
    finished: AudioBuffer,
    finished_start: usize,
    finished_end: usize,

    candidates: Vec<f32>,
    target: Vec<f32>,
}

impl WSOLAAlgorithm {
    pub fn new(sample_specification: SampleSpecification) -> Self {
        let frames_in = |milliseconds: usize| {
            let sample_rate = sample_specification.sample_rate() as usize;
            sample_rate.saturating_mul(milliseconds) / 1000
        };
        let hop = (frames_in(SEGMENT_MILLISECONDS) / 2).max(1);
        let fade_in = (0..hop)
            .map(|frame| {
                let phase = frame as f32 / hop as f32 * std::f32::consts::FRAC_PI_2;
                sin(phase) * sin(phase)
            })
            .collect();
        Self {
            sample_specification,
            hop,
            search_radius: frames_in(SEARCH_MILLISECONDS),
            fade_in,
            input: AudioRingBuffer::new(sample_specification),
            position: 0.0,
            continuation: None,
            finished: AudioBuffer::new(sample_specification, hop),
            finished_start: 0,
            finished_end: 0,
            candidates: Vec::new(),
            target: Vec::new(),
        }
    }

    /// The length of a segment in frames.
    pub fn ola_window_size(&self) -> usize {
        self.hop.saturating_mul(2)
    }

    pub fn flush_buffers(&mut self) {
        self.input.clear();
        self.position = 0.0;
        self.continuation = None;
        self.finished_start = 0;
        self.finished_end = 0;
    }

    pub fn enqueue_buffer(&mut self, block: &AudioBlock) {
        self.input.append(block);
    }

    /// No input follows what is there, so silence takes its place, which lets all of the input out.
    pub fn mark_end_of_stream(&mut self, playback_rate: f32) {
        let furthest = (self.hop as f64 * f64::from(playback_rate.max(1.0))).ceil() as usize;
        self.input.append_silence(
            furthest
                .saturating_add(self.ola_window_size())
                .saturating_add(self.search_radius.saturating_mul(2)),
        );
    }

    /// Writes up to `frame_count` frames of output, and returns how many there were. There are fewer once more input is
    /// needed for the rest.
    pub fn fill_buffer(
        &mut self,
        destination: &mut AudioBlock,
        destination_offset: usize,
        frame_count: usize,
        playback_rate: f32,
    ) -> usize {
        if playback_rate <= 0.0 {
            return 0;
        }
        let mut written = 0;
        while written < frame_count {
            if self.finished_start == self.finished_end && !self.add_segment(playback_rate) {
                break;
            }
            let finished = self.finished_start..self.finished_end;
            let count = finished.len().min(frame_count.saturating_sub(written));
            for channel in 0..usize::from(self.sample_specification.channel_count()) {
                let source = &self.finished.channel_data(channel)[finished.clone()][..count];
                let target = &mut destination.channel_data_mut(channel)[destination_offset..][written..];
                target[..count].copy_from_slice(source);
            }
            self.finished_start = finished.start.saturating_add(count);
            written = written.saturating_add(count);
        }
        written
    }

    /// Finishes one more hop of output. Returns false if that takes more input than there is.
    fn add_segment(&mut self, playback_rate: f32) -> bool {
        let wanted = self.position.round() as usize;
        // The search goes up to here, and its last place takes a hop of input, which the next segment fades out of.
        let needed = wanted
            .saturating_add(self.search_radius)
            .saturating_add(self.ola_window_size());
        if self.input.frame_count() < needed {
            return false;
        }

        let start = match self.continuation {
            // What follows is where it should be, so there is nothing to join, as at the normal speed.
            Some(continuation) if continuation == wanted => wanted,
            Some(continuation) => self.find_most_similar(continuation, wanted),
            None => wanted,
        };
        self.cross_fade(self.continuation.unwrap_or(start), start);
        self.continuation = Some(start.saturating_add(self.hop));
        self.finished_start = 0;
        self.finished_end = self.hop;

        self.position += self.hop as f64 * f64::from(playback_rate);
        self.drop_used_input();
        true
    }

    /// Writes a hop of output that goes from the input at one place over to the input at another.
    fn cross_fade(&mut self, from: usize, to: usize) {
        self.input.copy_frames_to_buffer(from, self.hop, 0, &mut self.finished);
        if from == to {
            return;
        }
        let mut next = AudioBuffer::new(self.sample_specification, self.hop);
        self.input.copy_frames_to_buffer(to, self.hop, 0, &mut next);
        for channel in 0..usize::from(self.sample_specification.channel_count()) {
            let output = self.finished.channel_data_mut(channel);
            for ((sample, &next_sample), &amount) in
                output.iter_mut().zip(next.channel_data(channel)).zip(&self.fade_in)
            {
                *sample += (next_sample - *sample) * amount;
            }
        }
    }

    /// The place near `wanted` where the input is the most like it is at `continuation`.
    fn find_most_similar(&mut self, continuation: usize, wanted: usize) -> usize {
        let first = wanted.saturating_sub(self.search_radius);
        let furthest = wanted.saturating_add(self.search_radius).saturating_sub(first);
        let mut target = std::mem::take(&mut self.target);
        let mut candidates = std::mem::take(&mut self.candidates);
        self.mix_down(continuation, self.hop, &mut target);
        self.mix_down(first, furthest.saturating_add(self.hop), &mut candidates);

        let all = (0..=furthest).step_by(COARSE_STEP);
        let coarse = most_similar(&target, &candidates, all, COARSE_STEP);
        let nearby = coarse.saturating_sub(COARSE_STEP)..=coarse.saturating_add(COARSE_STEP).min(furthest);
        let best = most_similar(&target, &candidates, nearby, 1);

        self.target = target;
        self.candidates = candidates;
        first.saturating_add(best)
    }

    /// The sum of all channels, as the channels have to stay together.
    fn mix_down(&self, start: usize, frame_count: usize, mixed: &mut Vec<f32>) {
        let mut frames = AudioBuffer::new(self.sample_specification, frame_count);
        self.input.copy_frames_to_buffer(start, frame_count, 0, &mut frames);
        mixed.clear();
        mixed.extend_from_slice(frames.channel_data(0));
        for channel in 1..usize::from(self.sample_specification.channel_count()) {
            for (sum, sample) in mixed.iter_mut().zip(frames.channel_data(channel)) {
                *sum += sample;
            }
        }
    }

    /// Lets go of the input that no segment from here on can reach.
    fn drop_used_input(&mut self) {
        let earliest = (self.position.round() as usize).saturating_sub(self.search_radius);
        let unused = self
            .continuation
            .map_or(earliest, |continuation| continuation.min(earliest))
            .min(self.input.frame_count());
        self.input.drop_front(unused);
        self.position -= unused as f64;
        self.continuation = self
            .continuation
            .map(|continuation| continuation.saturating_sub(unused));
    }
}

/// The offset into `candidates` from which on they are the most like `target`, by their normalized cross-correlation.
/// Only one of every `step` frames counts.
fn most_similar(target: &[f32], candidates: &[f32], offsets: impl Iterator<Item = usize>, step: usize) -> usize {
    let mut best = (0, f32::NEG_INFINITY);
    for offset in offsets {
        let mut product = 0.0;
        let mut energy = 0.0;
        for (&wanted, &candidate) in target
            .iter()
            .step_by(step)
            .zip(candidates[offset..].iter().step_by(step))
        {
            product += wanted * candidate;
            energy += candidate * candidate;
        }
        // Silence is like nothing else, and the small number keeps it from being divided by.
        let similarity = product / (energy + 1e-9).sqrt();
        if similarity > best.1 {
            best = (offset, similarity);
        }
    }
    best.0
}

#[cfg(test)]
mod tests {
    use super::*;
    use libaudio_rust::channel_map::ChannelMap;

    const SAMPLE_RATE: u32 = 48_000;

    fn specification() -> SampleSpecification {
        SampleSpecification::new(SAMPLE_RATE, ChannelMap::stereo())
    }

    fn sine(frequency: f32, frame: usize) -> f32 {
        (frame as f32 * frequency * std::f32::consts::TAU / SAMPLE_RATE as f32).sin()
    }

    fn sound(frame_count: usize, sample: impl Fn(usize, usize) -> f32) -> [Vec<f32>; 2] {
        [0, 1].map(|channel| (0..frame_count).map(|frame| sample(channel, frame)).collect())
    }

    fn enqueue(algorithm: &mut WSOLAAlgorithm, input: &[Vec<f32>; 2]) {
        for (left, right) in input[0].chunks(480).zip(input[1].chunks(480)) {
            let mut block = AudioBlock::default();
            block.initialize_at_frame_index(specification(), 0, left.len());
            block.channel_data_mut(0).copy_from_slice(left);
            block.channel_data_mut(1).copy_from_slice(right);
            algorithm.enqueue_buffer(&block);
        }
    }

    /// All of the output for an input, taken out in blocks of some size.
    fn stretch(input: &[Vec<f32>; 2], playback_rate: f32, block_size: usize) -> [Vec<f32>; 2] {
        let mut algorithm = WSOLAAlgorithm::new(specification());
        enqueue(&mut algorithm, input);
        algorithm.mark_end_of_stream(playback_rate);
        let mut output = [Vec::new(), Vec::new()];
        loop {
            let mut block = AudioBlock::default();
            block.initialize_at_frame_index(specification(), 0, block_size);
            let count = algorithm.fill_buffer(&mut block, 0, block_size, playback_rate);
            for (channel, samples) in output.iter_mut().enumerate() {
                samples.extend_from_slice(&block.channel_data(channel)[..count]);
            }
            if count < block_size {
                return output;
            }
        }
    }

    /// How often a wave goes up through zero within the frames.
    fn count_periods(samples: &[f32]) -> usize {
        samples
            .windows(2)
            .filter(|pair| pair[0] < 0.0 && pair[1] >= 0.0)
            .count()
    }

    #[test]
    fn the_normal_speed_changes_nothing() {
        let input = sound(9600, |channel, frame| sine(440.0 + 100.0 * channel as f32, frame));
        let output = stretch(&input, 1.0, 1000);
        for channel in 0..2 {
            assert_eq!(output[channel][..9600], input[channel]);
        }
    }

    #[test]
    fn the_output_is_as_long_as_the_rate_says() {
        let input = sound(48_000, |_, frame| sine(300.0, frame));
        for playback_rate in [0.5, 0.75, 1.25, 1.5, 2.0, 3.0] {
            let length = stretch(&input, playback_rate, 480)[0].len() as f32;
            let expected = 48_000.0 / playback_rate;
            assert!(length >= expected, "{length} frames at {playback_rate}");
            assert!(
                length <= expected + 0.1 * SAMPLE_RATE as f32,
                "{length} frames at {playback_rate}"
            );
        }
    }

    #[test]
    fn the_pitch_stays() {
        for frequency in [110.0, 440.0, 1000.0] {
            let input = sound(48_000, |_, frame| sine(frequency, frame));
            for playback_rate in [0.5, 0.8, 1.25, 2.0] {
                let output = stretch(&input, playback_rate, 480);
                let frame_count = (40_000.0 / playback_rate) as usize;
                let periods = count_periods(&output[0][..frame_count]) as f32;
                let expected = frequency * frame_count as f32 / SAMPLE_RATE as f32;
                assert!(
                    (periods - expected).abs() <= expected * 0.02 + 1.0,
                    "{periods} periods rather than {expected} of {frequency} Hz at {playback_rate}"
                );
            }
        }
    }

    #[test]
    fn segments_of_a_steady_wave_do_not_cancel_each_other() {
        let input = sound(48_000, |_, frame| sine(440.0, frame));
        for playback_rate in [0.6, 1.3, 1.7] {
            let output = stretch(&input, playback_rate, 480);
            for period in output[0][..(40_000.0 / playback_rate) as usize].chunks_exact(480) {
                let loudest = period.iter().fold(0.0f32, |loudest, sample| loudest.max(sample.abs()));
                assert!(loudest > 0.95, "only {loudest} at {playback_rate}");
            }
        }
    }

    #[test]
    fn the_channels_stay_together() {
        let input = sound(24_000, |_, frame| sine(200.0, frame) * sine(3.0, frame));
        let output = stretch(&input, 1.4, 480);
        assert_eq!(output[0], output[1]);
    }

    #[test]
    fn the_size_of_the_blocks_makes_no_difference() {
        let input = sound(24_000, |channel, frame| sine(150.0 + 70.0 * channel as f32, frame));
        assert_eq!(stretch(&input, 1.5, 480), stretch(&input, 1.5, 97));
    }

    #[test]
    fn output_waits_for_input() {
        let mut algorithm = WSOLAAlgorithm::new(specification());
        let mut output = AudioBlock::default();
        output.initialize_at_frame_index(specification(), 0, 480);
        assert_eq!(algorithm.fill_buffer(&mut output, 0, 480, 1.5), 0);
        enqueue(&mut algorithm, &sound(100, |_, _| 0.5));
        assert_eq!(algorithm.fill_buffer(&mut output, 0, 480, 1.5), 0);
        enqueue(&mut algorithm, &sound(9600, |_, _| 0.5));
        assert_eq!(algorithm.fill_buffer(&mut output, 0, 480, 1.5), 480);
        algorithm.flush_buffers();
        assert_eq!(algorithm.fill_buffer(&mut output, 0, 480, 1.5), 0);
    }

    #[test]
    fn silence_stays_silent() {
        let output = stretch(&sound(24_000, |_, _| 0.0), 1.5, 480);
        assert!(output[0].iter().all(|sample| *sample == 0.0));
    }
}
