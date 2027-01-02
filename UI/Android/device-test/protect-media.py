#!/usr/bin/env python3
# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Encrypts a fragmented MP4 file of one track with Common Encryption (ISO/IEC 23001-7), for the tests of protected media.

    ffmpeg -i film.mp4 -map 0:v -c copy -movflags +frag_keyframe+empty_moov+default_base_moof video.mp4
    protect-media.py video.mp4 protected-video.mp4 --key-id 00..0f --key 10..1f
"""

import argparse
import struct
from pathlib import Path

from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

# Any key system reads the boxes of this one, which only name the keys.
COMMON_SYSTEM = bytes.fromhex("1077efecc0b24d02ace33c1e52e2fb4b")
CONTAINERS = {b"moov", b"trak", b"mdia", b"minf", b"stbl", b"moof", b"traf", b"mvex"}
VISUAL_ENTRY_SIZE, AUDIO_ENTRY_SIZE = 78, 28


def boxes(data: bytes) -> list[tuple[bytes, bytes]]:
    """The types and contents of the boxes that follow one another."""
    result, start = [], 0
    while start < len(data):
        size, kind = struct.unpack_from(">I4s", data, start)
        assert 8 <= size <= len(data) - start, "The file is cut short, or has boxes of 64 bits"
        result.append((kind, data[start + 8 : start + size]))
        start += size
    return result


def box(kind: bytes, *parts: bytes) -> bytes:
    content = b"".join(parts)
    return struct.pack(">I4s", len(content) + 8, kind) + content


def full_box(kind: bytes, version: int, flags: int, *parts: bytes) -> bytes:
    return box(kind, struct.pack(">I", version << 24 | flags), *parts)


def protect_header(kind: bytes, content: bytes, key_id: bytes) -> bytes:
    """Says in the header of the file that the track is encrypted, and with which key."""
    if kind == b"stsd":
        ((entry, description),) = boxes(content[8:])
        is_video = entry in (b"avc1", b"hvc1", b"hev1", b"vp09", b"av01")
        information = box(
            b"sinf",
            box(b"frma", entry),
            full_box(b"schm", 0, 0, b"cenc", struct.pack(">I", 0x10000)),
            box(b"schi", full_box(b"tenc", 0, 0, bytes([0, 0, 1, 8]), key_id)),
        )
        return box(kind, content[:8], box(b"encv" if is_video else b"enca", description, information))
    if kind in CONTAINERS:
        content = b"".join(protect_header(*child, key_id) for child in boxes(content))
    if kind == b"moov":
        content += full_box(b"pssh", 1, 0, COMMON_SYSTEM, struct.pack(">I", 1), key_id, struct.pack(">I", 0))
    return box(kind, content)


def sample_sizes(track_header: bytes, run: bytes) -> list[int]:
    flags, count = struct.unpack_from(">II", run)
    position = 8 + (4 if flags & 0x1 else 0) + (4 if flags & 0x4 else 0)
    if not flags & 0x200:
        # The fields of the track's header that come before the default size depend on its flags.
        header_flags = struct.unpack_from(">I", track_header)[0]
        offset = 8 + sum(size for bit, size in ((0x1, 8), (0x2, 4), (0x8, 4)) if header_flags & bit)
        return [struct.unpack_from(">I", track_header, offset)[0]] * count
    field_count = sum(1 for bit in (0x100, 0x200, 0x400, 0x800) if flags & bit)
    first = position + (4 if flags & 0x100 else 0)
    return [struct.unpack_from(">I", run, first + index * field_count * 4)[0] for index in range(count)]


def parts_of_frame(frame: bytes) -> list[tuple[int, int]]:
    """How many bytes of a frame of H.264 stay as they are, and how many after them are encrypted, in turn."""
    parts, clear, start = [], 0, 0
    while start < len(frame):
        size = struct.unpack_from(">I", frame, start)[0] + 4
        is_slice = frame[start + 4] & 0x1F in (1, 5)
        encrypted = (size - 100) // 16 * 16 if is_slice and size > 116 else 0
        clear += size - encrypted
        if encrypted:
            parts.append((clear, encrypted))
            clear = 0
        start += size
    return parts + ([(clear, 0)] if clear else [])


def protect_fragment(fragment: bytes, media: bytes, is_video: bool, key: bytes, next_vector: int) -> tuple[bytes, int]:
    children = dict(boxes(fragment))
    track = boxes(children[b"traf"])
    fields = dict(track)
    sizes = sample_sizes(fields[b"tfhd"], fields[b"trun"])

    encrypted, entries, start = b"", [], 0
    for size in sizes:
        sample = media[start : start + size]
        start += size
        vector = struct.pack(">Q", next_vector)
        next_vector += 1
        cipher = Cipher(algorithms.AES(key), modes.CTR(vector + bytes(8))).encryptor()
        entry = vector
        if is_video:
            parts = parts_of_frame(sample)
            position, result = 0, b""
            for clear_size, encrypted_size in parts:
                result += sample[position : position + clear_size]
                position += clear_size
                result += cipher.update(sample[position : position + encrypted_size])
                position += encrypted_size
            entry += struct.pack(">H", len(parts)) + b"".join(struct.pack(">HI", *part) for part in parts)
            encrypted += result
        else:
            encrypted += cipher.update(sample)
        entries.append(entry)
    assert start == len(media), "The fragment has more than one run of samples"

    sizes_box = full_box(b"saiz", 0, 0, struct.pack(">BI", 0, len(entries)), bytes(len(entry) for entry in entries))
    samples_box = full_box(b"senc", 0, 2 if is_video else 0, struct.pack(">I", len(entries)), *entries)
    offsets_size = 20
    header = box(b"mfhd", children[b"mfhd"])
    rest = b"".join(box(kind, content) for kind, content in track)
    added_size = len(sizes_box) + offsets_size + len(samples_box)
    # Both offsets count from the start of the fragment.
    run = bytearray(fields[b"trun"])
    struct.pack_into(">i", run, 8, struct.unpack_from(">i", run, 8)[0] + added_size)
    rest = rest.replace(box(b"trun", fields[b"trun"]), box(b"trun", bytes(run)))
    first_entry = 8 + len(header) + 8 + len(rest) + len(sizes_box) + offsets_size + 16
    offsets_box = full_box(b"saio", 0, 0, struct.pack(">II", 1, first_entry))
    assert len(offsets_box) == offsets_size
    fragment = box(b"moof", header, box(b"traf", rest, sizes_box, offsets_box, samples_box))
    return fragment + box(b"mdat", encrypted), next_vector


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--key-id", type=bytes.fromhex, required=True)
    parser.add_argument("--key", type=bytes.fromhex, required=True)
    options = parser.parse_args()

    result, next_vector, fragment = b"", 1, b""
    is_video = False
    for kind, content in boxes(options.input.read_bytes()):
        if kind == b"moov":
            result += protect_header(kind, content, options.key_id)
            is_video = b"vmhd" in content
        elif kind == b"moof":
            fragment = content
        elif kind == b"mdat":
            protected, next_vector = protect_fragment(fragment, content, is_video, options.key, next_vector)
            result += protected
        elif kind != b"mfra":
            result += box(kind, content)
    options.output.write_bytes(result)


if __name__ == "__main__":
    main()
