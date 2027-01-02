/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaKeySession, https://w3c.github.io/encrypted-media/#mediakeysession-interface

use core::cell::{Cell, RefCell};
use core::ffi::c_void;
use core::ptr::NonNull;

use ak::Utf16String;
use libjs_rust::api::{Gc, Realm, Trace, Vm};
use serde_json::{Value as Json, json};

use super::host::{self, Answer, Continuation};
use super::key_system::KeySystem;
use super::media_key_message_event::{MediaKeyMessageEvent, MediaKeyMessageType};
use super::media_key_status_map::{MediaKeyStatus, MediaKeyStatusMap};
use super::media_keys::{MediaKeys, copy_of};
use crate::bindings::conversions::BufferSource;
use crate::bindings::event_target::CppEventTarget;
use crate::bindings::interface::{Ref, Wrappable, allocate};
use crate::bindings::promise::{TaskSource, queue_a_global_task};
use crate::bindings::world::{self, BrandedCallContext, StoredPromise};
use crate::bindings::{Exception, WebIdlResult};
use crate::dom::event::Event;

/// https://w3c.github.io/encrypted-media/#dom-mediakeysessionclosedreason
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum MediaKeySessionClosedReason {
    InternalError,
    ClosedByApplication,
    ReleaseAcknowledged,
    HardwareContextReset,
    ResourceEvicted,
}

impl MediaKeySessionClosedReason {
    fn from_name(name: Option<&str>) -> Self {
        match name {
            Some("closed-by-application") => Self::ClosedByApplication,
            Some("release-acknowledged") => Self::ReleaseAcknowledged,
            Some("hardware-context-reset") => Self::HardwareContextReset,
            Some("resource-evicted") => Self::ResourceEvicted,
            _ => Self::InternalError,
        }
    }

    fn name(self) -> Utf16String {
        Utf16String::from_utf8(match self {
            Self::InternalError => "internal-error",
            Self::ClosedByApplication => "closed-by-application",
            Self::ReleaseAcknowledged => "release-acknowledged",
            Self::HardwareContextReset => "hardware-context-reset",
            Self::ResourceEvicted => "resource-evicted",
        })
    }
}

// https://w3c.github.io/encrypted-media/#mediakeysession-interface
#[derive(Trace)]
pub(crate) struct MediaKeySession {
    event_target: CppEventTarget,
    realm: Gc<Realm>,
    media_keys: Ref<MediaKeys>,
    closed_promise: StoredPromise,
    key_statuses: Ref<MediaKeyStatusMap>,

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-sessionid
    #[gc(untraced)]
    session_id: RefCell<String>,
    /// What the key system itself knows the session by, which decoders find the keys with.
    #[gc(untraced)]
    platform_session_id: RefCell<Vec<u8>>,
    #[gc(untraced)]
    expiration: Cell<f64>,
    #[gc(untraced)]
    is_uninitialized: Cell<bool>,
    #[gc(untraced)]
    is_callable: Cell<bool>,
    #[gc(untraced)]
    is_closing_or_closed: Cell<bool>,
    #[gc(untraced)]
    is_closed: Cell<bool>,
}

impl Wrappable for MediaKeySession {
    fn relevant_realm(&self) -> Option<Gc<Realm>> {
        Some(self.realm)
    }

    fn cpp_parent(&self) -> Option<NonNull<c_void>> {
        self.event_target.as_cpp_parent()
    }
}

fn closed_error() -> Exception {
    Exception::dom("InvalidStateError", "The session is closed")
}

impl MediaKeySession {
    pub(super) fn create(vm: &Vm, media_keys: Ref<MediaKeys>) -> Ref<Self> {
        let realm = media_keys.realm();
        let closed_promise = StoredPromise::create(vm, realm);
        let key_statuses = MediaKeyStatusMap::create(vm);
        let session = allocate(vm, |_| Self {
            event_target: CppEventTarget::new(),
            realm,
            media_keys,
            closed_promise,
            key_statuses,
            session_id: RefCell::default(),
            platform_session_id: RefCell::default(),
            expiration: Cell::new(f64::NAN),
            is_uninitialized: Cell::new(true),
            is_callable: Cell::new(false),
            is_closing_or_closed: Cell::new(false),
            is_closed: Cell::new(false),
        });
        session.event_target.set_owner(session);
        session
    }

