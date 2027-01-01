/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/AtomicRefCounted.h>
#include <AK/ScopeGuard.h>
#include <AudioServer/PlatformAudio.h>
#include <LibCore/EventLoop.h>
#include <Services/BinderThreadPool.h>

#include <aaudio/AAudio.h>
#include <string.h>
#include <time.h>

namespace Audio {

// The rate that the audio of Android runs at on nearly every device, so that nothing has to be converted.
static constexpr i32 CAPTURE_SAMPLE_RATE = 48'000;

static Error error_from_result(StringView operation, aaudio_result_t result)
{
    auto const* text = AAudio_convertResultToText(result);
    warnln("AAudio: {} failed: {}", operation, StringView { text, strlen(text) });
    return Error::from_errno(EIO);
}

// Captures from the microphone that Android routes to, which is the one of a headset if there is one.
class RecordStreamAAudio final : public RecordStream {
public:
    static ErrorOr<NonnullRefPtr<RecordStreamAAudio>> open(u32 channel_count, RecordCallback callback)
    {
        AAudioStreamBuilder* builder = nullptr;
        if (auto result = AAudio_createStreamBuilder(&builder); result != AAUDIO_OK)
            return error_from_result("Creating a stream builder"sv, result);
        ScopeGuard delete_builder = [&] { AAudioStreamBuilder_delete(builder); };

        auto shared = adopt_ref(*new Shared { move(callback), Core::EventLoop::current() });
        AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_INPUT);
        AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
        // Android takes the echo of the speaker out of what a stream for communication captures.
        AAudioStreamBuilder_setInputPreset(builder, AAUDIO_INPUT_PRESET_VOICE_COMMUNICATION);
        AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
        AAudioStreamBuilder_setSampleRate(builder, CAPTURE_SAMPLE_RATE);
        AAudioStreamBuilder_setChannelCount(builder, static_cast<i32>(channel_count));
        AAudioStreamBuilder_setDataCallback(builder, did_capture, shared.ptr());
        AAudioStreamBuilder_setErrorCallback(builder, did_lose_device, shared.ptr());

        AAudioStream* stream = nullptr;
        if (auto result = AAudioStreamBuilder_openStream(builder, &stream); result != AAUDIO_OK)
            return error_from_result("Opening the microphone"sv, result);

        auto record_stream = adopt_ref(*new RecordStreamAAudio(stream, move(shared)));
        if (auto result = AAudioStream_requestStart(stream); result != AAUDIO_OK)
            return error_from_result("Starting to capture"sv, result);
        return record_stream;
    }

    virtual ~RecordStreamAAudio() override
    {
        m_shared->owner = nullptr;
        // NB: Neither callback runs any more once the stream is closed.
        AAudioStream_requestStop(m_stream);
        AAudioStream_close(m_stream);
    }

    virtual SampleSpecification const& sample_specification() const override { return m_shared->specification; }

private:
    // What the callbacks, which AAudio runs on threads of its own, have to do with.
    struct Shared : public AtomicRefCounted<Shared> {
        Shared(RecordCallback callback, Core::EventLoop& event_loop)
            : callback(move(callback))
            , event_loop(event_loop)
        {
        }

        RecordCallback callback;
        SampleSpecification specification;
        Core::EventLoop& event_loop;
        // Only the thread that created the stream looks at this.
        RecordStreamAAudio* owner { nullptr };
    };

    RecordStreamAAudio(AAudioStream* stream, NonnullRefPtr<Shared> shared)
        : m_stream(stream)
        , m_shared(move(shared))
    {
        auto channel_map = AAudioStream_getChannelCount(stream) == 1 ? ChannelMap::mono() : ChannelMap::stereo();
        m_shared->specification = SampleSpecification { static_cast<u32>(AAudioStream_getSampleRate(stream)), channel_map };
        m_shared->owner = this;
    }

    static MonotonicTime capture_time_of_next_frame(AAudioStream* stream, u32 sample_rate)
    {
        i64 frame = 0;
        i64 time_in_nanoseconds = 0;
        if (AAudioStream_getTimestamp(stream, CLOCK_MONOTONIC, &frame, &time_in_nanoseconds) != AAUDIO_OK)
            return MonotonicTime::now();
        auto frames_since = AAudioStream_getFramesRead(stream) - frame;
        auto now = MonotonicTime::now();
        return now + AK::Duration::from_nanoseconds(time_in_nanoseconds - now.nanoseconds() + frames_since * 1'000'000'000 / sample_rate);
    }

    static aaudio_data_callback_result_t did_capture(AAudioStream* stream, void* user_data, void* samples, i32 frame_count)
    {
        auto& shared = *static_cast<Shared*>(user_data);
        auto byte_count = static_cast<size_t>(max(0, frame_count)) * shared.specification.channel_count() * sizeof(float);
        if (byte_count > 0)
            shared.callback({ samples, byte_count }, shared.specification, capture_time_of_next_frame(stream, shared.specification.sample_rate()));
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }

    static void did_lose_device(AAudioStream*, void* user_data, aaudio_result_t)
    {
        NonnullRefPtr<Shared> shared = *static_cast<Shared*>(user_data);
        auto& event_loop = shared->event_loop;
        event_loop.deferred_invoke([shared = move(shared)] {
            if (shared->owner && shared->owner->on_capture_lost)
                shared->owner->on_capture_lost();
        });
    }

    AAudioStream* m_stream { nullptr };
    NonnullRefPtr<Shared> m_shared;
};

NonnullRefPtr<RecordStream::CreatePromise> create_platform_record_stream(SampleSpecification const& specification, u32, StringView, RecordStream::RecordCallback callback)
{
    start_binder_thread_pool();
    auto stream = RecordStreamAAudio::open(specification.channel_count() == 1 ? 1 : 2, move(callback));
    if (stream.is_error())
        return RecordStream::CreatePromise::rejected(stream.release_error());
    return RecordStream::CreatePromise::resolved(stream.release_value());
}

// Android decides itself which microphone and which speaker are in use, and a page needs to know that there are some.
void watch_platform_audio_devices(AudioDeviceListCallback on_device_list)
{
    AudioDeviceEnumeration devices;
    devices.inputs.append({ .dom_device_id = "default"sv, .label = "Microphone"sv, .group_id = "phone"sv, .sample_rate_hz = CAPTURE_SAMPLE_RATE, .channel_count = 1, .is_default = true });
    devices.outputs.append({ .dom_device_id = "default"sv, .label = "Speaker"sv, .group_id = "phone"sv, .sample_rate_hz = CAPTURE_SAMPLE_RATE, .channel_count = 2, .is_default = true });
    on_device_list(move(devices));
}

}
