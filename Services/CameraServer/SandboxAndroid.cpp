/*
 * Copyright (c) 2027-present, joynix28.
 * Copyright (c) 2026-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <CameraServer/Sandbox.h>

namespace CameraServer {

// FIXME: Confine the process. Its devices are behind the services of Android, which it reaches through Binder, so it has
//        the sandbox of the application until a policy for that exists.
ErrorOr<void> apply_sandbox(StringView)
{
    return {};
}

}
