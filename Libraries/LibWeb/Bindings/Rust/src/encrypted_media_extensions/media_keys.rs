/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaKeys, https://w3c.github.io/encrypted-media/#mediakeys-interface

use core::cell::Cell;

use ak::Utf16String;
use libjs_rust::api::{Gc, GcRefCell, Realm, Trace, Vm};
use libmediaclient_rust::remote_playback_manager::PlatformMediaKey;
use serde_json::json;

use super::host::{self, Answer, Continuation};
use super::html_media_element::give_keys_to_element;
use super::media_key_session::MediaKeySession;
use super::media_key_system_access::{MediaKeySessionType, MediaKeySystemAccess};
use crate::bindings::conversions::BufferSource;
use crate::bindings::dom_node::DomNode;
use crate::bindings::global_object::window_from_global_object;
use crate::bindings::interface::{Ref, Wrappable, allocate};
use crate::bindings::world::{BrandedCallContext, StoredPromise};
use crate::bindings::{Exception, WebIdlResult};

/// https://w3c.github.io/encrypted-media/#dom-mediakeyspolicy
pub(crate) struct MediaKeysPolicy {
    pub(crate) min_hdcp_version: Option<Utf16String>,
}

// https://w3c.github.io/encrypted-media/#mediakeys-interface
#[derive(Trace)]
pub(crate) struct MediaKeys {
    realm: Gc<Realm>,
    access: Ref<MediaKeySystemAccess>,
    /// What the application knows these media keys by.
    #[gc(untraced)]
    number: u64,
    sessions: GcRefCell<Vec<Ref<MediaKeySession>>>,
    /// The media element that plays with these media keys, which has one at a time.
    element: Cell<Option<DomNode>>,
    /// Whether the application was asked for the next events, and has yet to answer.
    #[gc(untraced)]
    waits_for_events: Cell<bool>,
}

impl Wrappable for MediaKeys {
    fn relevant_realm(&self) -> Option<Gc<Realm>> {
        Some(self.realm)
    }
}

/// Get a copy of the bytes held by the buffer source, https://webidl.spec.whatwg.org/#dfn-get-buffer-source-copy
pub(super) fn copy_of(buffer_source: &BufferSource) -> Vec<u8> {
    // SAFETY: Copying the bytes neither runs script nor allocates a cell.
    unsafe { buffer_source.with_bytes(<[u8]>::to_vec) }
}

impl MediaKeys {
    pub(crate) fn realm(&self) -> Gc<Realm> {
        self.realm
    }

    pub(super) fn number(&self) -> u64 {
        self.number
    }

