#!/usr/bin/env python3
# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Gives the APKs of a build the names that people download them by, and writes down what the browser updates itself from."""

import argparse
import hashlib
import json
import shutil

from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="where Gradle put the APKs")
    parser.add_argument("target", type=Path)
    arguments = parser.parse_args()

    # Gradle describes what it made, see https://developer.android.com/build/gradle-tips.
    elements = json.loads((arguments.source / "output-metadata.json").read_text())["elements"]
    arguments.target.mkdir(parents=True, exist_ok=True)
    files = []
    for element in elements:
        abis = [filter["value"] for filter in element["filters"] if filter["filterType"] == "ABI"]
        abi = abis[0] if abis else "universal"
        apk = arguments.target / f"browser-{element['versionName']}-{abi}.apk"
        shutil.copyfile(arguments.source / element["outputFile"], apk)
        with apk.open("rb") as file:
            sha256 = hashlib.file_digest(file, "sha256").hexdigest()
        files.append({"name": apk.name, "abi": abi, "size": apk.stat().st_size, "sha256": sha256})

    # Read by UpdateManifest, in UI/Android/app/src/main/kotlin/io/github/joynix28/browser/updates/Release.kt.
    manifest = {"versionCode": elements[0]["versionCode"], "versionName": elements[0]["versionName"], "files": files}
    (arguments.target / "update.json").write_text(json.dumps(manifest, indent=2) + "\n")


if __name__ == "__main__":
    main()
