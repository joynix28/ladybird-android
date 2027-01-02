/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The part of libmediandk that the decoders here use, https://developer.android.com/ndk/reference/group/media

use crate::rust_panic::abort_on_panic;
use core::ffi::{CStr, c_char, c_int, c_void};
use core::ptr::NonNull;
use libmedia_rust::decoder_error::{DecoderError, DecoderErrorCategory, DecoderErrorOr};
use std::ffi::CString;
use std::sync::{Arc, OnceLock};
use std::time::Duration;

#[repr(C)]
struct AMediaCodec {
    _opaque: [u8; 0],
}

#[repr(C)]
struct AMediaFormat {
    _opaque: [u8; 0],
}

#[repr(C)]
struct AMediaCrypto {
    _opaque: [u8; 0],
}

#[repr(C)]
struct AMediaCodecCryptoInfo {
    _opaque: [u8; 0],
}

#[repr(C)]
#[derive(Clone, Copy, Debug, Default)]
pub struct BufferInfo {
    pub offset: i32,
    pub size: i32,
    pub presentation_time_us: i64,
    pub flags: u32,
}

#[repr(C)]
struct CryptoPattern {
    encrypt_blocks: i32,
    skip_blocks: i32,
}

#[repr(C)]
#[derive(Clone, Copy)]
struct AsyncCallbacks {
    on_input_available: unsafe extern "C" fn(*mut AMediaCodec, *mut c_void, i32),
    on_output_available: unsafe extern "C" fn(*mut AMediaCodec, *mut c_void, i32, *mut BufferInfo),
    on_format_changed: unsafe extern "C" fn(*mut AMediaCodec, *mut c_void, *mut AMediaFormat),
    on_error: unsafe extern "C" fn(*mut AMediaCodec, *mut c_void, i32, i32, *const c_char),
}

pub const BUFFER_FLAG_KEY_FRAME: u32 = 1;
pub const BUFFER_FLAG_END_OF_STREAM: u32 = 4;

const MEDIA_OK: i32 = 0;
const INFO_TRY_AGAIN_LATER: isize = -1;
const INFO_OUTPUT_FORMAT_CHANGED: isize = -2;
const INFO_OUTPUT_BUFFERS_CHANGED: isize = -3;

// Loads the library when it is first needed, which it is in few of the processes that have this code.
macro_rules! media_library {
    ($(fn $name:ident($($argument:ident: $type:ty),* $(,)?) $(-> $result:ty)?;)*) => {
        #[allow(non_snake_case)]
        struct MediaLibrary {
            $($name: unsafe extern "C" fn($($type),*) $(-> $result)?,)*
        }

        impl MediaLibrary {
            fn load() -> Option<Self> {
                // SAFETY: The library is one of the system, whose functions have the types that its headers give them. It
                //         is never closed.
                unsafe {
                    let library = libc::dlopen(c"libmediandk.so".as_ptr(), libc::RTLD_NOW | libc::RTLD_LOCAL);
                    if library.is_null() {
                        return None;
                    }
                    Some(Self {
                        $($name: {
                            let function = libc::dlsym(library, concat!(stringify!($name), "\0").as_ptr().cast());
                            if function.is_null() {
                                return None;
                            }
                            core::mem::transmute::<*mut c_void, unsafe extern "C" fn($($type),*) $(-> $result)?>(
                                function,
                            )
                        },)*
                    })
                }
            }
        }

        $(
            #[allow(non_snake_case)]
            unsafe fn $name($($argument: $type),*) $(-> $result)? {
                let library = media_library().expect("The library is loaded before anything is made with it");
                // SAFETY: The caller keeps to what the library asks for.
                unsafe { (library.$name)($($argument),*) }
            }
        )*
    };
}

fn media_library() -> Option<&'static MediaLibrary> {
    static LIBRARY: OnceLock<Option<MediaLibrary>> = OnceLock::new();
    LIBRARY.get_or_init(MediaLibrary::load).as_ref()
}

fn check_media_library() -> DecoderErrorOr<()> {
    if media_library().is_some() {
        return Ok(());
    }
    Err(DecoderError::with_description(
        DecoderErrorCategory::NotImplemented,
        "The system has no media library",
    ))
}