    pub(super) fn access(&self) -> Ref<MediaKeySystemAccess> {
        self.access
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysystemaccess-createmediakeys
    pub(super) fn created(vm: &Vm, promise: StoredPromise, access: Ref<MediaKeySystemAccess>, answer: Answer) {
        let answer = match answer {
            Ok(answer) => answer,
            Err(exception) => {
                promise.reject_with_exception(vm, exception);
                return;
            }
        };
        let Some(number) = answer["keys"].as_u64() else {
            promise.reject_with_exception(
                vm,
                Exception::dom("InvalidStateError", "The key system could not be started"),
            );
            return;
        };
        // 7. Let media keys be a new MediaKeys object, and initialize it as follows:
        let media_keys = allocate(vm, |_| Self {
            realm: promise.realm(),
            access,
            number,
            sessions: GcRefCell::new(Vec::new()),
            element: Cell::new(None),
            waits_for_events: Cell::new(false),
        });
        Self::wait_for_events(vm, media_keys);

        // 8. Resolve promise with media keys.
        promise.resolve(vm, media_keys);
    }

    /// Has the application tell of the next events of the sessions. It also takes this for a sign of life, and closes
    /// the sessions of media keys that no longer give one.
    fn wait_for_events(vm: &Vm, this: Ref<Self>) {
        if this.waits_for_events.replace(true) {
            return;
        }
        let request = json!({ "op": "wait", "keys": this.number });
        host::ask(vm, this.realm, &request, Continuation::Events(this));
    }

    pub(super) fn events_came(vm: &Vm, this: Ref<Self>, answer: Answer) {
        this.waits_for_events.set(false);
        // NB: An application that refuses this does not know these media keys anymore.
        let Ok(answer) = answer else {
            let sessions = this.sessions.borrow().clone();
            for session in sessions {
                MediaKeySession::ended_without_being_asked(session, vm);
            }
            return;
        };
        let is_active = window_from_global_object(this.realm.global_object())
            .is_some_and(|window| window.associated_document().is_fully_active());
        if !is_active {
            return;
        }
        this.take_events(vm, &answer["events"]);
        Self::wait_for_events(vm, this);
    }

    /// Hands each of the events to the session that it is for.
    pub(super) fn take_events(&self, vm: &Vm, events: &serde_json::Value) {
        for event in events.as_array().into_iter().flatten() {
            let Some(session_id) = event["session"].as_str() else {
                continue;
            };
            let session = self
                .sessions
                .borrow()
                .iter()
                .find(|session| session.is_called(session_id))
                .copied();
            if let Some(session) = session {
                MediaKeySession::take_event(session, vm, event);
            }
        }
    }

    pub(super) fn add_session(&self, vm: &Vm, session: Ref<MediaKeySession>) {
        self.sessions.borrow_mut(vm).push(session);
    }

    pub(super) fn remove_session(&self, vm: &Vm, session: Ref<MediaKeySession>) {
        self.sessions.borrow_mut(vm).retain(|other| *other != session);
        self.keys_changed();
    }

    /// The keys of all sessions that media can be decoded with by now.
    pub(super) fn keys_to_play_with(&self) -> Vec<PlatformMediaKey> {
        let key_system = self.access.platform_key_system().uuid.clone();
        self.sessions
            .borrow()
            .iter()
            .flat_map(|session| {
                let session_id = session.platform_session_id();
                let key_system = key_system.clone();
                session
                    .statuses()
                    .into_iter()
                    .filter(|(_, status)| status.lets_media_play())
                    .map(move |(key_id, _)| PlatformMediaKey {
                        key_id,
                        key_system: key_system.clone(),
                        session_id: session_id.clone(),
                    })
                    .collect::<Vec<_>>()
            })
            .collect()
    }

    /// Has the media element go on playing with the keys that there are now.
    pub(super) fn keys_changed(&self) {
        if let Some(element) = self.element.get() {
            give_keys_to_element(&element, self.keys_to_play_with());
        }
    }

    pub(super) fn element(&self) -> Option<DomNode> {
        self.element.get()
    }

    pub(super) fn set_element(&self, element: Option<DomNode>) {
        self.element.set(element);
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeys-createsession
    pub(crate) fn create_session(
        this: &Ref<Self>,
        cx: &BrandedCallContext<'_>,
        session_type: MediaKeySessionType,
    ) -> WebIdlResult<Ref<MediaKeySession>> {
        // 1. If this object's supported session types value does not contain sessionType, throw a NotSupportedError.
        // NB: The key systems keep no licenses once a session is closed.
        if !matches!(session_type, MediaKeySessionType::Temporary) {
            return Err(Exception::dom(
                "NotSupportedError",
                "The key system does not support this type of session",
            ));
        }

        // 2. Let session be a new MediaKeySession object, and initialize it as follows:
        // 3. Return session.
        Ok(MediaKeySession::create(cx.vm(), *this))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeys-getstatusforpolicy
    pub(crate) fn get_status_for_policy(
        &self,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
        policy: MediaKeysPolicy,
    ) -> WebIdlResult<()> {
        // 1. If policy has no present members, return a promise rejected with a newly created TypeError.
        let Some(min_hdcp_version) = policy.min_hdcp_version else {
            promise.reject_with_exception(cx.vm(), Exception::type_error("The policy is empty"));
            return Ok(());
        };
        let request = json!({
            "op": "policy",
            "keys": self.number,
            "hdcp": String::from_utf16_lossy(&min_hdcp_version.to_utf16()),
        });
        host::ask(cx.vm(), self.realm, &request, Continuation::GetStatusForPolicy(promise));
        Ok(())
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeys-setservercertificate
    #[allow(
        clippy::needless_pass_by_value,
        reason = "the bindings pass the certificate by value"
    )]
    pub(crate) fn set_server_certificate(
        &self,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
        server_certificate: BufferSource,
    ) -> WebIdlResult<()> {
        // 2. If serverCertificate is an empty array, return a promise rejected with a newly created TypeError.
        let certificate = copy_of(&server_certificate);
        if certificate.is_empty() {
            promise.reject_with_exception(cx.vm(), Exception::type_error("The certificate is empty"));
            return Ok(());
        }
        let request = json!({ "op": "certificate", "keys": self.number, "data": host::encode(&certificate) });
        host::ask(
            cx.vm(),
            self.realm,
            &request,
            Continuation::SetServerCertificate(promise),
        );
        Ok(())
    }
}
