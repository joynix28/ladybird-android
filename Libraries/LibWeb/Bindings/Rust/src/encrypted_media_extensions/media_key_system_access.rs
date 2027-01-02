/*
 * Copyright (c) 2025, stelar7 <dudedbz@gmail.com>
 * Copyright (c) 2026-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! MediaKeySystemAccess, https://w3c.github.io/encrypted-media/#mediakeysystemaccess-interface

use ak::Utf16String;
use libjs_rust::api::{Gc, Realm, Trace, Vm};

use liburl_rust::origin::Origin;
use serde_json::json;

use super::algorithms::get_supported_configuration;
use super::host::{self, Answer, Continuation};
use super::key_system::PlatformKeySystem;
use crate::bindings::interface::{Ref, Wrappable, allocate};
use crate::bindings::world::{BrandedCallContext, StoredPromise};
use crate::bindings::{Exception, WebIdlResult};
use crate::media_capabilities_api::media_capabilities::{ResolveDecodingInfo, resolve_decoding_info};

// https://w3c.github.io/encrypted-media/#dom-mediakeysrequirement
#[derive(Clone, Copy, PartialEq, Eq)]
pub(crate) enum MediaKeysRequirement {
    Required,
    Optional,
    NotAllowed,
}

// https://w3c.github.io/encrypted-media/#dom-mediakeysystemconfiguration
#[derive(Clone)]
pub(crate) struct MediaKeySystemConfiguration {
    pub(crate) label: Utf16String,
    pub(crate) init_data_types: Vec<Utf16String>,
    pub(crate) audio_capabilities: Vec<MediaKeySystemMediaCapability>,
    pub(crate) video_capabilities: Vec<MediaKeySystemMediaCapability>,
    pub(crate) distinctive_identifier: MediaKeysRequirement,
    pub(crate) persistent_state: MediaKeysRequirement,
    pub(crate) session_types: Option<Vec<Utf16String>>,
}

impl Default for MediaKeySystemConfiguration {
    fn default() -> Self {
        Self {
            label: Utf16String::from_ascii(b""),
            init_data_types: Vec::new(),
            audio_capabilities: Vec::new(),
            video_capabilities: Vec::new(),
            distinctive_identifier: MediaKeysRequirement::Optional,
            persistent_state: MediaKeysRequirement::Optional,
            session_types: None,
        }
    }
}

// https://w3c.github.io/encrypted-media/#dom-mediakeysystemmediacapability
#[derive(Clone)]
pub(crate) struct MediaKeySystemMediaCapability {
    pub(crate) content_type: Utf16String,
    pub(crate) encryption_scheme: Option<Utf16String>,
    pub(crate) robustness: Utf16String,
}

// https://w3c.github.io/encrypted-media/#dom-mediakeysessiontype
#[derive(Clone, Copy)]
pub(crate) enum MediaKeySessionType {
    Temporary,
    PersistentLicense,
}

impl MediaKeySessionType {
    pub(crate) fn from_string(session_type: &Utf16String) -> Option<Self> {
        if *session_type == "temporary" {
            return Some(Self::Temporary);
        }
        if *session_type == "persistent-license" {
            return Some(Self::PersistentLicense);
        }
        None
    }
}

// https://w3c.github.io/encrypted-media/#dom-mediakeysystemaccess
#[derive(Trace)]
pub(crate) struct MediaKeySystemAccess {
    key_system: Utf16String,

    #[gc(untraced)]
    configuration: MediaKeySystemConfiguration,
    #[gc(untraced)]
    cdm_implementation: PlatformKeySystem,
}

impl Wrappable for MediaKeySystemAccess {}

impl MediaKeySystemAccess {
    pub(crate) fn create(
        vm: &Vm,
        key_system: Utf16String,
        configuration: MediaKeySystemConfiguration,
        cdm_implementation: PlatformKeySystem,
    ) -> Ref<Self> {
        allocate(vm, |_| Self {
            key_system,
            configuration,
            cdm_implementation,
        })
    }

    pub(crate) fn key_system(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<Utf16String> {
        Ok(self.key_system.clone())
    }

    pub(crate) fn get_configuration(&self, _: &BrandedCallContext<'_>) -> WebIdlResult<MediaKeySystemConfiguration> {
        Ok(self.configuration.clone())
    }

    pub(super) fn platform_key_system(&self) -> &PlatformKeySystem {
        &self.cdm_implementation
    }

    // https://w3c.github.io/encrypted-media/#dom-mediakeysystemaccess-createmediakeys
    pub(crate) fn create_media_keys(
        this: &Ref<Self>,
        cx: &BrandedCallContext<'_>,
        promise: StoredPromise,
    ) -> WebIdlResult<()> {
        let request = json!({ "op": "create", "keySystem": String::from_utf16_lossy(&this.key_system.to_utf16()) });
        host::ask(
            cx.vm(),
            promise.realm(),
            &request,
            Continuation::CreateMediaKeys(promise, *this),
        );
        Ok(())
    }
}

/// Who gets to know whether there is access to a key system.
#[derive(Clone, Trace)]
pub(crate) enum AccessAnswer {
    /// requestMediaKeySystemAccess(), https://w3c.github.io/encrypted-media/#dom-navigator-requestmediakeysystemaccess
    Promise(StoredPromise),
    /// decodingInfo(), https://w3c.github.io/media-capabilities/#dom-mediacapabilities-decodinginfo
    DecodingInfo(ResolveDecodingInfo),
}

/// A question for access to a key system that the application has yet to answer.
#[derive(Clone, Trace)]
pub(crate) struct AccessRequest {
    realm: Gc<Realm>,
    #[gc(untraced)]
    key_system: Utf16String,
    #[gc(untraced)]
    supported_configurations: Vec<MediaKeySystemConfiguration>,
    #[gc(untraced)]
    origin: Origin,
    answer: AccessAnswer,
}

impl AccessRequest {
    /// Asks for access to the key system in the first of the configurations that it supports.
    pub(crate) fn start(
        vm: &Vm,
        realm: Gc<Realm>,
        key_system: Utf16String,
        supported_configurations: Vec<MediaKeySystemConfiguration>,
        origin: Origin,
        answer: AccessAnswer,
    ) {
        let question = json!({ "op": "access", "keySystem": String::from_utf16_lossy(&key_system.to_utf16()) });
        let request = Self {
            realm,
            key_system,
            supported_configurations,
            origin,
            answer,
        };
        host::ask(vm, realm, &question, Continuation::Access(request));
    }

    pub(super) fn realm(&self) -> Gc<Realm> {
        self.realm
    }

    pub(super) fn answered(self, vm: &Vm, answer: Answer) {
        let access = answer
            .ok()
            .and_then(|answer| PlatformKeySystem::from_answer(&answer))
            .and_then(|implementation| {
                // 3. For each value in supportedConfigurations:
                self.supported_configurations
                    .iter()
                    .find_map(|candidate_configuration| {
                        // 1. Let candidate configuration be the value.
                        // 2. Let supported configuration be the result of executing the Get Supported Configuration
                        //    algorithm on implementation, candidate configuration, and origin.
                        let supported_configuration =
                            get_supported_configuration(&implementation, candidate_configuration, &self.origin)?
                                .configuration?;

                        // 3. If supported configuration is not NotSupported, run the following steps:
                        //     1. Let access be a new MediaKeySystemAccess object, and initialize it.
                        Some(MediaKeySystemAccess::create(
                            vm,
                            self.key_system.clone(),
                            supported_configuration,
                            implementation.clone(),
                        ))
                    })
            });
        match self.answer {
            AccessAnswer::Promise(promise) => match access {
                // 2. Resolve promise with access and abort the parallel steps of this algorithm.
                Some(access) => promise.resolve(vm, access),
                // 4. Reject promise with a NotSupportedError.
                None => promise.reject_with_exception(
                    vm,
                    Exception::dom(
                        "NotSupportedError",
                        "The key system is not supported, or none of the configurations is",
                    ),
                ),
            },
            AccessAnswer::DecodingInfo(decoding_info) => resolve_decoding_info(vm, &decoding_info, access),
        }
    }
}