    pub(super) fn is_called(&self, session_id: &str) -> bool {
        *self.session_id.borrow() == session_id
    }

    pub(super) fn platform_session_id(&self) -> Vec<u8> {
        self.platform_session_id.borrow().clone()
    }

    pub(super) fn statuses(&self) -> Vec<(Vec<u8>, MediaKeyStatus)> {
        self.key_statuses.statuses()
    }

    fn ask(&self, vm: &Vm, operation: &str, data: Option<&[u8]>, continuation: Continuation) {
        let mut request = json!({
            "op": operation,
            "keys": self.media_keys.number(),
            "session": *self.session_id.borrow(),
        });
        if let Some(data) = data {
            request["data"] = host::encode(data);
        }
        host::ask(vm, self.realm, &request, continuation);
    }

    fn fire(this: Ref<Self>, vm: &Vm, event: Ref<Event>) {
        queue_a_global_task(
            vm,
            this.realm.global_object(),
            TaskSource::DOMManipulation,
            (this, event),
            |_, (this, event)| {
                this.event_target.dispatch_event(event);
            },
        );
    }

    // https://w3c.github.io/encrypted-media/#queue-message
    fn queue_a_message_event(this: Ref<Self>, vm: &Vm, message: &Json) {
        let Some(bytes) = host::decode(&message["message"]) else {
            return;
        };
        let message_type = MediaKeyMessageType::from_name(message["messageType"].as_str());
        let event = MediaKeyMessageEvent::create(vm, message_type, &bytes);
        queue_a_global_task(
            vm,
            this.realm.global_object(),
            TaskSource::DOMManipulation,
            (this, event),
            |_, (this, event)| {
                this.event_target.dispatch_event(event);
            },
        );
    }

    // https://w3c.github.io/encrypted-media/#update-key-statuses
    fn update_key_statuses(this: Ref<Self>, vm: &Vm, statuses: Vec<(Vec<u8>, MediaKeyStatus)>) {
        // 1. Let the session be the associated MediaKeySession object.
        // 2. Let the input statuses be the sequence of pairs key ID and associated MediaKeyStatus pairs.
        // 3. Let the statuses be session's keyStatuses attribute.
        // 4. Run the following steps to replace the contents of statuses:
        this.key_statuses.replace(statuses);

        // 5. Queue a task to fire an event named keystatuseschange at the session.
        Self::fire(this, vm, Event::create("keystatuseschange", false, false, false));

        // 6. Queue a task to run the Attempt to Resume Playback If Necessary algorithm on each of the media element(s)
        //    whose mediaKeys attribute is the MediaKeys object that created the session.
        this.media_keys.keys_changed();
    }

    // https://w3c.github.io/encrypted-media/#session-closed
    fn close_with_reason(this: Ref<Self>, vm: &Vm, reason: MediaKeySessionClosedReason) {
        if this.is_closed.replace(true) {
            return;
        }
        this.is_closing_or_closed.set(true);

        // 4. Run the Update Key Statuses algorithm on the session, providing an empty sequence.
        Self::update_key_statuses(this, vm, Vec::new());

        // 5. Run the Update Expiration algorithm on the session, providing NaN.
        this.expiration.set(f64::NAN);

        // 7. Resolve promise with reason.
        this.closed_promise.resolve(vm, reason.name());
        this.media_keys.remove_session(vm, this);
    }

    pub(super) fn ended_without_being_asked(this: Ref<Self>, vm: &Vm) {
        Self::close_with_reason(this, vm, MediaKeySessionClosedReason::InternalError);
    }

