#!/usr/bin/env python3

# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Packs the files that the engine reads at run time, such as its pages and its fonts, into one archive.

The application unpacks the archive into its own storage once after each installation, as the engine needs them as files.
"""

from __future__ import annotations

import argparse
import sys
import zipfile
from pathlib import Path

# The archive only depends on the files in it, so that two builds of the same sources make the same application.
TIMESTAMP = (2000, 1, 1, 0, 0, 0)


def pack(source: Path, archive_path: Path) -> int:
    files = sorted(path for path in source.rglob("*") if path.is_file())
    archive_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in files:
            entry = zipfile.ZipInfo(path.relative_to(source).as_posix(), TIMESTAMP)
            entry.compress_type = zipfile.ZIP_DEFLATED
            entry.external_attr = 0o644 << 16
            archive.writestr(entry, path.read_bytes())
    return len(files)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="the directory with the resources")
    parser.add_argument("archive", type=Path, help="the archive to make")
    arguments = parser.parse_args()

    count = pack(arguments.source, arguments.archive)
    if count == 0:
        print(f"There are no resources in {arguments.source}", file=sys.stderr)
        return 1
    print(f"Packed {count} resources into {arguments.archive} ({arguments.archive.stat().st_size // 1024} KiB)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