media_library! {
    fn AMediaFormat_new() -> *mut AMediaFormat;
    fn AMediaFormat_delete(format: *mut AMediaFormat) -> i32;
    fn AMediaFormat_setInt32(format: *mut AMediaFormat, name: *const c_char, value: i32);
    fn AMediaFormat_setString(format: *mut AMediaFormat, name: *const c_char, value: *const c_char);
    fn AMediaFormat_setBuffer(format: *mut AMediaFormat, name: *const c_char, data: *const c_void, size: usize);
    fn AMediaFormat_getInt32(format: *mut AMediaFormat, name: *const c_char, out: *mut i32) -> bool;
    fn AMediaFormat_getBuffer(
        format: *mut AMediaFormat,
        name: *const c_char,
        data: *mut *mut c_void,
        size: *mut usize,
    ) -> bool;
    fn AMediaFormat_getRect(
        format: *mut AMediaFormat,
        name: *const c_char,
        left: *mut i32,
        top: *mut i32,
        right: *mut i32,
        bottom: *mut i32,
    ) -> bool;

    fn AMediaCodec_createDecoderByType(mime_type: *const c_char) -> *mut AMediaCodec;
    fn AMediaCodec_delete(codec: *mut AMediaCodec) -> i32;
    fn AMediaCodec_setAsyncNotifyCallback(
        codec: *mut AMediaCodec,
        callbacks: AsyncCallbacks,
        context: *mut c_void,
    ) -> i32;
    fn AMediaCodec_configure(
        codec: *mut AMediaCodec,
        format: *const AMediaFormat,
        surface: *mut c_void,
        crypto: *mut AMediaCrypto,
        flags: u32,
    ) -> i32;
    fn AMediaCodec_start(codec: *mut AMediaCodec) -> i32;
    fn AMediaCodec_stop(codec: *mut AMediaCodec) -> i32;
    fn AMediaCodec_flush(codec: *mut AMediaCodec) -> i32;
    fn AMediaCodec_getInputBuffer(codec: *mut AMediaCodec, index: usize, size: *mut usize) -> *mut u8;
    fn AMediaCodec_getOutputBuffer(codec: *mut AMediaCodec, index: usize, size: *mut usize) -> *mut u8;
    fn AMediaCodec_dequeueInputBuffer(codec: *mut AMediaCodec, timeout_us: i64) -> isize;
    fn AMediaCodec_queueInputBuffer(
        codec: *mut AMediaCodec,
        index: usize,
        offset: libc::off_t,
        size: usize,
        time: u64,
        flags: u32,
    ) -> i32;
    fn AMediaCodec_queueSecureInputBuffer(
        codec: *mut AMediaCodec,
        index: usize,
        offset: libc::off_t,
        info: *mut AMediaCodecCryptoInfo,
        time: u64,
        flags: u32,
    ) -> i32;
    fn AMediaCodec_dequeueOutputBuffer(codec: *mut AMediaCodec, info: *mut BufferInfo, timeout_us: i64) -> isize;
    fn AMediaCodec_getBufferFormat(codec: *mut AMediaCodec, index: usize) -> *mut AMediaFormat;
    fn AMediaCodec_releaseOutputBuffer(codec: *mut AMediaCodec, index: usize, render: bool) -> i32;
    fn AMediaCodec_getName(codec: *mut AMediaCodec, name: *mut *mut c_char) -> i32;
    fn AMediaCodec_releaseName(codec: *mut AMediaCodec, name: *mut c_char);

    fn AMediaCodecCryptoInfo_new(
        subsample_count: c_int,
        key: *const u8,
        initialization_vector: *const u8,
        mode: c_int,
        clear_bytes: *const usize,
        encrypted_bytes: *const usize,
    ) -> *mut AMediaCodecCryptoInfo;
    fn AMediaCodecCryptoInfo_delete(info: *mut AMediaCodecCryptoInfo) -> i32;
    fn AMediaCodecCryptoInfo_setPattern(info: *mut AMediaCodecCryptoInfo, pattern: *const CryptoPattern);

    fn AMediaCrypto_new(uuid: *const u8, initialization_data: *const c_void, size: usize) -> *mut AMediaCrypto;
    fn AMediaCrypto_delete(crypto: *mut AMediaCrypto);
}

fn check(status: i32, what: &'static str) -> DecoderErrorOr<()> {
    if status == MEDIA_OK {
        return Ok(());
    }
    Err(DecoderError::format(
        DecoderErrorCategory::Unknown,
        format_args!("The decoder of the system failed to {what} ({status})"),
    ))
}

