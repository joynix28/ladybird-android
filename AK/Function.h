/*
 * Copyright (c) 2018-2023, Andreas Kling <andreas@ladybird.org>
 * Copyright (c) 2021, Gunnar Beutner <gbeutner@serenityos.org>
 * Copyright (c) 2025, Andrew Kaster <andrew@ladybird.org>
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Assertions.h>
#include <AK/Atomic.h>
#include <AK/BitCast.h>
#include <AK/Noncopyable.h>
#include <AK/ScopeGuard.h>
#include <AK/StdLibExtras.h>
#include <AK/TypeCasts.h>
#include <AK/Types.h>
#include <AK/kmalloc.h>

// The runtime of Objective-C blocks.
extern "C" void* _Block_copy(void const*);
extern "C" void _Block_release(void const*);

namespace AK {

// These annotations are used to avoid capturing a variable with local storage in a lambda that outlives it
#if defined(AK_COMPILER_CLANG)
#    define ESCAPING [[clang::annotate("serenity::escaping")]]
// FIXME: When we get C++23, change this to be applied to the lambda directly instead of to the types of its captures
#    define IGNORE_USE_IN_ESCAPING_LAMBDA [[clang::annotate("serenity::ignore_use_in_escaping_lambda")]]
#else
#    define ESCAPING
#    define IGNORE_USE_IN_ESCAPING_LAMBDA
#endif

namespace Detail {

// An Objective-C block as an object like any other callable. It owns a copy of the block, as the block itself may be on
// the stack of whoever made it.
template<typename Block>
class OwnedBlock {
    AK_MAKE_NONCOPYABLE(OwnedBlock);

public:
#if defined(AK_HAS_OBJC_ARC)
    explicit OwnedBlock(Block block)
        : m_block(block)
    {
    }

    ~OwnedBlock() = default;
#else
    explicit OwnedBlock(Block block)
        : m_block(reinterpret_cast<Block>(_Block_copy(block)))
    {
    }

    ~OwnedBlock()
    {
        if (m_block)
            _Block_release(m_block);
    }
#endif

    OwnedBlock(OwnedBlock&& other)
        : m_block(exchange(other.m_block, nullptr))
    {
    }

    template<typename... Args>
    decltype(auto) operator()(Args&&... args)
    {
        return m_block(forward<Args>(args)...);
    }

private:
    Block m_block;
};

}

template<typename>
class Function;

template<typename F>
inline constexpr bool IsFunctionPointer = (IsPointer<F> && IsFunction<RemovePointer<F>>);

// Not a function pointer, and not an lvalue reference.
template<typename F>
inline constexpr bool IsFunctionObject = (!IsFunctionPointer<F> && IsRvalueReference<F&&>);

// Owns something that can be called, and hides its type. Small callables are stored in place, larger ones on the heap.
template<typename Out, typename... In>
class Function<Out(In...)> {
    AK_MAKE_NONCOPYABLE(Function);

public:
    AK_ALLOC_WITH_KMALLOC_PARTITION(HeapPartition::Callable);

    using FunctionType = Out(In...);
    using ReturnType = Out;

    Function() = default;

    Function(nullptr_t)
    {
    }

    template<typename CallableType>
    Function(CallableType&& callable)
    requires((IsFunctionObject<CallableType> && IsCallableWithArguments<CallableType, Out, In...> && !IsSame<RemoveCVReference<CallableType>, Function>))
    {
        store(forward<CallableType>(callable));
    }

    template<typename PointerType>
    Function(PointerType pointer)
    requires((IsFunctionPointer<PointerType> && IsCallableWithArguments<RemovePointer<PointerType>, Out, In...> && !IsSame<RemoveCVReference<PointerType>, Function>))
    {
        store_pointer(pointer);
    }

    template<typename BlockType>
    Function(BlockType block)
    requires((IsBlockClosure<BlockType> && IsCallableWithArguments<BlockType, Out, In...>))
    {
        store(Detail::OwnedBlock<BlockType> { block });
    }

    Function(Function&& other)
    {
        take_from(other);
    }

    ~Function()
    {
        // NB: A callable that destroys the function it is in would go on without what it captured.
        VERIFY(m_running_call_count == 0);
        destroy_callable();
    }

    template<typename CallableType>
    Function& operator=(CallableType&& callable)
    requires((IsFunctionObject<CallableType> && IsCallableWithArguments<CallableType, Out, In...>))
    {
        clear();
        store(forward<CallableType>(callable));
        return *this;
    }

    template<typename PointerType>
    Function& operator=(PointerType pointer)
    requires((IsFunctionPointer<PointerType> && IsCallableWithArguments<RemovePointer<PointerType>, Out, In...>))
    {
        clear();
        store_pointer(pointer);
        return *this;
    }

    template<typename BlockType>
    Function& operator=(BlockType&& block)
    requires((IsBlockClosure<BlockType> && IsCallableWithArguments<BlockType, Out, In...>))
    {
        clear();
        store(Detail::OwnedBlock<RemoveCVReference<BlockType>> { block });
        return *this;
    }

    Function& operator=(nullptr_t)
    {
        clear();
        return *this;
    }

    Function& operator=(Function&& other)
    {
        if (this != &other) {
            clear();
            take_from(other);
        }
        return *this;
    }

    explicit operator bool() const { return m_operations != nullptr; }

    // NB: This is const, and a callable may change what it captured nevertheless.
    Out operator()(In... in) const
    {
        VERIFY(m_operations);
        ++m_running_call_count;
        ScopeGuard end_call = [this] {
            if (--m_running_call_count == 0 && m_should_clear_after_calls)
                const_cast<Function&>(*this).destroy_callable();
        };
        return m_operations->call(const_cast<u8*>(m_storage), forward<In>(in)...);
    }

private:
    // What there is to do with a callable, for whoever does not know its type. All of them take the storage it is in.
    struct Operations {
        Out (*call)(void* storage, In...);
        // Leaves nothing that is to be destroyed in the storage that it moves the callable from.
        void (*move_to)(void* storage, void* other_storage);
        void (*destroy)(void* storage);
    };

    template<typename Callable>
    struct HeapCallable {
        AK_ALLOC_WITH_KMALLOC_PARTITION(HeapPartition::Callable);

    public:
        Callable callable;
    };

    static constexpr size_t storage_alignment = alignof(void*);
    // This is enough for most of the lambdas that there are.
    static constexpr size_t storage_size = 3 * sizeof(void*);

    template<typename Callable>
    static constexpr bool fits_in_storage = sizeof(Callable) <= storage_size && alignof(Callable) <= storage_alignment;

    template<typename Callable>
    static constexpr Operations operations_in_storage {
        .call = [](void* storage, In... in) -> Out {
            return (*static_cast<Callable*>(storage))(forward<In>(in)...);
        },
        .move_to = [](void* storage, void* other_storage) {
            auto& callable = *static_cast<Callable*>(storage);
            new (other_storage) Callable(move(callable));
            callable.~Callable();
        },
        .destroy = [](void* storage) {
            static_cast<Callable*>(storage)->~Callable();
        },
    };

    template<typename Callable>
    static constexpr Operations operations_on_heap {
        .call = [](void* storage, In... in) -> Out {
            return (*static_cast<HeapCallable<Callable>**>(storage))->callable(forward<In>(in)...);
        },
        .move_to = [](void* storage, void* other_storage) {
            new (other_storage) HeapCallable<Callable>*(*static_cast<HeapCallable<Callable>**>(storage));
        },
        .destroy = [](void* storage) {
            delete *static_cast<HeapCallable<Callable>**>(storage);
        },
    };

    template<typename CallableType>
    void store(CallableType&& callable)
    {
        // NB: The callable that this replaces would still be in use.
        VERIFY(m_running_call_count == 0);
        using Callable = RemoveCVReference<CallableType>;
        if constexpr (fits_in_storage<Callable>) {
            new (m_storage) Callable(forward<CallableType>(callable));
            m_operations = &operations_in_storage<Callable>;
        } else {
            new (m_storage) HeapCallable<Callable>*(new HeapCallable<Callable> { forward<CallableType>(callable) });
            m_operations = &operations_on_heap<Callable>;
        }
    }

    template<typename PointerType>
    void store_pointer(PointerType pointer)
    {
        if (pointer)
            store(move(pointer));
    }

    void take_from(Function& other)
    {
        VERIFY(m_running_call_count == 0 && other.m_running_call_count == 0);
        m_operations = exchange(other.m_operations, nullptr);
        if (m_operations)
            m_operations->move_to(other.m_storage, m_storage);
    }

    // A callable that clears the function it is in stays until it has returned.
    void clear()
    {
        if (m_running_call_count > 0)
            m_should_clear_after_calls = true;
        else
            destroy_callable();
    }

    void destroy_callable()
    {
        m_should_clear_after_calls = false;
        if (auto const* operations = exchange(m_operations, nullptr))
            operations->destroy(m_storage);
    }

    Operations const* m_operations { nullptr };
    alignas(storage_alignment) u8 m_storage[storage_size];
    mutable Atomic<u16> m_running_call_count { 0 };
    bool m_should_clear_after_calls { false };
};

}

#if USING_AK_GLOBALLY
using AK::Function;
using AK::IsCallableWithArguments;
#endif
