/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What Encrypted Media Extensions adds to HTMLMediaElement,
//! https://w3c.github.io/encrypted-media/#htmlmediaelement-extensions

use std::rc::Rc;

use libjs_rust::api::Vm;
use libmediaclient_rust::remote_playback_manager::PlatformMediaKey;
use libweb_rust::dom::bindings::{self as dom_bindings, MediaObject, TaskRetention, event_target_of_node};
use libweb_rust::dom::node::NodeCell;

use super::media_encrypted_event::MediaEncryptedEvent;
use super::media_keys::MediaKeys;
use crate::bindings::cpp_cell::{CppCell, WeakCppCell};
use crate::bindings::dom_node::DomNode;
use crate::bindings::interface::{Ref, interface_cell, interface_object_ref};
use crate::bindings::world::{BrandedCallContext, StoredPromise, on_main_thread};
use crate::bindings::{Exception, WebIdlResult};
use crate::dom::event::Event;
use crate::dom::event_target::dispatch;
use crate::html::html_media_element::{playback_manager, queue_a_media_element_task};

fn media_keys_of(this: &DomNode) -> Option<Ref<MediaKeys>> {
    dom_bindings::media_object(this.on_main_thread(), this.cell(), MediaObject::MediaKeys)
        .map(|media_keys| interface_cell(&media_keys).object())
}

/// Has the media element play on with the keys.
pub(super) fn give_keys_to_element(element: &DomNode, keys: Vec<PlatformMediaKey>) {
    if let Some(playback_manager) = playback_manager(element) {
        playback_manager.set_media_keys(keys);
    }
}

/// Has the playback manager of the element, which was just created, tell of encrypted media.
pub(crate) fn listen_for_encrypted_media(element: &NodeCell) {
    let element = DomNode::from(element);
    let Some(playback_manager) = playback_manager(&element) else {
        return;
    };
    let vm = Vm::of_this_thread();
    // SAFETY: The media element is live.
    let weak_element = Rc::new(WeakCppCell::new(vm, &unsafe { CppCell::from_raw(element.as_ptr()) }));

    // https://w3c.github.io/encrypted-media/#initdata-encountered
    let weak = Rc::clone(&weak_element);
    playback_manager.set_on_initialization_data(Some(Rc::new(move |init_data_type, init_data| {
        let vm = Vm::of_this_thread();
        // 1. Let the media element be the specified HTMLMediaElement object.
        let Some(element) = live_element(&weak) else {
            return;
        };
        // 5. If the media data is CORS-same-origin and not mixed content, run the following steps:
        // NB: What a page appends to a MediaSource is its own.
        // 6. Queue a task to create an event named encrypted that does not bubble and is not cancellable using the
        //    MediaEncryptedEvent interface with its type attribute set to encrypted and its isTrusted attribute
        //    initialized to true, and dispatch it at the media element.
        let event = MediaEncryptedEvent::create(vm, init_data_type, init_data);
        queue_a_media_element_task(
            vm,
            &element,
            TaskRetention::DroppedWithDocument,
            (element, event),
            |vm, (element, event)| {
                dispatch(vm, event_target_of_node(element.cell()), event.into());
            },
        );
    })));

    // https://w3c.github.io/encrypted-media/#queue-waitingforkey
    playback_manager.set_on_waiting_for_key(Some(Rc::new(move || {
        let vm = Vm::of_this_thread();
        let Some(element) = live_element(&weak_element) else {
            return;
        };
        queue_a_media_element_task(
            vm,
            &element,
            TaskRetention::DroppedWithDocument,
            element,
            |vm, element| {
                let event = Event::create("waitingforkey", false, false, false);
                dispatch(vm, event_target_of_node(element.cell()), event.into());
            },
        );
    })));

    if let Some(media_keys) = media_keys_of(&element) {
        playback_manager.set_media_keys(media_keys.keys_to_play_with());
    }
}

fn live_element(element: &WeakCppCell) -> Option<DomNode> {
    // SAFETY: The cell is the media element that listen_for_encrypted_media() was given.
    element
        .get()
        .and_then(|element| unsafe { DomNode::from_ptr(element.as_ptr()) })
}

// https://w3c.github.io/encrypted-media/#dom-htmlmediaelement-mediakeys
pub(crate) fn media_keys(this: &DomNode, _: &BrandedCallContext<'_>) -> WebIdlResult<Option<Ref<MediaKeys>>> {
    Ok(media_keys_of(this))
}

// https://w3c.github.io/encrypted-media/#dom-htmlmediaelement-setmediakeys
// NB: The steps that the spec runs in parallel take no time here, so nothing sees this object's attaching media keys
//     value as true.
#[allow(clippy::unnecessary_wraps, reason = "the bindings expect a result")]
pub(crate) fn set_media_keys(
    this: &DomNode,
    cx: &BrandedCallContext<'_>,
    promise: StoredPromise,
    media_keys: Option<Ref<MediaKeys>>,
) -> WebIdlResult<()> {
    let vm = cx.vm();

    // 2. If mediaKeys and the mediaKeys attribute are the same object, return a resolved promise.
    let previous = media_keys_of(this);
    if previous == media_keys {
        promise.resolve(vm, ());
        return Ok(());
    }

    // 1. If all the following conditions hold:
    //     - mediaKeys is not null,
    //     - the CDM instance represented by mediaKeys is already in use by another media element
    //     - the user agent is unable to use it with this element
    //    then let this object's attaching media keys value be false and reject promise with a QuotaExceededError.
    if media_keys.is_some_and(|media_keys| media_keys.element().is_some_and(|element| element != *this)) {
        promise.reject_with_exception(
            vm,
            Exception::dom("QuotaExceededError", "Another media element uses these media keys"),
        );
        return Ok(());
    }

    // 2. If the mediaKeys attribute is not null, run the following steps:
    if let Some(previous) = previous {
        previous.set_element(None);
    }

    // 4. Set the mediaKeys attribute to mediaKeys.
    dom_bindings::set_media_keys_of_media_element(
        on_main_thread(vm),
        this.cell(),
        media_keys.map(|media_keys| interface_object_ref(media_keys)),
    );

    // 3. If mediaKeys is not null, run the following steps:
    //     1. Associate the CDM instance represented by mediaKeys with the media element for decrypting media data.
    //     3. Queue a task to run the Attempt to Resume Playback If Necessary algorithm on the media element.
    if let Some(media_keys) = media_keys {
        media_keys.set_element(Some(*this));
        media_keys.keys_changed();
    } else {
        give_keys_to_element(this, Vec::new());
    }

    // 6. Resolve promise.
    promise.resolve(vm, ());
    Ok(())
}