pub struct Format(NonNull<AMediaFormat>);

// SAFETY: A format is plain data, which only its owner reaches.
unsafe impl Send for Format {}

impl Format {
    pub fn new() -> DecoderErrorOr<Self> {
        check_media_library()?;
        // SAFETY: This only allocates.
        let format = unsafe { AMediaFormat_new() };
        NonNull::new(format).map(Self).ok_or_else(|| {
            DecoderError::with_description(DecoderErrorCategory::Memory, "Could not allocate a media format")
        })
    }

    pub fn set_integer(&mut self, name: &CStr, value: i32) {
        // SAFETY: The format is live, and the name is copied.
        unsafe { AMediaFormat_setInt32(self.0.as_ptr(), name.as_ptr(), value) };
    }

    pub fn set_string(&mut self, name: &CStr, value: &CStr) {
        // SAFETY: The format is live, and both strings are copied.
        unsafe { AMediaFormat_setString(self.0.as_ptr(), name.as_ptr(), value.as_ptr()) };
    }

    pub fn set_bytes(&mut self, name: &CStr, value: &[u8]) {
        // SAFETY: The format is live, and the bytes are copied.
        unsafe { AMediaFormat_setBuffer(self.0.as_ptr(), name.as_ptr(), value.as_ptr().cast(), value.len()) };
    }

    pub fn integer(&self, name: &CStr) -> Option<i32> {
        let mut value = 0;
        // SAFETY: The format is live, and the value is written only if there is one.
        unsafe { AMediaFormat_getInt32(self.0.as_ptr(), name.as_ptr(), &raw mut value) }.then_some(value)
    }

    pub fn bytes(&self, name: &CStr) -> Option<Vec<u8>> {
        let mut data = core::ptr::null_mut();
        let mut size = 0;
        // SAFETY: The format is live, and keeps the bytes until it is changed.
        unsafe {
            if !AMediaFormat_getBuffer(self.0.as_ptr(), name.as_ptr(), &raw mut data, &raw mut size) || data.is_null() {
                return None;
            }
            Some(ak::slice_from_raw_parts(data.cast::<u8>(), size).to_vec())
        }
    }

    // The left, top, right and bottom edges. The last column and the last row are within.
    pub fn rectangle(&self, name: &CStr) -> Option<[i32; 4]> {
        let [mut left, mut top, mut right, mut bottom] = [0; 4];
        // SAFETY: The format is live, and the edges are written only if there is a rectangle.
        unsafe {
            AMediaFormat_getRect(
                self.0.as_ptr(),
                name.as_ptr(),
                &raw mut left,
                &raw mut top,
                &raw mut right,
                &raw mut bottom,
            )
        }
        .then_some([left, top, right, bottom])
    }
}

impl Drop for Format {
    fn drop(&mut self) {
        // SAFETY: Nothing else refers to the format.
        unsafe { AMediaFormat_delete(self.0.as_ptr()) };
    }
}

// The session of a key system whose keys a decoder uses.
pub struct Crypto(NonNull<AMediaCrypto>);

// SAFETY: The object may be used from any thread, one at a time.
unsafe impl Send for Crypto {}

impl Crypto {
    pub fn new(key_system: &[u8; 16], session_id: &[u8]) -> DecoderErrorOr<Self> {
        check_media_library()?;
        // SAFETY: Both are only read during the call.
        let crypto = unsafe { AMediaCrypto_new(key_system.as_ptr(), session_id.as_ptr().cast(), session_id.len()) };
        NonNull::new(crypto).map(Self).ok_or_else(|| {
            DecoderError::with_description(
                DecoderErrorCategory::Invalid,
                "The key system does not let a decoder use the session",
            )
        })
    }
}

impl Drop for Crypto {
    fn drop(&mut self) {
        // SAFETY: The decoder that used it is gone, see Codec::configure().
        unsafe { AMediaCrypto_delete(self.0.as_ptr()) };
    }
}

// How one frame is encrypted.
pub struct CryptoInfo(NonNull<AMediaCodecCryptoInfo>);

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum CryptoMode {
    Counter = 1,
    BlockChaining = 3,
}

