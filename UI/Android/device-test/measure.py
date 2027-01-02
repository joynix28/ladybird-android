#!/usr/bin/env python3
# Copyright (c) 2027-present, joynix28.
#
# SPDX-License-Identifier: BSD-2-Clause

"""
Says where the time goes while pages load and scroll, and what the scripts of the extensions run into.

Usage: measure.py <application for testing.apk> <output directory> [--engine "options"] [--symbols <directory>]

The device has to be an emulator, whose system lets a test look into the processes. Each page gets a table of how busy every
program of the browser was, half a second at a time, and a profile. The directory with the symbols is that of the artifact
engine-symbols-x86_64, without which the profile only has the names of the programs.
"""

import argparse
import importlib.util
import re
import subprocess
import sys
import time
from pathlib import Path

spec = importlib.util.spec_from_file_location("device_test", Path(__file__).with_name("device-test.py"))
device_test = importlib.util.module_from_spec(spec)
spec.loader.exec_module(device_test)
shell, adb = device_test.shell, device_test.adb

# What the browser starts its engine with, see EngineSetup.kt.
ENGINE = "--disable-zygote --max-site-request-servers=0 --force-cpu-painting --log-all-js-exceptions"

PAGES = {
    "example": "https://example.com/",
    "google": "https://www.google.com/search?q=lagon&hl=fr",
    "wikipedia": "https://fr.wikipedia.org/wiki/Navigateur_web",
    "lemonde": "https://www.lemonde.fr/",
    "github": "https://github.com/joynix28/ladybird-android",
}

# How busy each program is: the ticks that it has run for, twice a second.
WATCH = """
i=0; while [ $i -lt {count} ]; do
  echo "t $(cat /proc/uptime)"
  for p in $(pgrep -u {user}); do echo "p $p $(cat /proc/$p/stat 2>/dev/null)"; done
  i=$((i+1)); sleep 0.5
done
"""


def watch(user: str, seconds: int) -> subprocess.Popen:
    script = WATCH.format(count=seconds * 2, user=user)
    return subprocess.Popen(["adb", "shell", script], stdout=subprocess.PIPE, text=True)


