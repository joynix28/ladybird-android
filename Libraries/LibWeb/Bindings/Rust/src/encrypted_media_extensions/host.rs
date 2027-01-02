/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The application holds the key systems of the platform, and the keys never come here. What a page asks of a key system
//! goes to the application as a JSON object, and its answer comes back as another.
//!
//! An application without key systems answers nothing, which every request here takes for a refusal.

use core::ffi::c_void;
use core::ptr::NonNull;

use ak::base64::{self, Alphabet, LastChunkHandling};
use ak::{Utf16String, Utf16View};
use libjs_rust::api::{EmbedderClass, EmbedderValue, Gc, Realm, Trace, Vm};
use serde_json::{Value as Json, json};

use super::media_key_session::MediaKeySession;
use super::media_key_system_access::{AccessRequest, MediaKeySystemAccess};
use super::media_keys::MediaKeys;
use crate::bindings::Exception;
use crate::bindings::cpp_cell::vm_of_cell;
use crate::bindings::global_object::window_from_global_object;
use crate::bindings::interface::{Ref, with_temporary_execution_context_and_callbacks};
use crate::bindings::world::StoredPromise;

/// What goes on once the application has answered.
#[derive(Clone, Trace)]
pub(crate) enum Continuation {
    Access(AccessRequest),
    CreateMediaKeys(StoredPromise, Ref<MediaKeySystemAccess>),
    SetServerCertificate(StoredPromise),
    GetStatusForPolicy(StoredPromise),
    GenerateRequest(StoredPromise, Ref<MediaKeySession>),
    Update(StoredPromise, Ref<MediaKeySession>),
    Close(StoredPromise, Ref<MediaKeySession>),
    Remove(StoredPromise, Ref<MediaKeySession>),
    // The application answers once it has events for these media keys, or after a while.
    Events(Ref<MediaKeys>),
}

static CONTINUATION_CLASS: EmbedderClass<Continuation> = EmbedderClass::new("EncryptedMediaContinuation");

impl EmbedderValue for Continuation {
    const CLASS: &'static EmbedderClass<Self> = &CONTINUATION_CLASS;
}

unsafe extern "C" {
    /// Has LibWeb/EncryptedMediaExtensions/Host.cpp send the request, and call the steps with the cell and the answer
    /// later. The cell lives until then.
    fn encrypted_media_ask_application(
        window: *mut c_void,
        request: ak::Span<'_, u8>,
        cell: *mut c_void,
        steps: unsafe extern "C" fn(*mut c_void, ak::Span<'_, u8>),
    );
}

/// The answer of the application, or its refusal.
pub(crate) type Answer = Result<Json, Exception>;

/// Asks the application for something on behalf of the page whose realm it is.
pub(crate) fn ask(vm: &Vm, realm: Gc<Realm>, request: &Json, continuation: Continuation) {
    let Some(window) = window_from_global_object(realm.global_object()) else {
        return;
    };
    let cell = CONTINUATION_CLASS.allocate(vm, |_| continuation);
    let request = request.to_string();
    // SAFETY: The window and the cell are live.
    unsafe {
        encrypted_media_ask_application(
            window.as_ptr(),
            ak::Span::new(request.as_bytes()),
            cell.as_non_null().as_ptr().cast(),
            application_answered,
        );
    }
}

fn refusal(answer: &Json) -> Exception {
    let message = answer["message"].as_str().unwrap_or("The key system refused this");
    // NB: The names of the exceptions come from here, whatever the application says.
    match answer["error"].as_str() {
        Some("TypeError") => Exception::type_error(message),
        Some("NotSupportedError") => Exception::dom("NotSupportedError", message),
        Some("InvalidStateError") => Exception::dom("InvalidStateError", message),
        Some("QuotaExceededError") => Exception::dom("QuotaExceededError", message),
        _ => Exception::dom("OperationError", message),
    }
}

unsafe extern "C" fn application_answered(cell: *mut c_void, answer: ak::Span<'_, u8>) {
    // SAFETY: LibWeb passes the cell that it was given, which it kept alive.
    let (vm, continuation) = unsafe {
        (
            vm_of_cell(cell),
            CONTINUATION_CLASS
                .downcast(NonNull::new(cell).expect("LibWeb passes the cell"))
                .expect("LibWeb passes a continuation"),
        )
    };
    let continuation = Continuation::clone(&continuation);
    let answer = serde_json::from_slice::<Json>(answer.as_slice()).unwrap_or(Json::Null);
    let answer = if answer["ok"].as_bool() == Some(true) {
        Ok(answer)
    } else {
        Err(refusal(&answer))
    };
    let realm = match &continuation {
        Continuation::Access(request) => request.realm(),
        Continuation::CreateMediaKeys(promise, _)
        | Continuation::SetServerCertificate(promise)
        | Continuation::GetStatusForPolicy(promise)
        | Continuation::GenerateRequest(promise, _)
        | Continuation::Update(promise, _)
        | Continuation::Close(promise, _)
        | Continuation::Remove(promise, _) => promise.realm(),
        Continuation::Events(media_keys) => media_keys.realm(),
    };
    with_temporary_execution_context_and_callbacks(realm, || go_on(vm, continuation, answer));
}

fn go_on(vm: &Vm, continuation: Continuation, answer: Answer) {
    match continuation {
        Continuation::Access(request) => request.answered(vm, answer),
        Continuation::CreateMediaKeys(promise, access) => MediaKeys::created(vm, promise, access, answer),
        Continuation::SetServerCertificate(promise) => match answer {
            Ok(answer) => promise.resolve(vm, answer["result"].as_bool().unwrap_or(false)),
            Err(exception) => promise.reject_with_exception(vm, exception),
        },
        Continuation::GetStatusForPolicy(promise) => match answer {
            Ok(answer) => promise.resolve(
                vm,
                Utf16String::from_utf8(if answer["usable"].as_bool().unwrap_or(false) {
                    "usable"
                } else {
                    "output-restricted"
                }),
            ),
            Err(exception) => promise.reject_with_exception(vm, exception),
        },
        Continuation::GenerateRequest(promise, session) => {
            MediaKeySession::request_was_generated(session, vm, promise, answer);
        }
        Continuation::Update(promise, session) => MediaKeySession::was_updated(session, vm, promise, answer),
        Continuation::Close(promise, session) => MediaKeySession::was_closed(session, vm, promise, answer),
        Continuation::Remove(promise, session) => MediaKeySession::was_removed(session, vm, promise, answer),
        Continuation::Events(media_keys) => MediaKeys::events_came(vm, media_keys, answer),
    }
}

pub(crate) fn encode(bytes: &[u8]) -> Json {
    json!(base64::encode_to_string(bytes, Alphabet::Standard, false))
}

/// The bytes of a value of an answer, or nothing if it has none.
pub(crate) fn decode(value: &Json) -> Option<Vec<u8>> {
    let text = value.as_str()?;
    if !text.is_ascii() {
        return None;
    }
    base64::decode(
        Utf16View::Latin1(text.as_bytes()),
        Alphabet::Standard,
        LastChunkHandling::Strict,
    )
    .ok()
}