impl CryptoInfo {
    pub fn new(
        key_id: &[u8; 16],
        initialization_vector: &[u8; 16],
        mode: CryptoMode,
        pattern: (u8, u8),
        clear_sizes: &[usize],
        encrypted_sizes: &[usize],
    ) -> DecoderErrorOr<Self> {
        assert!(clear_sizes.len() == encrypted_sizes.len());
        check_media_library()?;
        let out_of_memory =
            || DecoderError::with_description(DecoderErrorCategory::Memory, "Could not describe an encrypted frame");
        let count = c_int::try_from(clear_sizes.len()).map_err(|_| out_of_memory())?;
        // SAFETY: Everything is copied during the calls.
        unsafe {
            let info = NonNull::new(AMediaCodecCryptoInfo_new(
                count,
                key_id.as_ptr(),
                initialization_vector.as_ptr(),
                mode as c_int,
                clear_sizes.as_ptr(),
                encrypted_sizes.as_ptr(),
            ))
            .ok_or_else(out_of_memory)?;
            let pattern = CryptoPattern {
                encrypt_blocks: i32::from(pattern.0),
                skip_blocks: i32::from(pattern.1),
            };
            AMediaCodecCryptoInfo_setPattern(info.as_ptr(), &raw const pattern);
            Ok(Self(info))
        }
    }
}

impl Drop for CryptoInfo {
    fn drop(&mut self) {
        // SAFETY: Nothing else refers to it.
        unsafe { AMediaCodecCryptoInfo_delete(self.0.as_ptr()) };
    }
}

pub enum Output {
    Buffer(usize, BufferInfo),
    FormatChanged,
    NotYet,
}

fn microseconds(timeout: Duration) -> i64 {
    i64::try_from(timeout.as_micros()).unwrap_or(i64::MAX)
}

// What a codec tells, on a thread of its own, that was started with someone to tell it to. What it told before a flush may
// still arrive after the flush.
pub trait CodecEvents: Send + Sync {
    fn input_buffer_is_free(&self, index: usize);
    fn output_buffer_is_filled(&self, index: usize, info: BufferInfo);
    fn codec_failed(&self, error: DecoderError);
}

// The context has to be the one that Codec::start() gives the codec.
unsafe fn tell(context: *mut c_void, what: impl FnOnce(&dyn CodecEvents)) {
    abort_on_panic(|| {
        // SAFETY: The codec calls back with the context that it was given, which outlives its thread.
        what(unsafe { &**context.cast::<Arc<dyn CodecEvents>>() });
    });
}

unsafe extern "C" fn on_input_available(_: *mut AMediaCodec, context: *mut c_void, index: i32) {
    if let Ok(index) = usize::try_from(index) {
        // SAFETY: The codec calls back with the context that it was given.
        unsafe { tell(context, |events| events.input_buffer_is_free(index)) };
    }
}

unsafe extern "C" fn on_output_available(_: *mut AMediaCodec, context: *mut c_void, index: i32, info: *mut BufferInfo) {
    if let Ok(index) = usize::try_from(index)
        && !info.is_null()
    {
        // SAFETY: The information is live during the call, and the context is the one that the codec was given.
        unsafe { tell(context, |events| events.output_buffer_is_filled(index, *info)) };
    }
}

// Each buffer has its own format, which is looked at with the buffer.
unsafe extern "C" fn on_format_changed(_: *mut AMediaCodec, _: *mut c_void, _: *mut AMediaFormat) {}

unsafe extern "C" fn on_error(
    _: *mut AMediaCodec,
    context: *mut c_void,
    status: i32,
    action_code: i32,
    detail: *const c_char,
) {
    let detail = if detail.is_null() {
        String::new()
    } else {
        // SAFETY: The detail is a string that is live during the call.
        unsafe { CStr::from_ptr(detail) }.to_string_lossy().into_owned()
    };
    let error = DecoderError::format(
        DecoderErrorCategory::Unknown,
        format_args!("The decoder of the system failed ({status}, {action_code}, {detail})"),
    );
    // SAFETY: The codec calls back with the context that it was given.
    unsafe { tell(context, |events| events.codec_failed(error)) };
}

// A decoder, which its owner uses from one thread at a time.
pub struct Codec {
    codec: NonNull<AMediaCodec>,
    // NB: The decoder goes before these, as it uses them until then.
    crypto: Option<Crypto>,
    events: Option<Box<Arc<dyn CodecEvents>>>,
    name: String,
}

