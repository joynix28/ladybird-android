/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/String.h>
#include <LibGC/Function.h>
#include <LibGC/Heap.h>
#include <LibWeb/DOM/Document.h>
#include <LibWeb/HTML/Window.h>
#include <LibWeb/Page/Page.h>

// What the Encrypted Media Extensions in Bindings/Rust/src/encrypted_media_extensions ask the page for: The application
// holds the key systems of the platform, so each request goes there as it is, and so does its answer on the way back.

namespace Web::EncryptedMediaExtensions {

extern "C" {
// Called from Bindings/Rust/src/encrypted_media_extensions/host.rs.
void encrypted_media_ask_application(HTML::Window*, ReadonlyBytes request, GC::Cell*, void (*steps)(void*, ReadonlyBytes answer));
}

void encrypted_media_ask_application(HTML::Window* window, ReadonlyBytes request, GC::Cell* cell, void (*steps)(void*, ReadonlyBytes))
{
    auto callback = GC::create_function(GC::Heap::the(), GC::captures(GC::Ref { *cell }, steps), [](auto& cell, auto& steps, String const& answer) {
        steps(cell.ptr(), answer.bytes());
    });
    window->page().client().page_did_request_media_keys(window->associated_document().id(), MUST(String::from_utf8(StringView { request })), callback);
}

}
