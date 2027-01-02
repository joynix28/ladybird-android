/*
 * Copyright (c) 2026-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Error.h>
#include <AK/HashTable.h>
#include <AK/String.h>
#include <AK/StringView.h>
#include <LibWebView/Forward.h>

namespace WebView::ExtensionBrowsingData {

void remove(Extension const&, StringView options_json, ExtensionAPIReply);

// Removes everything that the sites with these hosts left in the session.
ErrorOr<void> remove_site_data(BrowsingSession&, HashTable<String> const& hosts);

// Removes what sites kept since a time, except for some sites and everything that is a part of them.
ErrorOr<void> remove_site_data_except(BrowsingSession&, UnixDateTime since, Vector<String> const& kept_sites);

}
