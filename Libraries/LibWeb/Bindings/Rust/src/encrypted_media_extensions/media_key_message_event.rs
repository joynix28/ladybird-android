/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaKeyMessageEvent, https://w3c.github.io/encrypted-media/#mediakeymessageevent

use ak::Utf16String;
use libjs_rust::api::{ArrayBuffer, Gc, Trace, Vm};

use crate::bindings::WebIdlResult;
use crate::bindings::conversions::BufferSource;
use crate::bindings::interface::{Ref, Wrappable, allocate};
use crate::bindings::world::BrandedCallContext;
use crate::dom::event::inherits_event;
use crate::dom::event::{Event, EventInit};
use crate::webidl::world_bytes::{WorldBytes, WorldBytesRef};

/// https://w3c.github.io/encrypted-media/#dom-mediakeymessagetype
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum MediaKeyMessageType {
    LicenseRequest,
    LicenseRenewal,
    LicenseRelease,
    IndividualizationRequest,
}

impl MediaKeyMessageType {
    pub(crate) fn from_name(name: Option<&str>) -> Self {
        match name {
            Some("license-renewal") => Self::LicenseRenewal,
            Some("license-release") => Self::LicenseRelease,
            Some("individualization-request") => Self::IndividualizationRequest,
            _ => Self::LicenseRequest,
        }
    }
}

/// The dictionary MediaKeyMessageEventInit of EncryptedMediaExtensions/MediaKeyMessageEvent.idl.
pub(crate) struct MediaKeyMessageEventInit {
    pub(crate) parent: EventInit,
    pub(crate) message: Gc<ArrayBuffer>,
    pub(crate) message_type: MediaKeyMessageType,
}

// https://w3c.github.io/encrypted-media/#mediakeymessageevent
#[derive(Trace)]
#[repr(C)]
pub(crate) struct MediaKeyMessageEvent {
    event: Event,
    #[gc(untraced)]
    message_type: MediaKeyMessageType,
    message: WorldBytesRef,
}

inherits_event!(MediaKeyMessageEvent, Event, event);

impl Wrappable for MediaKeyMessageEvent {}

/// A copy of the bytes of a buffer that script made, for an event that script makes.
pub(super) fn bytes_of_buffer(vm: &Vm, buffer: Gc<ArrayBuffer>) -> WorldBytesRef {
    // SAFETY: Copying the bytes neither runs script nor allocates a cell.
    let bytes = unsafe { BufferSource::ArrayBuffer(buffer).with_bytes(<[u8]>::to_vec) };
    WorldBytes::create(vm, &bytes)
}

impl MediaKeyMessageEvent {
    /// A message event of a session, https://w3c.github.io/encrypted-media/#queue-message
    pub(crate) fn create(vm: &Vm, message_type: MediaKeyMessageType, message: &[u8]) -> Ref<Self> {
        let message = WorldBytes::create(vm, message);
        let event = Event::new::<Self>(&Utf16String::from_ascii(b"message"), &EventInit::default());
        allocate(vm, |_| Self {
            event,
            message_type,
            message,
        })
    }

    pub(crate) fn construct(
        cx: &BrandedCallContext<'_>,
        r#type: Utf16String,
        event_init_dict: MediaKeyMessageEventInit,
    ) -> WebIdlResult<Ref<Self>> {
        let message = bytes_of_buffer(cx.vm(), event_init_dict.message);
        let event = Event::new::<Self>(&r#type, &event_init_dict.parent);
        Ok(allocate(cx.vm(), |_| Self {
            event,
            message_type: event_init_dict.message_type,
            message,
        }))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeymessageevent-messagetype
    pub(crate) fn message_type(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<MediaKeyMessageType> {
        Ok(self.message_type)
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeymessageevent-message
    pub(crate) fn message(&self, cx: &BrandedCallContext<'_>) -> WebIdlResult<Gc<ArrayBuffer>> {
        Ok(WorldBytes::array_buffer(self.message, cx))
    }
}
