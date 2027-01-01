#!/usr/bin/env python3

# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Prints each compiler and linker error of a build log once, with a few lines of context."""

import re
import sys

ERROR = re.compile(r"(: (fatal )?error: |^error(\[E\d+\])?: |ld\.lld: error: |undefined symbol: |^CMake Error)")
CONTEXT_LINES = 9


def main() -> None:
    with open(sys.argv[1], encoding="utf-8", errors="replace") as log:
        lines = log.read().splitlines()

    seen: set[str] = set()
    for index, line in enumerate(lines):
        if not ERROR.search(line):
            continue
        # The same header fails in every file that includes it.
        key = re.sub(r"\s+", " ", line.strip())
        if key in seen:
            continue
        seen.add(key)
        print("\n".join(lines[index : index + CONTEXT_LINES]))
        print("-" * 8)
    print(f"{len(seen)} different errors")


if __name__ == "__main__":
    main()
