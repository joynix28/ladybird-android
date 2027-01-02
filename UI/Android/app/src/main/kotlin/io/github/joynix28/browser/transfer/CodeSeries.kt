// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.BitSet
import java.util.Random

/**
 * Something that is cut into codes, which the camera of another device reads from the screen.
 *
 * The first codes are its parts, one after another. Those after them are mixes of about half of the parts each. So no code has to come
 * back that the camera missed: any other one makes up for it, and the other device needs hardly more codes than there are parts.
 */
class CodeSeries private constructor(private val id: Int, private val size: Int, private val parts: List<ByteArray>) {
    val partCount: Int get() = parts.size

    /** What the code with this number holds. There is no last one. */
    fun code(index: Int): ByteArray {
        val content = ByteArray(PART_SIZE)
        mixOf(id, index, parts.size).forEach { content.mixWith(parts[it]) }
        return ByteBuffer.allocate(HEADER_SIZE + PART_SIZE).put(NAME).putInt(id).putInt(size).putInt(index).put(content).array()
    }

    companion object {
        /** NB: The camera of another phone still reads codes of this size from a screen in a hand. They can hold more. */
        internal const val PART_SIZE = 640
        internal val NAME = "LGN1".encodeToByteArray()
        internal val HEADER_SIZE = NAME.size + 3 * Int.SIZE_BYTES

        /** NB: This takes about a minute to film. More is for a file. */
        const val MAXIMUM_SIZE = 320 * 1024

        /** Returns null if there is too much for the camera. */
        fun of(content: ByteArray, random: Random = SecureRandom()): CodeSeries? {
            if (content.isEmpty() || content.size > MAXIMUM_SIZE) return null
            return CodeSeries(random.nextInt(), content.size, content.asList().chunked(PART_SIZE) { it.toByteArray().copyOf(PART_SIZE) })
        }

        internal fun partCountOf(size: Int): Int = (size + PART_SIZE - 1) / PART_SIZE

        /** The parts that a code is a mix of. Both devices have to come to the same ones, so this never changes. */
        internal fun mixOf(id: Int, index: Int, partCount: Int): BitSet {
            val mix = BitSet(partCount)
            if (index < partCount) return mix.apply { set(index) }
            // NB: The numbers that follow a seed look alike for seeds that do, hence the multiplication.
            val random = Random(((id.toLong() shl Int.SIZE_BITS) or index.toLong()) * -0x61c8864680b583ebL)
            for (part in 0 until partCount) if (random.nextBoolean()) mix.set(part)
            return mix.apply { if (isEmpty) set(index % partCount) }
        }
    }
}

/** Puts together what a [CodeSeries] was made from, in whatever order the camera sees its codes. */
class CodeCollector {
    /** A mix of parts, and what it comes to. */
    private class Mix(val parts: BitSet, val content: ByteArray)

    private var id = 0
    private var size = 0

    /** For each part a mix that begins with it, as soon as there is one. */
    private var mixes = emptyArray<Mix?>()

    /** How many of the codes so far said something new. */
    var found = 0
        private set

    /** How many of those it takes, or 0 as long as there was none. */
    val needed: Int get() = mixes.size

    /** Returns what the series was made from as soon as the codes so far are enough, and null before. */
    fun add(code: ByteArray): ByteArray? {
        if (code.size != CodeSeries.HEADER_SIZE + CodeSeries.PART_SIZE || !code.copyOf(CodeSeries.NAME.size).contentEquals(CodeSeries.NAME)) return null
        val reader = ByteBuffer.wrap(code, CodeSeries.NAME.size, code.size - CodeSeries.NAME.size)
        val (itsId, itsSize, index) = try {
            Triple(reader.getInt(), reader.getInt(), reader.getInt())
        } catch (_: BufferUnderflowException) {
            return null
        }
        if (itsSize !in 1..CodeSeries.MAXIMUM_SIZE || index < 0) return null
        if (itsId != id || itsSize != size || mixes.isEmpty()) {
            id = itsId
            size = itsSize
            mixes = arrayOfNulls(CodeSeries.partCountOf(itsSize))
            found = 0
        }
        take(Mix(CodeSeries.mixOf(id, index, mixes.size), code.copyOfRange(CodeSeries.HEADER_SIZE, code.size)))
        return if (found == mixes.size) solve() else null
    }

    /** Takes from a mix what is known, until it begins with a part that none of the others begins with. */
    private fun take(mix: Mix) {
        var first = mix.parts.nextSetBit(0)
        while (first >= 0) {
            val known = mixes[first]
            if (known == null) {
                mixes[first] = mix
                found++
                return
            }
            mix.parts.xor(known.parts)
            mix.content.mixWith(known.content)
            first = mix.parts.nextSetBit(first)
        }
    }

    /** NB: The last mix is a part already, and each one before only has parts after its own. */
    private fun solve(): ByteArray {
        val parts = mixes.requireNoNulls()
        for (index in parts.indices.reversed()) {
            val mix = parts[index]
            var other = mix.parts.nextSetBit(index + 1)
            while (other >= 0) {
                mix.content.mixWith(parts[other].content)
                mix.parts.clear(other)
                other = mix.parts.nextSetBit(other + 1)
            }
        }
        return ByteArray(size) { parts[it / CodeSeries.PART_SIZE].content[it % CodeSeries.PART_SIZE] }
    }
}

private fun ByteArray.mixWith(other: ByteArray) {
    for (index in indices) this[index] = (this[index].toInt() xor other[index].toInt()).toByte()
}

private inline fun BitSet.forEach(action: (Int) -> Unit) {
    var next = nextSetBit(0)
    while (next >= 0) {
        action(next)
        next = nextSetBit(next + 1)
    }
}