def table(output: str) -> str:
    """One line for each half second, with how many hundredths of a processor each program took."""
    samples, names = [], {}
    for line in output.splitlines():
        if line.startswith("t "):
            samples.append((float(line.split()[1]), {}))
        elif line.startswith("p ") and samples:
            match = re.match(r"p (\d+) \d+ \((.*)\) \S (.*)", line)
            if not match:
                continue
            fields = match.group(3).split()
            names[match.group(1)] = match.group(2)
            # NB: The fields are numbered from the one after the state, so these are the ticks of the program and of the system.
            samples[-1][1][match.group(1)] = int(fields[10]) + int(fields[11])
    total = {}
    for (_, before), (_, after) in zip(samples, samples[1:]):
        for process, ticks in after.items():
            total[process] = total.get(process, 0) + max(0, ticks - before.get(process, ticks))
    busiest = sorted(total, key=total.get, reverse=True)[:8]
    lines = ["time  " + " ".join(f"{names[p][-12:]:>12}" for p in busiest)]
    start = samples[0][0] if samples else 0
    for (earlier, before), (now, after) in zip(samples, samples[1:]):
        span = max(now - earlier, 0.01)
        busy = [max(0, after.get(p, 0) - before.get(p, after.get(p, 0))) / span for p in busiest]
        lines.append(f"{now - start:5.1f} " + " ".join(f"{b:12.0f}" for b in busy))
    lines.append("sum/100 " + " ".join(f"{total[p] / 100:11.2f}s" for p in busiest))
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("apk")
    parser.add_argument("output", type=Path)
    parser.add_argument("--engine", default=ENGINE)
    parser.add_argument("--symbols")
    options = parser.parse_args()
    options.output.mkdir(parents=True, exist_ok=True)
    device = device_test.Device(options.output)

    adb("root", check=False)
    time.sleep(3)
    adb("wait-for-device")
    shell("settings", "put", "global", "animator_duration_scale", "0")
    adb("install", "-r", "-g", options.apk, timeout=600)
    adb("shell", f"setprop debug.browser.engine '{options.engine}'")
    adb("logcat", "-G", "16M")
    adb("logcat", "-c", check=False)
    log = (options.output / "logcat.txt").open("wb")
    logger = subprocess.Popen(["adb", "logcat", "-v", "threadtime"], stdout=log)
    user = re.search(r"(?:userId|appId)=(\d+)", shell("dumpsys", "package", device_test.APPLICATION)).group(1)

    try:
        began = time.monotonic()
        shell("am", "start", "-W", "-n", device_test.ACTIVITY)
        device.screenshot("start")
        # NB: This is where the button is that skips the tour. Its tree takes long to read while the water moves.
        width, height = device.size()
        for _ in range(3):
            node = device.find("welcome_skip", "tag")
            if node:
                device.tap(node)
                break
            time.sleep(2)
        while time.monotonic() - began < 240:
            text = adb("logcat", "-d", "-s", "Extensions:I")
            if "uBlock Origin Lite was installed" in text:
                break
            time.sleep(3)
        print(f"The extensions took {time.monotonic() - began:.0f} s", flush=True)
        for seconds in (5, 20, 30):
            time.sleep(seconds)
            device.screenshot(f"after-install-{seconds}")
        (options.output / "after-install.txt").write_text("\n".join(map(repr, device.nodes())))

        for name, identifier in device_test.EXTENSIONS.items():
            device.open("https://example.com/")
            time.sleep(8)
            try:
                device.tap(device.wait_for("toolbar_Menu", 20, by="tag"))
                time.sleep(3)
                device.screenshot(f"menu-{name}")
                device.tap(device.wait_for(f"extension_button_{identifier}", 20, by="tag"))
                for seconds in (3, 10):
                    time.sleep(seconds)
                    device.screenshot(f"popup-{name}-{seconds}")
                (options.output / f"popup-{name}.txt").write_text("\n".join(map(repr, device.nodes())))
            except AssertionError as error:
                print(f"{name}: {error}", flush=True)
                device.screenshot(f"failed-{name}")
            device.key("KEYCODE_BACK")
            time.sleep(1)

        for name, url in PAGES.items():
            watcher = watch(user, 25)
            shell(
                "simpleperf", "record", "-a", "-g", "-e", "cpu-clock", "-f", "400", "--duration", "24", "-o", f"/data/local/tmp/{name}.data",
                "sh", "-c", f"'am start -a android.intent.action.VIEW -d \"{url}\" -n {device_test.ACTIVITY}; sleep 22'", check=False, timeout=90,
            )
            (options.output / f"busy-{name}.txt").write_text(table(watcher.communicate(timeout=60)[0]))
            device.screenshot(f"page-{name}")
            symbols = ["--symdir", "/data/local/tmp/symbols"] if options.symbols else []
            if options.symbols:
                adb("push", options.symbols, "/data/local/tmp/symbols", check=False, timeout=300)
            for sort in ("comm,dso", "comm,dso,symbol"):
                report = shell(
                    "simpleperf", "report", "-i", f"/data/local/tmp/{name}.data", *symbols, "--sort", sort, "--percent-limit", "0.15", check=False, timeout=200,
                )
                (options.output / f"profile-{name}-{sort.count(',')}.txt").write_text(report)
            # How it scrolls, once the page is there.
            shell("dumpsys", "gfxinfo", device_test.APPLICATION, "reset", check=False)
            watcher = watch(user, 6)
            for _ in range(5):
                device.swipe((width // 2, height * 6 // 10), (width // 2, height * 2 // 10), 150)
                time.sleep(0.5)
            (options.output / f"busy-{name}-scroll.txt").write_text(table(watcher.communicate(timeout=60)[0]))
            (options.output / f"frames-{name}.txt").write_text(shell("dumpsys", "gfxinfo", device_test.APPLICATION, check=False))
            device.screenshot(f"scrolled-{name}")
    finally:
        logger.terminate()
        log.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