// SAFETY: A decoder does its work on threads of its own, and may be told what to do from any.
unsafe impl Send for Codec {}

impl Codec {
    pub fn for_mime_type(mime_type: &str) -> DecoderErrorOr<Self> {
        check_media_library()?;
        let no_decoder = || {
            DecoderError::format(
                DecoderErrorCategory::NotImplemented,
                format_args!("The system has no decoder for {mime_type}"),
            )
        };
        let mime_type = CString::new(mime_type).map_err(|_| no_decoder())?;
        // SAFETY: The string is only read during the call.
        let codec = unsafe { AMediaCodec_createDecoderByType(mime_type.as_ptr()) };
        let codec = NonNull::new(codec).ok_or_else(no_decoder)?;
        let mut name = core::ptr::null_mut();
        // SAFETY: The codec is live, and gives the name until it is released.
        let name = unsafe {
            if AMediaCodec_getName(codec.as_ptr(), &raw mut name) == MEDIA_OK && !name.is_null() {
                let copy = CStr::from_ptr(name).to_string_lossy().into_owned();
                AMediaCodec_releaseName(codec.as_ptr(), name);
                copy
            } else {
                String::new()
            }
        };
        Ok(Self {
            codec,
            crypto: None,
            events: None,
            name,
        })
    }

    pub fn name(&self) -> &str {
        &self.name
    }

    // Whether the chip decodes, rather than a program.
    pub fn is_hardware(&self) -> bool {
        !self.name.starts_with("c2.android.") && !self.name.starts_with("OMX.google.") && !self.name.is_empty()
    }

    // Starts a codec that was not started yet. Given someone to tell, it tells them which buffers are theirs. Otherwise,
    // they are asked for with take_input_buffer() and take_output().
    pub fn start(
        &mut self,
        format: &Format,
        crypto: Option<Crypto>,
        events: Option<Arc<dyn CodecEvents>>,
    ) -> DecoderErrorOr<()> {
        let raw_crypto = crypto
            .as_ref()
            .map_or(core::ptr::null_mut(), |crypto| crypto.0.as_ptr());
        // SAFETY: The format and the keys are live. This holds on to the keys and the context until the codec is gone.
        unsafe {
            if let Some(events) = events {
                let context: *mut Arc<dyn CodecEvents> = &raw mut **self.events.insert(Box::new(events));
                let callbacks = AsyncCallbacks {
                    on_input_available,
                    on_output_available,
                    on_format_changed,
                    on_error,
                };
                check(
                    AMediaCodec_setAsyncNotifyCallback(self.codec.as_ptr(), callbacks, context.cast()),
                    "tell of its buffers",
                )?;
            }
            check(
                AMediaCodec_configure(
                    self.codec.as_ptr(),
                    format.0.as_ptr(),
                    core::ptr::null_mut(),
                    raw_crypto,
                    0,
                ),
                "take the format",
            )?;
            self.crypto = crypto;
            check(AMediaCodec_start(self.codec.as_ptr()), "start")
        }
    }

    // All buffers go back to the codec. One that tells of its buffers does not until it is resumed.
    pub fn flush(&mut self) -> DecoderErrorOr<()> {
        // SAFETY: The codec is live, and nothing here refers to a buffer between calls.
        check(unsafe { AMediaCodec_flush(self.codec.as_ptr()) }, "flush")
    }

    pub fn resume(&mut self) -> DecoderErrorOr<()> {
        // SAFETY: The codec is live.
        check(unsafe { AMediaCodec_start(self.codec.as_ptr()) }, "resume")
    }

    // The buffer that the next frame goes into, if there is one by then.
    pub fn take_input_buffer(&mut self, timeout: Duration) -> DecoderErrorOr<Option<usize>> {
        // SAFETY: The codec is live.
        let index = unsafe { AMediaCodec_dequeueInputBuffer(self.codec.as_ptr(), microseconds(timeout)) };
        match usize::try_from(index) {
            Ok(index) => Ok(Some(index)),
            Err(_) if index == INFO_TRY_AGAIN_LATER => Ok(None),
            Err(_) => Err(DecoderError::format(
                DecoderErrorCategory::Unknown,
                format_args!("The decoder of the system takes no more input ({index})"),
            )),
        }
    }

