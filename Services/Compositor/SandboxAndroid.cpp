/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <Compositor/Sandbox.h>

namespace Compositor {

// FIXME: Confine the process. GPU drivers of Android each reach devices and services of their own, so it has the sandbox
//        of the application until a policy for them exists.
ErrorOr<void> restrict_filesystem(StringView)
{
    return {};
}

ErrorOr<void> apply_sandbox(StringView, StringView, StringView)
{
    return {};
}

}
