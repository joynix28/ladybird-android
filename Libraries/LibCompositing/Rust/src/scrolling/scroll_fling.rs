/*
 * Copyright (c) 2026-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The momentum of a touchpad flick: its velocity as the fingers lift, and how it decays.

// Velocities are in wheel delta units per second. Displacements are in wheel delta units.

use super::smooth_scroll_animation::{
    MAXIMUM_MOMENTUM_DURATION_IN_SECONDS, MOMENTUM_DISTANCE_SHARE_PER_FRAME, MOMENTUM_FRAME_DURATION_IN_SECONDS,
};
use super::{max, min};
use ak::math;
use ak::time::{Duration, MonotonicTime};
use libgfx_rust::FloatPoint;
use std::collections::VecDeque;

// Use only the most recent steps to find the velocity at the lift.
const VELOCITY_SAMPLING_WINDOW: Duration = Duration::from_milliseconds(100);

// If the fingers stop for longer than this before they lift, no fling starts.
const MAXIMUM_PAUSE_BEFORE_LIFT: Duration = Duration::from_milliseconds(100);

const MINIMUM_FLING_START_SPEED: f64 = 50.0;
const MINIMUM_FLING_SPEED: f64 = 20.0;
const MAXIMUM_FLING_SPEED: f64 = 20000.0;

// A finger on a screen throws the page itself, so that the page goes further and slows down more gently than after a
// flick on a touchpad. These are about what lists of Android do, whose users expect a page to move as they do.
const TOUCH_FLING_SPEED_THAT_LASTS_A_SECOND: f64 = 2200.0;
const TOUCH_FLING_DURATION_EXPONENT: f64 = 0.736;
const TOUCH_FLING_SPEED_EXPONENT: f64 = 1.36;

// A boost occurs only if the stopped fling was fast and a fast flick in the same direction starts soon after.
const MINIMUM_BOOSTED_FLING_SPEED: f64 = 350.0;
const MINIMUM_BOOSTING_FLICK_SPEED: f64 = 150.0;
const MAXIMUM_BOOST_DELAY: Duration = Duration::from_milliseconds(500);

#[derive(Default)]
pub struct ScrollVelocityTracker {
    steps: VecDeque<Step>,
}

struct Step {
    delta: FloatPoint,
    time: MonotonicTime,
}

/// Continues to scroll after a touchpad flick, for platforms that do not send momentum scroll events.
pub struct ScrollFling {
    initial_velocity: FloatPoint,
    initial_speed: f64,
    deceleration: Deceleration,
    started_at: MonotonicTime,
    last_step_elapsed_seconds: f64,
    last_step_distance: f64,
    finished: bool,
}

/// How a fling slows down.
#[derive(Clone, Copy)]
enum Deceleration {
    /// The speed decreases by the same fraction per frame as a momentum smooth scroll.
    /// MomentumFlingEstimator uses this decrease to find where the scroll stops.
    Touchpad,
    /// The speed is a power of the time that the fling has left.
    Touchscreen { duration_in_seconds: f64 },
}

impl Deceleration {
    fn of_speed(initial_speed: f64) -> Self {
        if cfg!(target_os = "android") {
            Self::of_speed_on_touchscreen(initial_speed)
        } else {
            Self::Touchpad
        }
    }

    fn of_speed_on_touchscreen(initial_speed: f64) -> Self {
        Self::Touchscreen {
            duration_in_seconds: math::pow(
                initial_speed / TOUCH_FLING_SPEED_THAT_LASTS_A_SECOND,
                TOUCH_FLING_DURATION_EXPONENT,
            ),
        }
    }

    /// The fraction of the initial speed that remains after the given time.
    fn speed_at(self, elapsed_seconds: f64) -> f64 {
        match self {
            Self::Touchpad => math::pow(
                MOMENTUM_DISTANCE_SHARE_PER_FRAME,
                elapsed_seconds / MOMENTUM_FRAME_DURATION_IN_SECONDS,
            ),
            Self::Touchscreen { duration_in_seconds } => math::pow(
                max(0.0, 1.0 - elapsed_seconds / duration_in_seconds),
                TOUCH_FLING_SPEED_EXPONENT,
            ),
        }
    }

    /// The distance after the given time, for an initial speed of one. This is the integral of the speed.
    fn distance_at(self, elapsed_seconds: f64) -> f64 {
        match self {
            Self::Touchpad => {
                let time_constant = MOMENTUM_FRAME_DURATION_IN_SECONDS / -math::log(MOMENTUM_DISTANCE_SHARE_PER_FRAME);
                time_constant * (1.0 - self.speed_at(elapsed_seconds))
            }
            Self::Touchscreen { duration_in_seconds } => {
                let time_left = max(0.0, 1.0 - elapsed_seconds / duration_in_seconds);
                let exponent = TOUCH_FLING_SPEED_EXPONENT + 1.0;
                duration_in_seconds / exponent * (1.0 - math::pow(time_left, exponent))
            }
        }
    }
}

/// If the user flicks again while a fling is fast, the new fling gets the velocity of the old fling added.
#[derive(Default)]
pub struct ScrollFlingBooster {
    interrupted_fling: Option<InterruptedFling>,
}

#[derive(Clone, Copy)]
struct InterruptedFling {
    velocity: FloatPoint,
    interrupted_at: MonotonicTime,
}

fn speed_of(velocity: FloatPoint) -> f64 {
    math::hypot(velocity.x as f64, velocity.y as f64)
}

fn with_speed_capped(velocity: FloatPoint) -> FloatPoint {
    let speed = speed_of(velocity);
    if speed <= MAXIMUM_FLING_SPEED {
        return velocity;
    }
    velocity.scaled((MAXIMUM_FLING_SPEED / speed) as f32)
}

impl ScrollVelocityTracker {
    pub fn add_step(&mut self, delta: FloatPoint, time: MonotonicTime) {
        if self.steps.len() == 20 {
            self.steps.pop_front();
        }
        self.steps.push_back(Step { delta, time });
    }

    /// Returns no value if the fingers stopped for too long before the lift.
    pub fn velocity_at_lift(&self, lift_time: MonotonicTime) -> Option<FloatPoint> {
        let last_step_time = self.steps.back()?.time;
        if lift_time - last_step_time > MAXIMUM_PAUSE_BEFORE_LIFT {
            return None;
        }

        // Steps from before the window are not used. After a pause, they would make the velocity much too low.
        let mut first_index = self.steps.len() - 1;
        while first_index > 0 && last_step_time - self.steps[first_index - 1].time <= VELOCITY_SAMPLING_WINDOW {
            first_index -= 1;
        }
        let point_count = self.steps.len() - first_index;
        if point_count < 2 {
            return None;
        }

        // Fit a least-squares line to the total displacement over time. Thus, one late or early step has less effect on
        // the velocity.
        // Times are relative to the last step to keep the sums small.
        let (mut sum_t, mut sum_tt, mut sum_x, mut sum_y, mut sum_tx, mut sum_ty, mut x, mut y) =
            (0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        for step in self.steps.iter().skip(first_index) {
            x += step.delta.x as f64;
            y += step.delta.y as f64;
            let t = (step.time - last_step_time).to_seconds_f64();
            sum_t += t;
            sum_tt += t * t;
            sum_x += x;
            sum_y += y;
            sum_tx += t * x;
            sum_ty += t * y;
        }
        let n = point_count as f64;
        let determinant = n * sum_tt - sum_t * sum_t;
        // If all steps have the same time, there is no velocity.
        if determinant <= 0.0 {
            return None;
        }
        Some(FloatPoint {
            x: ((n * sum_tx - sum_t * sum_x) / determinant) as f32,
            y: ((n * sum_ty - sum_t * sum_y) / determinant) as f32,
        })
    }

    pub fn reset(&mut self) {
        self.steps.clear();
    }
}

impl ScrollFling {
    pub fn start(velocity: FloatPoint, now: MonotonicTime) -> Option<Self> {
        if speed_of(velocity) < MINIMUM_FLING_START_SPEED {
            return None;
        }
        let initial_velocity = with_speed_capped(velocity);
        let initial_speed = speed_of(initial_velocity);
        Some(Self {
            initial_velocity,
            initial_speed,
            deceleration: Deceleration::of_speed(initial_speed),
            started_at: now,
            last_step_elapsed_seconds: 0.0,
            last_step_distance: 0.0,
            finished: false,
        })
    }

    pub fn velocity_at(&self, time: MonotonicTime) -> FloatPoint {
        if self.finished {
            return FloatPoint::default();
        }
        let elapsed_seconds = max(0.0, (time - self.started_at).to_seconds_f64());
        self.initial_velocity
            .scaled(self.deceleration.speed_at(elapsed_seconds) as f32)
    }

    /// Returns the displacement since the previous step, or no value after the fling stops.
    pub fn step(&mut self, now: MonotonicTime) -> Option<FloatPoint> {
        if self.finished {
            return None;
        }
        let elapsed_seconds = min(
            (now - self.started_at).to_seconds_f64(),
            MAXIMUM_MOMENTUM_DURATION_IN_SECONDS,
        );
        if elapsed_seconds <= self.last_step_elapsed_seconds {
            return Some(FloatPoint::default());
        }

        let distance = self.deceleration.distance_at(elapsed_seconds);
        let displacement = self
            .initial_velocity
            .scaled((distance - self.last_step_distance) as f32);
        self.last_step_elapsed_seconds = elapsed_seconds;
        self.last_step_distance = distance;
        if self.initial_speed * self.deceleration.speed_at(elapsed_seconds) < MINIMUM_FLING_SPEED
            || elapsed_seconds >= MAXIMUM_MOMENTUM_DURATION_IN_SECONDS
        {
            self.finished = true;
        }
        Some(displacement)
    }
}

impl ScrollFlingBooster {
    pub fn fling_was_interrupted(&mut self, velocity: FloatPoint, now: MonotonicTime) {
        if speed_of(velocity) < MINIMUM_BOOSTED_FLING_SPEED {
            self.interrupted_fling = None;
            return;
        }
        self.interrupted_fling = Some(InterruptedFling {
            velocity,
            interrupted_at: now,
        });
    }

    pub fn boosted_velocity(&mut self, velocity: FloatPoint, now: MonotonicTime) -> FloatPoint {
        let Some(interrupted_fling) = self.interrupted_fling.take() else {
            return velocity;
        };
        if now - interrupted_fling.interrupted_at > MAXIMUM_BOOST_DELAY {
            return velocity;
        }
        if speed_of(velocity) < MINIMUM_BOOSTING_FLICK_SPEED {
            return velocity;
        }
        let direction_agreement = velocity.x * interrupted_fling.velocity.x + velocity.y * interrupted_fling.velocity.y;
        if direction_agreement <= 0.0 {
            return velocity;
        }
        with_speed_capped(velocity + interrupted_fling.velocity)
    }

    pub fn reset(&mut self) {
        self.interrupted_fling = None;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_page_thrown_on_a_touchscreen_goes_further_the_faster_it_was() {
        let distance_and_duration = |speed: f64| {
            let deceleration = Deceleration::of_speed_on_touchscreen(speed);
            let Deceleration::Touchscreen { duration_in_seconds } = deceleration else {
                unreachable!();
            };
            (
                speed * deceleration.distance_at(duration_in_seconds),
                duration_in_seconds,
            )
        };
        let (slow_distance, slow_duration) = distance_and_duration(1000.0);
        let (fast_distance, fast_duration) = distance_and_duration(4000.0);
        assert!((200.0..300.0).contains(&slow_distance));
        assert!((2400.0..2800.0).contains(&fast_distance));
        assert!((0.5..0.6).contains(&slow_duration));
        assert!((1.5..1.6).contains(&fast_duration));
    }

    #[test]
    fn the_distance_is_the_integral_of_the_speed() {
        for deceleration in [
            Deceleration::Touchpad,
            Deceleration::of_speed_on_touchscreen(1500.0),
            Deceleration::of_speed_on_touchscreen(8000.0),
        ] {
            let step = 0.0001;
            let mut distance = 0.0;
            for index in 0..30000 {
                let time = f64::from(index) * step;
                distance += deceleration.speed_at(time + step / 2.0) * step;
                assert!((distance - deceleration.distance_at(time + step)).abs() < 0.0001);
            }
        }
    }

    #[test]
    fn a_page_rests_once_the_time_of_its_fling_is_over() {
        let deceleration = Deceleration::of_speed_on_touchscreen(3000.0);
        assert_eq!(deceleration.speed_at(0.0), 1.0);
        assert_eq!(deceleration.speed_at(60.0), 0.0);
        assert_eq!(deceleration.distance_at(60.0), deceleration.distance_at(70.0));
    }
}
