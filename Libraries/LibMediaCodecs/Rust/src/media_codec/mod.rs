/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The decoders of Android, which are those of the chip for most codecs. They also decode protected media, whose keys
//! only they get from the key systems.

mod annex_b;
#[cfg(target_os = "android")]
mod crypto;
#[cfg(target_os = "android")]
pub mod media_codec_audio_decoder;
#[cfg(target_os = "android")]
pub mod media_codec_video_decoder;
#[cfg(target_os = "android")]
mod ndk;
mod output_picture;
mod stream_format;

// The application can have all video that is not protected decoded in software, where the chip of a phone gets it wrong.
#[cfg(target_os = "android")]
fn is_software_preferred_for_clear_video() -> bool {
    static IS_SOFTWARE_PREFERRED: std::sync::LazyLock<bool> =
        std::sync::LazyLock::new(|| std::env::var_os("BROWSER_SOFTWARE_VIDEO").is_some_and(|value| value == "1"));
    *IS_SOFTWARE_PREFERRED
}
