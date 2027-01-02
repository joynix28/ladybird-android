/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <VideoDecoderServer/Sandbox.h>

namespace VideoDecoderServer {

// FIXME: Confine the process. The decoders and the key systems are behind the services of Android, which it reaches
//        through Binder and with libraries of the manufacturer, so it has the sandbox of the application until a policy for
//        that exists. It decodes nothing by itself: what reads the media is in the processes of those services.
ErrorOr<void> restrict_filesystem(bool)
{
    return {};
}

ErrorOr<void> apply_sandbox(StringView)
{
    return {};
}

}
