#!/usr/bin/env python3

# Copyright (c) 2026-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Gets the extensions that the application comes with, as their authors publish them, and puts them among its assets.

Mozilla signed each of these packages. The engine checks that before it installs one, so nothing here changes them.
"""

import argparse
import hashlib
import io
import json
import os
import re
import shutil
import sys
import urllib.request
import zipfile
from pathlib import Path
from typing import Any

MAXIMUM_SIZE = 64 * 1024 * 1024
SIGNATURE = "META-INF/mozilla.rsa"


def get(url: str) -> bytes:
    headers = {"User-Agent": "ladybird-android build"}
    token = os.environ.get("GH_TOKEN")
    if token and url.startswith("https://api.github.com/"):
        headers["Authorization"] = f"Bearer {token}"
    with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=60) as answer:
        content = answer.read(MAXIMUM_SIZE + 1)
    if len(content) > MAXIMUM_SIZE:
        raise RuntimeError(f"{url} is too large")
    return content


def from_mozilla(name: str) -> tuple[str, str]:
    """The address of the latest version in the catalog of Mozilla, and its SHA-256."""
    version = json.loads(get(f"https://addons.mozilla.org/api/v5/addons/addon/{name}/"))["current_version"]
    return version["file"]["url"], version["file"]["hash"].removeprefix("sha256:")


def from_github(repository: str, pattern: str) -> tuple[str, str]:
    """The address of a file of the latest release on GitHub, and its SHA-256."""
    release = json.loads(get(f"https://api.github.com/repos/{repository}/releases/latest"))
    asset: dict[str, Any] = next(asset for asset in release["assets"] if re.fullmatch(pattern, asset["name"]))
    return asset["browser_download_url"], (asset.get("digest") or "").removeprefix("sha256:")


EXTENSIONS = {
    "ghostery.xpi": ("firefox@ghostery.com", lambda: from_mozilla("ghostery")),
    "ublock-origin-lite.xpi": (
        "uBOLiteRedux@raymondhill.net",
        lambda: from_github("uBlockOrigin/uBOL-home", r"uBOLite_[\d.]+\.firefox\.signed\.xpi"),
    ),
}


def check(content: bytes, sha256: str, identifier: str) -> str:
    """The version of a package, once it is certain to be the one that was asked for."""
    actual = hashlib.sha256(content).hexdigest()
    if sha256 and actual != sha256:
        raise RuntimeError(f"The SHA-256 is {actual} instead of {sha256}")
    with zipfile.ZipFile(io.BytesIO(content)) as package:
        if SIGNATURE not in package.namelist():
            raise RuntimeError("Mozilla did not sign the package")
        manifest = json.loads(package.read("manifest.json"))
    settings = manifest.get("browser_specific_settings") or manifest.get("applications") or {}
    if settings.get("gecko", {}).get("id") != identifier:
        raise RuntimeError(f"The package is that of {settings.get('gecko', {}).get('id')}")
    return manifest["version"]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path, help="the directory for the packages")
    destination = parser.parse_args().destination
    destination.mkdir(parents=True, exist_ok=True)
    for name, (identifier, find) in EXTENSIONS.items():
        url, sha256 = find()
        content = get(url)
        version = check(content, sha256, identifier)
        (destination / name).write_bytes(content)
        print(f"{name}: {version}, {len(content) // 1024} KiB, {hashlib.sha256(content).hexdigest()}")
    license_text = Path(__file__).parents[2] / "Documentation/Android/Licenses/GPL-3.0.txt"
    shutil.copyfile(license_text, destination / "GPL-3.0.txt")
    return 0


if __name__ == "__main__":
    sys.exit(main())
