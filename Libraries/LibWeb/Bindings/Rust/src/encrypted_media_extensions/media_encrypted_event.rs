/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaEncryptedEvent, https://w3c.github.io/encrypted-media/#mediaencryptedevent

use ak::Utf16String;
use libjs_rust::api::{ArrayBuffer, Gc, Trace, Vm};

use super::media_key_message_event::bytes_of_buffer;
use crate::bindings::WebIdlResult;
use crate::bindings::interface::{Ref, Wrappable, allocate};
use crate::bindings::world::BrandedCallContext;
use crate::dom::event::inherits_event;
use crate::dom::event::{Event, EventInit};
use crate::webidl::world_bytes::{WorldBytes, WorldBytesRef};

/// The dictionary MediaEncryptedEventInit of EncryptedMediaExtensions/MediaEncryptedEvent.idl.
pub(crate) struct MediaEncryptedEventInit {
    pub(crate) parent: EventInit,
    pub(crate) init_data: Option<Gc<ArrayBuffer>>,
    pub(crate) init_data_type: Utf16String,
}

// https://w3c.github.io/encrypted-media/#mediaencryptedevent
#[derive(Trace)]
#[repr(C)]
pub(crate) struct MediaEncryptedEvent {
    event: Event,
    #[gc(untraced)]
    init_data_type: Utf16String,
    init_data: Option<WorldBytesRef>,
}

inherits_event!(MediaEncryptedEvent, Event, event);

impl Wrappable for MediaEncryptedEvent {}

impl MediaEncryptedEvent {
    /// The event of a media element that came upon encrypted media,
    /// https://w3c.github.io/encrypted-media/#initdata-encountered
    pub(crate) fn create(vm: &Vm, init_data_type: &str, init_data: &[u8]) -> Ref<Self> {
        let init_data = WorldBytes::create(vm, init_data);
        let event = Event::new::<Self>(&Utf16String::from_ascii(b"encrypted"), &EventInit::default());
        allocate(vm, |_| Self {
            event,
            init_data_type: Utf16String::from_utf8(init_data_type),
            init_data: Some(init_data),
        })
    }

    pub(crate) fn construct(
        cx: &BrandedCallContext<'_>,
        r#type: Utf16String,
        event_init_dict: MediaEncryptedEventInit,
    ) -> WebIdlResult<Ref<Self>> {
        let init_data = event_init_dict.init_data.map(|buffer| bytes_of_buffer(cx.vm(), buffer));
        let event = Event::new::<Self>(&r#type, &event_init_dict.parent);
        Ok(allocate(cx.vm(), |_| Self {
            event,
            init_data_type: event_init_dict.init_data_type,
            init_data,
        }))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediaencryptedevent-initdatatype
    pub(crate) fn init_data_type(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<Utf16String> {
        Ok(self.init_data_type.clone())
    }

    // https://w3c.github.io/encrypted-media/#dom-mediaencryptedevent-initdata
    pub(crate) fn init_data(&self, cx: &BrandedCallContext<'_>) -> WebIdlResult<Option<Gc<ArrayBuffer>>> {
        Ok(self.init_data.map(|init_data| WorldBytes::array_buffer(init_data, cx)))
    }
}
