/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#ifdef USE_ANDROID_HARDWARE_BUFFERS

#    include <AK/AtomicRefCounted.h>
#    include <AK/Error.h>
#    include <AK/Noncopyable.h>
#    include <AK/NonnullRefPtr.h>
#    include <LibGfx/Size.h>
#    include <LibIPC/File.h>
#    include <LibIPC/Forward.h>

struct AHardwareBuffer;

namespace Gfx {

// Memory of the system that the GPU paints into, and that the system puts on the screen as it is. Its pixels have red first
// and alpha last.
class AndroidHardwareBuffer final : public AtomicRefCounted<AndroidHardwareBuffer> {
    AK_MAKE_NONCOPYABLE(AndroidHardwareBuffer);
    AK_MAKE_NONMOVABLE(AndroidHardwareBuffer);

public:
    static ErrorOr<NonnullRefPtr<AndroidHardwareBuffer>> create(IntSize);
    // Takes over the reference to the buffer.
    static NonnullRefPtr<AndroidHardwareBuffer> adopt(AHardwareBuffer&, IntSize);
    ~AndroidHardwareBuffer();

    AHardwareBuffer* buffer() const { return m_buffer; }
    IntSize size() const { return m_size; }

private:
    AndroidHardwareBuffer(AHardwareBuffer&, IntSize);

    AHardwareBuffer* m_buffer { nullptr };
    IntSize m_size;
};

// A buffer on its way to another process.
//
// NB: The system only hands a buffer over through a socket, in a form of its own. So this is a socket with the buffer in it,
//     which the process that wants the buffer takes out. The processes in between only pass the socket on.
struct AndroidHardwareBufferHandle {
    IPC::File socket;
    IntSize size;

    static ErrorOr<AndroidHardwareBufferHandle> create(AndroidHardwareBuffer const&);
    // Each handle can only be opened once, by whoever it is for.
    ErrorOr<NonnullRefPtr<AndroidHardwareBuffer>> open() const;
};

}

namespace IPC {

template<>
ErrorOr<void> encode(Encoder&, Gfx::AndroidHardwareBufferHandle const&);

template<>
ErrorOr<Gfx::AndroidHardwareBufferHandle> decode(Decoder&);

}

#endif