    pub(super) fn take_event(this: Ref<Self>, vm: &Vm, event: &Json) {
        match event["type"].as_str() {
            Some("message") => Self::queue_a_message_event(this, vm, event),
            Some("keys") => {
                let statuses = event["keys"]
                    .as_array()
                    .into_iter()
                    .flatten()
                    .filter_map(|key| {
                        let status = MediaKeyStatus::from_name(key[1].as_str()?);
                        Some((host::decode(&key[0])?, status))
                    })
                    .collect();
                Self::update_key_statuses(this, vm, statuses);
            }
            // https://w3c.github.io/encrypted-media/#update-expiration
            Some("expiration") => this.expiration.set(event["time"].as_f64().unwrap_or(f64::NAN)),
            Some("closed") => {
                let reason = MediaKeySessionClosedReason::from_name(event["reason"].as_str());
                Self::close_with_reason(this, vm, reason);
            }
            _ => {}
        }
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-sessionid
    pub(crate) fn session_id(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<Utf16String> {
        Ok(Utf16String::from_utf8(&self.session_id.borrow()))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-expiration
    pub(crate) fn expiration(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<f64> {
        Ok(self.expiration.get())
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-closed
    pub(crate) fn closed<'w>(&self, cx: &mut BrandedCallContext<'w>) -> WebIdlResult<world::Promise<'w>> {
        Ok(self.closed_promise.load(cx))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-keystatuses
    pub(crate) fn key_statuses(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<Ref<MediaKeyStatusMap>> {
        Ok(self.key_statuses)
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-generaterequest
    #[allow(clippy::needless_pass_by_value, reason = "the bindings pass the arguments by value")]
    pub(crate) fn generate_request(
        this: &Ref<Self>,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
        init_data_type: Utf16String,
        init_data: BufferSource,
    ) -> WebIdlResult<()> {
        let vm = cx.vm();

        // 1. If this object's closing or closed value is true, return a promise rejected with an InvalidStateError.
        if this.is_closing_or_closed.get() {
            promise.reject_with_exception(vm, closed_error());
            return Ok(());
        }

        // 2. If this object's uninitialized value is false, return a promise rejected with an InvalidStateError.
        // 3. Let this object's uninitialized value be false.
        if !this.is_uninitialized.replace(false) {
            promise.reject_with_exception(vm, Exception::dom("InvalidStateError", "The session was already used"));
            return Ok(());
        }

        // 4. If initDataType is the empty string, return a promise rejected with a newly created TypeError.
        // 5. If initData is an empty array, return a promise rejected with a newly created TypeError.
        let init_data = copy_of(&init_data);
        if init_data_type.is_empty() || init_data.is_empty() {
            promise.reject_with_exception(vm, Exception::type_error("The initialization data is empty"));
            return Ok(());
        }

        // 6. If the Key System implementation represented by this object's cdm implementation value does not support
        //    initDataType as an Initialization Data Type, return a promise rejected with a NotSupportedError.
        if !this
            .media_keys
            .access()
            .platform_key_system()
            .supports_init_data_type(&init_data_type)
        {
            promise.reject_with_exception(
                vm,
                Exception::dom(
                    "NotSupportedError",
                    "The type of the initialization data is not supported",
                ),
            );
            return Ok(());
        }

        // 7. Let init data be a copy of the contents of the initData parameter.
        // 9. Let promise be a new promise.
        // 10. Run the following steps in parallel:
        // NB: The application and the key system check the initialization data, which is not to be trusted.
        let request = json!({
            "op": "generate",
            "keys": this.media_keys.number(),
            "initDataType": String::from_utf16_lossy(&init_data_type.to_utf16()),
            "data": host::encode(&init_data),
        });
        host::ask(vm, this.realm, &request, Continuation::GenerateRequest(promise, *this));
        Ok(())
    }

    pub(super) fn request_was_generated(this: Ref<Self>, vm: &Vm, promise: StoredPromise, answer: Answer) {
        let answer = match answer {
            Ok(answer) => answer,
            Err(exception) => {
                promise.reject_with_exception(vm, exception);
                return;
            }
        };
        // 1. Set the sessionId attribute to session id.
        answer["session"]
            .as_str()
            .unwrap_or_default()
            .clone_into(&mut this.session_id.borrow_mut());
        *this.platform_session_id.borrow_mut() = host::decode(&answer["platformSession"]).unwrap_or_default();

        // 2. Set this object's callable value to true.
        this.is_callable.set(true);
        this.media_keys.add_session(vm, this);

        // 3. Run the Queue a "message" Event algorithm on the session, providing "license-request" and request.
        Self::queue_a_message_event(this, vm, &answer);

        // 4. Resolve promise.
        promise.resolve(vm, ());
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-load
    pub(crate) fn load(
        &self,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
        session_id: Utf16String,
    ) -> WebIdlResult<()> {
        // 3. If sessionId is the empty string, return a promise rejected with a newly created TypeError.
        // 4. If the result of running the Is persistent session type? algorithm on this object's session type is false,
        //    return a promise rejected with a newly created TypeError.
        // NB: There are only temporary sessions.
        let message = if session_id.is_empty() {
            "The ID of the session is empty"
        } else {
            "A temporary session cannot be loaded"
        };
        promise.reject_with_exception(cx.vm(), Exception::type_error(message));
        Ok(())
    }

    /// Whether the session can be asked for something now. If not, the promise is rejected.
    fn check_callable(&self, vm: &Vm, promise: StoredPromise) -> bool {
        // If this object's closing or closed value is true, return a promise rejected with an InvalidStateError.
        if self.is_closing_or_closed.get() {
            promise.reject_with_exception(vm, closed_error());
            return false;
        }
        // If this object's callable value is false, return a promise rejected with an InvalidStateError.
        if !self.is_callable.get() {
            promise.reject_with_exception(
                vm,
                Exception::dom("InvalidStateError", "The session has not made a request yet"),
            );
            return false;
        }
        true
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-update
    #[allow(clippy::needless_pass_by_value, reason = "the bindings pass the response by value")]
    pub(crate) fn update(
        this: &Ref<Self>,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
        response: BufferSource,
    ) -> WebIdlResult<()> {
        if !this.check_callable(cx.vm(), promise) {
            return Ok(());
        }
        // 3. If response is an empty array, return a promise rejected with a newly created TypeError.
        let response = copy_of(&response);
        if response.is_empty() {
            promise.reject_with_exception(cx.vm(), Exception::type_error("The response is empty"));
            return Ok(());
        }
        this.ask(cx.vm(), "update", Some(&response), Continuation::Update(promise, *this));
        Ok(())
    }

    pub(super) fn was_updated(this: Ref<Self>, vm: &Vm, promise: StoredPromise, answer: Answer) {
        match answer {
            Ok(answer) => {
                this.media_keys.take_events(vm, &answer["events"]);
                promise.resolve(vm, ());
            }
            Err(exception) => promise.reject_with_exception(vm, exception),
        }
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-close
    pub(crate) fn close(this: &Ref<Self>, cx: &BrandedCallContext<'_>, promise: StoredPromise) -> WebIdlResult<()> {
        // 1. If this object's closing or closed value is true, return a resolved promise.
        if this.is_closing_or_closed.get() {
            promise.resolve(cx.vm(), ());
            return Ok(());
        }
        // 2. If this object's callable value is false, return a promise rejected with an InvalidStateError.
        if !this.check_callable(cx.vm(), promise) {
            return Ok(());
        }
        // 4. Set this object's closing or closed value to true.
        this.is_closing_or_closed.set(true);
        this.ask(cx.vm(), "close", None, Continuation::Close(promise, *this));
        Ok(())
    }

    pub(super) fn was_closed(this: Ref<Self>, vm: &Vm, promise: StoredPromise, _: Answer) {
        // NB: The session is gone as far as the page goes, whatever the key system has to say about it.
        Self::close_with_reason(this, vm, MediaKeySessionClosedReason::ClosedByApplication);
        promise.resolve(vm, ());
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysession-remove
    pub(crate) fn remove(this: &Ref<Self>, cx: &BrandedCallContext<'_>, promise: StoredPromise) -> WebIdlResult<()> {
        if !this.check_callable(cx.vm(), promise) {
            return Ok(());
        }
        this.ask(cx.vm(), "remove", None, Continuation::Remove(promise, *this));
        Ok(())
    }

    pub(super) fn was_removed(this: Ref<Self>, vm: &Vm, promise: StoredPromise, answer: Answer) {
        match answer {
            Ok(_) => {
                // NB: The keys are gone, which the page learns as it does when they expire.
                let statuses = this
                    .statuses()
                    .into_iter()
                    .map(|(key_id, _)| (key_id, MediaKeyStatus::Released))
                    .collect();
                Self::update_key_statuses(this, vm, statuses);
                promise.resolve(vm, ());
            }
            Err(exception) => promise.reject_with_exception(vm, exception),
        }
    }
}
