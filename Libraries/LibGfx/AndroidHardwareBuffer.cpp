/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <LibGfx/AndroidHardwareBuffer.h>

#ifdef USE_ANDROID_HARDWARE_BUFFERS

#    include <AK/ScopeGuard.h>
#    include <LibIPC/Decoder.h>
#    include <LibIPC/Encoder.h>
#    include <android/hardware_buffer.h>
#    include <errno.h>
#    include <sys/socket.h>
#    include <unistd.h>

namespace Gfx {

static constexpr u64 usage_of_frames = AHARDWAREBUFFER_USAGE_GPU_FRAMEBUFFER | AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE | AHARDWAREBUFFER_USAGE_COMPOSER_OVERLAY;

AndroidHardwareBuffer::AndroidHardwareBuffer(AHardwareBuffer& buffer, IntSize size)
    : m_buffer(&buffer)
    , m_size(size)
{
}

AndroidHardwareBuffer::~AndroidHardwareBuffer()
{
    AHardwareBuffer_release(m_buffer);
}

NonnullRefPtr<AndroidHardwareBuffer> AndroidHardwareBuffer::adopt(AHardwareBuffer& buffer, IntSize size)
{
    return adopt_ref(*new AndroidHardwareBuffer(buffer, size));
}

ErrorOr<NonnullRefPtr<AndroidHardwareBuffer>> AndroidHardwareBuffer::create(IntSize size)
{
    if (size.is_empty())
        return Error::from_string_literal("A hardware buffer cannot be empty");
    AHardwareBuffer_Desc description {};
    description.width = static_cast<u32>(size.width());
    description.height = static_cast<u32>(size.height());
    description.layers = 1;
    description.format = AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM;
    description.usage = usage_of_frames;
    AHardwareBuffer* buffer = nullptr;
    if (auto result = AHardwareBuffer_allocate(&description, &buffer); result != 0 || !buffer)
        return Error::from_errno(result < 0 ? -result : ENOMEM);
    return adopt(*buffer, size);
}

ErrorOr<AndroidHardwareBufferHandle> AndroidHardwareBufferHandle::create(AndroidHardwareBuffer const& buffer)
{
    int sockets[2] = { -1, -1 };
    if (socketpair(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0, sockets) < 0)
        return Error::from_errno(errno);
    auto receiving_end = IPC::File::adopt_fd(sockets[1]);
    // NB: What was sent stays in the socket for the receiver after the sender closed its end.
    ScopeGuard close_sending_end = [&] { close(sockets[0]); };
    if (auto result = AHardwareBuffer_sendHandleToUnixSocket(buffer.buffer(), sockets[0]); result != 0)
        return Error::from_errno(result < 0 ? -result : EIO);
    return AndroidHardwareBufferHandle { .socket = move(receiving_end), .size = buffer.size() };
}

ErrorOr<NonnullRefPtr<AndroidHardwareBuffer>> AndroidHardwareBufferHandle::open() const
{
    AHardwareBuffer* buffer = nullptr;
    if (auto result = AHardwareBuffer_recvHandleFromUnixSocket(socket.fd(), &buffer); result != 0 || !buffer)
        return Error::from_errno(result < 0 ? -result : EIO);
    auto received = AndroidHardwareBuffer::adopt(*buffer, size);
    // NB: The sender says how large the buffer is, and a sender that lies must not get anyone to read past its end.
    AHardwareBuffer_Desc description {};
    AHardwareBuffer_describe(buffer, &description);
    if (description.width != static_cast<u32>(size.width()) || description.height != static_cast<u32>(size.height()) || description.format != AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM)
        return Error::from_string_literal("The hardware buffer is another one than announced");
    return received;
}

}

namespace IPC {

template<>
ErrorOr<void> encode(Encoder& encoder, Gfx::AndroidHardwareBufferHandle const& handle)
{
    TRY(encoder.encode(TRY(handle.socket.clone())));
    return encoder.encode(handle.size);
}

template<>
ErrorOr<Gfx::AndroidHardwareBufferHandle> decode(Decoder& decoder)
{
    auto socket = TRY(decoder.decode<IPC::File>());
    auto size = TRY(decoder.decode<Gfx::IntSize>());
    return Gfx::AndroidHardwareBufferHandle { .socket = move(socket), .size = size };
}

}

#endif
