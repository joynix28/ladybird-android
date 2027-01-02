#!/usr/bin/env python3
# Copyright (c) 2027-present, joynix28.
#
# SPDX-License-Identifier: BSD-2-Clause

"""
Makes sure that nothing of Chromium, Firefox or WebKit gets into the browser.

Usage: check-origins.py [<application.apk>…]

Looks at the copyright notices of all files that the browser is built from, at the libraries that it asks for, and at what is
in each application. Documentation/Android/Origins.md says where everything comes from, and has the exceptions in words.
"""

import io
import json
import re
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

# What the browser is built from. The tests of the engine and the programs for computers are not a part of it.
SOURCES = ("AK", "Base", "Libraries", "Meta/Android", "Meta/CMake", "Services", "UI/Android")

OTHER_BROWSERS = re.compile(
    r"Copyright[^\n]{0,60}(The Chromium Authors|Chromium Embedded|Mozilla (Foundation|Corporation)|Apple (Inc|Computer)|Igalia|Opera Software|"
    r"Google (Inc|LLC)|Blink|Brave Software)|This file is (a )?part of (the )?(WebKit|Blink|Chromium|Gecko)|mozilla\.org/MPL",
    re.IGNORECASE,
)

# Files that carry such a notice, and why they may. Each has its place in Origins.md.
EXCEPTIONS = {
    "Meta/CMake/vcpkg/overlay-ports/angle/": "builds ANGLE with scripts that come from WebKit, none of which is in the application",
    "Meta/CMake/vcpkg/overlay-ports/": "builds libraries, each of which has the notices of its authors",
    "Services/Compositor/SkiaVulkanMemoryAllocator.cpp": "follows a class of Skia, the library that draws",
}

# Libraries that are a part of another browser rather than one that browsers share.
REFUSED_LIBRARIES = {"pdfjs", "chromium-base", "mozjs", "spidermonkey", "v8", "webkit", "cef"}

# What another engine, or a part of one, would bring along into an application.
REFUSED_FILES = re.compile(
    r"(^|/)(pdfjs/|lib(xul|mozglue|webviewchromium|chrome|chromium|monochrome|cef|v8|mozjs|WebCore|JavaScriptCore|jsc|gecko\w*)\b[^/]*\.so$|omni\.ja$|"
    r"chrome_\d+_percent\.pak$|resources\.pak$|icudtl\.dat$)",
)


def notices() -> list[str]:
    files = subprocess.run(["git", "ls-files", "-z", *SOURCES], cwd=ROOT, capture_output=True, check=True, text=True).stdout.split("\0")
    found = []
    for name in filter(None, files):
        path = ROOT / name
        if path == Path(__file__).resolve():
            continue
        if not path.is_file():
            continue
        with path.open("rb") as file:
            start = file.read(8192)
        if b"\0" in start:
            continue
        match = OTHER_BROWSERS.search(start.decode(errors="replace"))
        if match and not any(name.startswith(prefix) for prefix in EXCEPTIONS):
            found.append(f"{name}: {match.group(0).strip()}")
    return found


def libraries() -> list[str]:
    found = []
    for dependency in json.loads((ROOT / "vcpkg.json").read_text())["dependencies"]:
        entry = {"name": dependency} if isinstance(dependency, str) else dependency
        if entry["name"] in REFUSED_LIBRARIES and "!android" not in entry.get("platform", ""):
            found.append(f"vcpkg.json asks for {entry['name']}")
    return found


def contents(name: str, file: zipfile.ZipFile) -> list[str]:
    found = []
    for entry in file.namelist():
        if REFUSED_FILES.search(entry):
            found.append(f"{name} has {entry}")
        elif entry.endswith(".zip"):
            found += contents(f"{name}/{entry}", zipfile.ZipFile(io.BytesIO(file.read(entry))))
    return found


def main() -> int:
    found = notices() + libraries()
    for application in sys.argv[1:]:
        with zipfile.ZipFile(application) as file:
            found += contents(Path(application).name, file)
    for problem in found:
        print(f"✗ {problem}")
    print("Nothing of another browser was found" if not found else f"{len(found)} things of another browser")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