    // Gives the codec a frame, or the end of the stream, in one of its buffers. Returns whether the buffer was ours to
    // give, which one that the codec told of before a flush is not.
    pub fn queue_input(
        &mut self,
        index: usize,
        data: &[u8],
        crypto_info: Option<&CryptoInfo>,
        presentation_time_us: i64,
        flags: u32,
    ) -> DecoderErrorOr<bool> {
        let time = presentation_time_us.cast_unsigned();
        // SAFETY: The codec is live, and the buffer is ours until it is queued. It is checked to have room for the data.
        unsafe {
            let mut capacity = 0;
            let buffer = AMediaCodec_getInputBuffer(self.codec.as_ptr(), index, &raw mut capacity);
            if buffer.is_null() {
                return Ok(false);
            }
            if capacity < data.len() {
                return Err(DecoderError::format(
                    DecoderErrorCategory::NotImplemented,
                    format_args!(
                        "A frame of {} bytes is too large for the decoder of the system, which takes {capacity}",
                        data.len()
                    ),
                ));
            }
            core::ptr::copy_nonoverlapping(data.as_ptr(), buffer, data.len());
            let status = match crypto_info {
                Some(info) => {
                    AMediaCodec_queueSecureInputBuffer(self.codec.as_ptr(), index, 0, info.0.as_ptr(), time, flags)
                }
                None => AMediaCodec_queueInputBuffer(self.codec.as_ptr(), index, 0, data.len(), time, flags),
            };
            check(status, "take a frame").map(|()| true)
        }
    }

    pub fn take_output(&mut self, timeout: Duration) -> DecoderErrorOr<Output> {
        let mut info = BufferInfo::default();
        // SAFETY: The codec is live.
        let index =
            unsafe { AMediaCodec_dequeueOutputBuffer(self.codec.as_ptr(), &raw mut info, microseconds(timeout)) };
        match usize::try_from(index) {
            Ok(index) => Ok(Output::Buffer(index, info)),
            Err(_) => match index {
                INFO_TRY_AGAIN_LATER => Ok(Output::NotYet),
                INFO_OUTPUT_FORMAT_CHANGED | INFO_OUTPUT_BUFFERS_CHANGED => Ok(Output::FormatChanged),
                _ => Err(DecoderError::format(
                    DecoderErrorCategory::Unknown,
                    format_args!("The decoder of the system failed ({index})"),
                )),
            },
        }
    }

    // Hands the bytes of an output buffer to the reader with their format. They start where the output does. Nothing is
    // read if the buffer is not ours, which one that the codec told of before a flush is not.
    pub fn with_output_buffer<R>(
        &mut self,
        index: usize,
        info: &BufferInfo,
        reader: impl FnOnce(&Format, &[u8]) -> DecoderErrorOr<R>,
    ) -> DecoderErrorOr<Option<R>> {
        let mut capacity = 0;
        // SAFETY: The codec is live, and the buffer is ours until it is released, which takes `&mut self`. The format is a
        //         new one of ours.
        let (format, bytes) = unsafe {
            let buffer = AMediaCodec_getOutputBuffer(self.codec.as_ptr(), index, &raw mut capacity);
            if buffer.is_null() {
                return Ok(None);
            }
            let Some(format) = NonNull::new(AMediaCodec_getBufferFormat(self.codec.as_ptr(), index)) else {
                return Ok(None);
            };
            // NB: The offset of the output is part of the pointer already, but the capacity is that of the whole buffer.
            let offset = usize::try_from(info.offset).unwrap_or(0);
            (
                Format(format),
                ak::slice_from_raw_parts(buffer.cast_const(), capacity.saturating_sub(offset)),
            )
        };
        reader(&format, bytes).map(Some)
    }

    pub fn release_output_buffer(&mut self, index: usize) {
        // SAFETY: The codec is live.
        unsafe { AMediaCodec_releaseOutputBuffer(self.codec.as_ptr(), index, false) };
    }
}

impl Drop for Codec {
    fn drop(&mut self) {
        // SAFETY: Nothing refers to the codec anymore. This waits for the thread that tells of its buffers, and what the
        //         codec used goes after it.
        unsafe {
            AMediaCodec_stop(self.codec.as_ptr());
            AMediaCodec_delete(self.codec.as_ptr());
        }
        self.crypto = None;
        self.events = None;
    }
}
