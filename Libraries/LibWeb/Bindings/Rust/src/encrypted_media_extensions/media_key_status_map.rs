/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaKeyStatusMap, https://w3c.github.io/encrypted-media/#mediakeystatusmap-interface

use core::cell::RefCell;

use libjs_rust::api::{EmbedderCell, EmbedderClass, EmbedderValue, Gc, MarkedVec, Object, Trace, Value, Vm};

use crate::bindings::WebIdlResult;
use crate::bindings::conversions::{BufferSource, ToJs};
use crate::bindings::interface::{Ref, Wrappable, allocate, implementation_of};
use crate::bindings::iterable::{IterationKind, PairIterable};
use crate::bindings::world::{BrandedCallContext, StoredValue};
use crate::web_authentication::authenticator_response::array_buffer_from_bytes;

/// https://w3c.github.io/encrypted-media/#dom-mediakeystatus
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum MediaKeyStatus {
    Usable,
    Expired,
    Released,
    OutputRestricted,
    OutputDownscaled,
    UsableInFuture,
    StatusPending,
    InternalError,
}

impl MediaKeyStatus {
    pub(crate) fn from_name(name: &str) -> Self {
        match name {
            "usable" => Self::Usable,
            "expired" => Self::Expired,
            "released" => Self::Released,
            "output-restricted" => Self::OutputRestricted,
            "output-downscaled" => Self::OutputDownscaled,
            "usable-in-future" => Self::UsableInFuture,
            "status-pending" => Self::StatusPending,
            _ => Self::InternalError,
        }
    }

    /// Whether media can be decoded with a key of this status.
    pub(crate) fn lets_media_play(self) -> bool {
        matches!(self, Self::Usable | Self::OutputDownscaled)
    }
}

// https://w3c.github.io/encrypted-media/#mediakeystatusmap-interface
#[derive(Trace)]
pub(crate) struct MediaKeyStatusMap {
    // In the order of the key IDs, as the spec wants them compared.
    #[gc(untraced)]
    statuses: RefCell<Vec<(Vec<u8>, MediaKeyStatus)>>,
}

impl Wrappable for MediaKeyStatusMap {}

/// The keys and their statuses when an iteration started.
#[derive(Trace)]
pub(crate) struct ValuePairs {
    pairs: Vec<(StoredValue, StoredValue)>,
}

static VALUE_PAIRS_CLASS: EmbedderClass<ValuePairs> = EmbedderClass::new("MediaKeyStatusMap value pairs");

impl EmbedderValue for ValuePairs {
    const CLASS: &'static EmbedderClass<Self> = &VALUE_PAIRS_CLASS;
}

impl PairIterable for MediaKeyStatusMap {
    type Key = StoredValue;
    type Value = StoredValue;
    type Target = Gc<EmbedderCell<ValuePairs>>;

    fn iteration_target(cx: &BrandedCallContext<'_>, wrapper: Gc<Object>, _: IterationKind) -> Self::Target {
        let statuses = implementation_of::<Self>(wrapper).statuses.borrow().clone();
        let values = MarkedVec::new(cx.vm());
        for (key_id, status) in statuses {
            let key_id = array_buffer_from_bytes(cx.vm(), cx.realm(), &key_id);
            values.push(StoredValue::from(Value::from_object(key_id.upcast::<Object>())));
            let status = status_to_js(cx, status);
            values.push(StoredValue::from(status));
        }
        VALUE_PAIRS_CLASS.allocate(cx.vm(), |_| {
            let values = values.to_vec();
            let (pairs, _) = values.as_chunks::<2>();
            ValuePairs {
                pairs: pairs.iter().map(|&[key, value]| (key, value)).collect(),
            }
        })
    }

    fn value_pairs_to_iterate_over(
        target: &Self::Target,
    ) -> impl core::ops::Deref<Target = [(StoredValue, StoredValue)]> + '_ {
        target.pairs.as_slice()
    }
}

fn status_to_js(cx: &BrandedCallContext<'_>, status: MediaKeyStatus) -> Value {
    status.name().to_js(cx).expect("a short string converts to a JS value")
}

fn copy_of(buffer_source: &BufferSource) -> Vec<u8> {
    // SAFETY: Copying the bytes neither runs script nor allocates a cell.
    unsafe { buffer_source.with_bytes(<[u8]>::to_vec) }
}

impl MediaKeyStatus {
    pub(crate) fn name(self) -> ak::Utf16String {
        ak::Utf16String::from_utf8(match self {
            Self::Usable => "usable",
            Self::Expired => "expired",
            Self::Released => "released",
            Self::OutputRestricted => "output-restricted",
            Self::OutputDownscaled => "output-downscaled",
            Self::UsableInFuture => "usable-in-future",
            Self::StatusPending => "status-pending",
            Self::InternalError => "internal-error",
        })
    }
}

impl MediaKeyStatusMap {
    pub(crate) fn create(vm: &Vm) -> Ref<Self> {
        allocate(vm, |_| Self {
            statuses: RefCell::default(),
        })
    }

    /// Puts other keys in place of those before.
    pub(crate) fn replace(&self, mut statuses: Vec<(Vec<u8>, MediaKeyStatus)>) {
        statuses.sort_by(|(first, _), (second, _)| first.cmp(second));
        statuses.dedup_by(|(first, _), (second, _)| first == second);
        *self.statuses.borrow_mut() = statuses;
    }

    pub(crate) fn statuses(&self) -> Vec<(Vec<u8>, MediaKeyStatus)> {
        self.statuses.borrow().clone()
    }

    fn find(&self, key_id: &BufferSource) -> Option<MediaKeyStatus> {
        let key_id = copy_of(key_id);
        self.statuses
            .borrow()
            .iter()
            .find_map(|(id, status)| (*id == key_id).then_some(*status))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeystatusmap-size
    pub(crate) fn size(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<u32> {
        Ok(u32::try_from(self.statuses.borrow().len()).unwrap_or(u32::MAX))
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeystatusmap-has
    #[allow(clippy::needless_pass_by_value, reason = "the bindings pass the key ID by value")]
    pub(crate) fn has(&self, _: &BrandedCallContext<'_>, key_id: BufferSource) -> WebIdlResult<bool> {
        Ok(self.find(&key_id).is_some())
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeystatusmap-get
    #[allow(clippy::needless_pass_by_value, reason = "the bindings pass the key ID by value")]
    pub(crate) fn get(&self, _: &BrandedCallContext<'_>, key_id: BufferSource) -> WebIdlResult<Option<MediaKeyStatus>> {
        Ok(self.find(&key_id))
    }
}
