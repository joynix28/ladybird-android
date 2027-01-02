/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Function.h>
#include <AK/JsonArray.h>
#include <AK/Optional.h>
#include <AK/String.h>
#include <LibWebView/Forward.h>

namespace WebView {

// These are for the application, for a user who moves to another device or browser. Both take the secret that opens the
// vault, which the application only has right after the system verified the user.
//
// Each passkey is an object with the members that it has in the Credential Exchange Format of the FIDO Alliance: credentialId,
// rpId, username, userDisplayName, userHandle and key, which is the private key in PKCS #8. Bytes are in Base64url.
// https://fidoalliance.org/specs/cx/cxf-v1.0-ps-20250814.html#sctn-passkey

// Gives all passkeys, or nothing if the secret is not the right one.
WEBVIEW_API void export_passkeys(String secret, Function<void(Optional<JsonArray>)> on_complete);

// Adds passkeys, and gives how many of them the browser has now, or nothing if the secret is not the right one. One that the
// browser cannot sign with is left out.
WEBVIEW_API void import_passkeys(String secret, JsonArray passkeys, Function<void(Optional<size_t>)> on_complete);

}
