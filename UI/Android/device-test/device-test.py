#!/usr/bin/env python3
# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""
Installs the Android browser on a phone or in an emulator, uses it as a person would, and says what does not work.

Usage: device-test.py <application.apk> <output directory> [--online] [--keep]

The output directory gets a screenshot of every step, the log of the device, and the traces of the processes that stopped.
The pages that the test opens are those in pages/, which this machine serves, and from the web as well
with --online. Everything that the browser holds on the device is lost, unless --keep is given.
"""

import argparse
import functools
import http.server
import re
import subprocess
import sys
import threading
import time
import traceback
import xml.etree.ElementTree as ElementTree
from pathlib import Path

APPLICATION = "io.github.joynix28.browser"
ACTIVITY = f"{APPLICATION}/.MainActivity"
PAGES = Path(__file__).resolve().parent / "pages"
PORT = 8017

# The extensions that the browser comes with, by what Mozilla knows them by.
EXTENSIONS = {"ghostery": "firefox@ghostery.com", "ublock": "uBOLiteRedux@raymondhill.net"}


def adb(*arguments: str, check: bool = True, timeout: float = 120, binary: bool = False):
    result = subprocess.run(["adb", *arguments], capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(arguments)}: {result.stderr.decode(errors='replace').strip()}")
    return result.stdout if binary else result.stdout.decode(errors="replace")


def shell(*arguments: str, **options) -> str:
    return adb("shell", *arguments, **options)


class Node:
    def __init__(self, element: ElementTree.Element):
        self.text = element.get("text", "")
        self.description = element.get("content-desc", "")
        self.tag = element.get("resource-id", "").split("/")[-1]
        self.kind = element.get("class", "").split(".")[-1]
        left, top, right, bottom = map(int, re.findall(r"-?\d+", element.get("bounds", "[0,0][0,0]")))
        self.center = ((left + right) // 2, (top + bottom) // 2)
        self.bounds = (left, top, right, bottom)

    def __repr__(self) -> str:
        return f"{self.kind} tag={self.tag!r} text={self.text!r} description={self.description!r} at {self.bounds}"


class Device:
    def __init__(self, output: Path):
        self.output = output
        self.step = 0

    def nodes(self, all_windows: bool = False) -> list[Node]:
        """What is on the screen. What floats above the browser, such as the buttons for text, is in a window of its own."""
        options = ["--windows"] if all_windows else []
        for _ in range(3):
            shell("uiautomator", "dump", *options, "/sdcard/window.xml", check=False, timeout=60)
            text = shell("cat", "/sdcard/window.xml", check=False)
            start = text.find("<?xml")
            if start >= 0:
                try:
                    return [Node(element) for element in ElementTree.fromstring(text[start:]).iter("node")]
                except ElementTree.ParseError:
                    pass
            time.sleep(1)
        return []

    def find(self, wanted: str, by: str = "any", all_windows: bool = False) -> Node | None:
        for node in self.nodes(all_windows):
            if by in ("any", "tag") and node.tag == wanted:
                return node
            if by in ("any", "text") and (wanted in node.text or wanted in node.description):
                return node
            if by == "label" and wanted in (node.text, node.description):
                return node
        return None

    def wait_for(self, wanted: str, seconds: float = 30, by: str = "any", all_windows: bool = False) -> Node:
        deadline = time.monotonic() + seconds
        while True:
            node = self.find(wanted, by, all_windows)
            if node:
                return node
            if time.monotonic() > deadline:
                raise AssertionError(f"{wanted!r} did not appear within {seconds} seconds")
            time.sleep(1)

    def tap(self, target: Node | tuple[int, int]) -> None:
        x, y = target.center if isinstance(target, Node) else target
        shell("input", "tap", str(x), str(y))

    def key(self, name: str) -> None:
        shell("input", "keyevent", name)

    def type(self, text: str) -> None:
        shell("input", "text", text.replace(" ", "%s"))

    def swipe(self, start: tuple[int, int], end: tuple[int, int], milliseconds: int = 300) -> None:
        shell("input", "swipe", *map(str, (*start, *end)), str(milliseconds))

    def screenshot(self, name: str) -> bytes:
        self.step += 1
        png = adb("exec-out", "screencap", "-p", binary=True)
        (self.output / f"{self.step:02}-{name}.png").write_bytes(png)
        return png

    def open(self, url: str) -> None:
        shell("am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", url, "-n", ACTIVITY)

    def size(self) -> tuple[int, int]:
        width, height = re.findall(r"(\d+)x(\d+)", shell("wm", "size"))[-1]
        return int(width), int(height)


class Tests:
    def __init__(self, device: Device):
        self.device = device

    def test_start(self) -> None:
        """The first start shows the introduction, and then a new tab."""
        device = self.device
        shell("am", "start", "-W", "-n", ACTIVITY)
        device.wait_for("welcome_skip", 60, by="tag")
        device.screenshot("welcome")
        device.tap(device.wait_for("welcome_skip", by="tag"))
        device.wait_for("address", 20, by="tag")
        device.screenshot("new-tab")

    def test_local_page(self) -> None:
        """A page is drawn, and its text is there for a screen reader."""
        device = self.device
        device.open(f"http://localhost:{PORT}/start.html")
        device.wait_for("Device test page", 60)
        time.sleep(2)
        device.screenshot("local-page")

    def test_tap_and_type(self) -> None:
        """A button and a text field react to the finger and to the keyboard."""
        device = self.device
        device.tap(device.wait_for("Press this button"))
        device.wait_for("The button was pressed", 15)
        device.tap(device.wait_for("A text field"))
        time.sleep(3)
        device.type("hello")
        device.wait_for("The field holds hello", 15)
        device.screenshot("typed")
        device.key("KEYCODE_BACK")

    def test_scroll(self) -> None:
        """A page follows the finger."""
        device = self.device
        width, height = device.size()
        for _ in range(4):
            device.swipe((width // 2, height * 6 // 10), (width // 2, height * 2 // 10), 200)
        time.sleep(2)
        device.wait_for("The end of the page", 15)
        device.screenshot("scrolled")

    def test_link(self) -> None:
        """A link opens its page, and the back gesture goes back."""
        device = self.device
        device.tap(device.wait_for("Open the second page", 10))
        device.wait_for("This is the second page", 20)
        device.screenshot("second-page")
        device.key("KEYCODE_BACK")
        device.wait_for("The end of the page", 20)

    def test_tabs(self) -> None:
        """The list of tabs shows each of them."""
        device = self.device
        device.tap(device.wait_for("tabs", by="tag"))
        time.sleep(2)
        device.screenshot("tabs")
        device.key("KEYCODE_BACK")
        device.wait_for("address", 15, by="tag")

    def test_menu(self) -> None:
        """The menu opens."""
        device = self.device
        device.tap(device.wait_for("toolbar_menu", by="tag"))
        device.wait_for("bookmark", 15, by="tag")
        time.sleep(1)
        device.screenshot("menu")
        device.key("KEYCODE_BACK")
        device.wait_for("address", 15, by="tag")

    def test_screens(self) -> None:
        """The screens of the browser itself open."""
        device = self.device
        for name in ("bookmarks", "history", "downloads", "passwords", "tools"):
            device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
            device.tap(device.wait_for(f"menu_{name}", 15, by="tag"))
            time.sleep(2)
            device.screenshot(name)
            device.key("KEYCODE_BACK")
            device.wait_for("address", 15, by="tag")
        device.tap(device.wait_for("site", 10, by="tag"))
        time.sleep(2)
        device.screenshot("site")
        device.key("KEYCODE_BACK")
        device.wait_for("address", 15, by="tag")

    def test_settings(self) -> None:
        """Every part of the settings opens."""
        device = self.device
        device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
        device.tap(device.wait_for("menu_settings", 15, by="tag"))
        for name in ("search", "tabs", "home", "customize", "accessibility", "languages", "protection", "sites", "dns", "downloads", "links", "log"):
            device.tap(self.scroll_to(f"settings_{name}"))
            device.wait_for("back", 15, by="tag")
            time.sleep(1.5)
            device.screenshot(f"settings-{name}")
            device.key("KEYCODE_BACK")
            time.sleep(1)
        device.screenshot("settings")
        device.key("KEYCODE_BACK")
        device.wait_for("address", 15, by="tag")

    def scroll_to(self, tag: str) -> Node:
        """A row of a list, which is scrolled until the row is there."""
        device = self.device
        width, height = device.size()
        for _ in range(6):
            node = device.find(tag, "tag")
            if node is not None and node.center[1] < height * 9 // 10:
                return node
            device.swipe((width // 2, height * 7 // 10), (width // 2, height * 4 // 10), 300)
            time.sleep(0.7)
        raise AssertionError(f"{tag} is not in the list")

    def test_selection(self) -> None:
        """A long press takes a word, and its ends can be moved to take more."""
        device = self.device
        device.open(f"http://localhost:{PORT}/selection.html")
        x, y = device.wait_for("Every word here can be taken", 30).center
        device.swipe((x, y), (x + 1, y), 900)
        end = device.wait_for("selection_end", 15, by="tag")
        time.sleep(1)
        device.screenshot("selection")
        width, height = device.size()
        ex, ey = end.center
        device.swipe((ex, ey), (width * 8 // 10, ey + height // 12), 900)
        time.sleep(1.5)
        device.screenshot("selection-larger")
        device.tap(device.wait_for("Copy", 15, by="label", all_windows=True))
        device.wait_for("The page saw something copied", 15)

    def test_download(self) -> None:
        """A download says how far it is, and has a button to open the file."""
        device = self.device
        device.open(f"http://localhost:{PORT}/selection.html")
        device.tap(device.wait_for("Download a file", 30))
        device.wait_for("download_notice", 20, by="tag")
        device.wait_for("download_open", 30, by="tag")
        device.screenshot("download")

    def test_find_and_read(self) -> None:
        """Words are found in a page, and its text can be read without what is around it."""
        device = self.device
        device.open(f"http://localhost:{PORT}/selection.html")
        device.wait_for("Every word here can be taken", 30)
        device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
        device.tap(device.wait_for("menu_find", 15, by="tag"))
        device.wait_for("find_input", 15, by="tag")
        time.sleep(1)
        device.type("beetle")
        time.sleep(2)
        device.screenshot("find")
        device.key("KEYCODE_BACK")
        device.key("KEYCODE_BACK")
        time.sleep(1)
        device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
        device.tap(device.wait_for("menu_reader", 15, by="tag"))
        device.wait_for("article", 20, by="tag")
        device.screenshot("reader")
        device.key("KEYCODE_BACK")

    def test_extensions(self) -> None:
        """The extensions that the browser comes with are there, and their buttons open their pages."""
        device = self.device
        device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
        device.tap(device.wait_for("menu_settings", 15, by="tag"))
        device.tap(self.scroll_to("settings_extensions"))
        for identifier in EXTENSIONS.values():
            device.wait_for(f"extension_{identifier}", 60, by="tag")
        time.sleep(3)
        device.screenshot("extensions")
        device.tap(device.wait_for(f"extension_{EXTENSIONS['ghostery']}", 15, by="tag"))
        device.wait_for("extension", 15, by="tag")
        time.sleep(1)
        device.screenshot("extension")
        for _ in range(3):
            device.key("KEYCODE_BACK")
            time.sleep(1)
        device.open(f"http://localhost:{PORT}/index.html")
        device.wait_for("Device test page", 30)
        for name, identifier in EXTENSIONS.items():
            device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
            device.tap(device.wait_for(f"extension_button_{identifier}", 20, by="tag"))
            device.wait_for("extension_popup", 20, by="tag")
            time.sleep(5)
            device.screenshot(f"popup-{name}")
            device.key("KEYCODE_BACK")
            time.sleep(1)

    def test_french_in_the_dark(self) -> None:
        """The screens hold French, whose words are longer, and dark colors."""
        device = self.device
        shell("cmd", "locale", "set-app-locales", APPLICATION, "--user", "0", "--locales", "fr-FR", check=False)
        shell("cmd", "uimode", "night", "yes", check=False)
        try:
            time.sleep(3)
            shell("am", "start", "-W", "-n", ACTIVITY)
            device.tap(device.wait_for("toolbar_new_tab", 20, by="tag"))
            device.wait_for("home", 15, by="tag")
            time.sleep(1)
            device.screenshot("french-home")
            device.tap(device.wait_for("toolbar_menu", 15, by="tag"))
            device.wait_for("menu_settings", 15, by="tag")
            time.sleep(1)
            device.screenshot("french-menu")
            device.tap(device.wait_for("menu_settings", 15, by="tag"))
            device.wait_for("back", 15, by="tag")
            device.screenshot("french-settings")
            for name in ("customize", "protection", "dns"):
                device.tap(self.scroll_to(f"settings_{name}"))
                device.wait_for("back", 15, by="tag")
                time.sleep(1.5)
                device.screenshot(f"french-{name}")
                device.key("KEYCODE_BACK")
                time.sleep(1)
            device.key("KEYCODE_BACK")
            device.wait_for("address", 15, by="tag")
        finally:
            shell("cmd", "uimode", "night", "no", check=False)
            shell("cmd", "locale", "set-app-locales", APPLICATION, "--user", "0", "--locales", "en-US", check=False)
            time.sleep(3)

    def test_dialogs(self) -> None:
        """A page shows messages, asks questions and has lists to choose from."""
        device = self.device
        device.open(f"http://localhost:{PORT}/dialogs.html")
        device.tap(device.wait_for("Show a message", 30))
        device.wait_for("This is a message of the page", 15)
        device.screenshot("message")
        device.tap(device.wait_for("OK", by="label"))
        device.wait_for("The message was read", 15)
        device.tap(device.wait_for("Ask a question"))
        device.wait_for("Is this a question of the page?", 15)
        device.tap(device.wait_for("OK", by="label"))
        device.wait_for("The question was answered with true", 15)
        device.tap(device.wait_for("Ask for a text"))
        device.wait_for("What is the text?", 15)
        device.screenshot("question")
        device.tap(device.wait_for("OK", by="label"))
        device.wait_for("The text is a default", 15)
        device.tap(device.wait_for("Apples"))
        device.wait_for("select", 15, by="tag")
        device.screenshot("list")
        device.tap(device.wait_for("Plums"))
        device.wait_for("The list holds Plums", 15)

    def test_modern_web(self) -> None:
        """What sites expect of a browser of today is there."""
        self.device.open(f"http://localhost:{PORT}/modern.html")
        self.read_report("modern", 120)

    def test_media(self) -> None:
        """Sound and video play."""
        device = self.device
        device.open(f"http://localhost:{PORT}/media.html")
        device.tap(device.wait_for("Play everything", 30))
        time.sleep(3)
        device.screenshot("video")
        self.read_report("media", 180)

    def test_protected_media(self) -> None:
        """What is encrypted plays with the keys that a server gives to a key system of the phone."""
        device = self.device
        device.open(f"http://localhost:{PORT}/protected.html")
        device.tap(device.wait_for("Play what is protected", 30))
        time.sleep(6)
        device.screenshot("protected-video")
        self.read_report("protected", 180)

    def test_capture(self) -> None:
        """The camera and the microphone work, and so do calls."""
        device = self.device
        device.open(f"http://localhost:{PORT}/capture.html")
        device.tap(device.wait_for("Use the camera and the microphone", 30))
        device.wait_for("permission", 20, by="tag")
        device.screenshot("permission")
        # There is a question for each device.
        for _ in range(2):
            device.tap(device.wait_for("Allow", by="label"))
            time.sleep(3)
        device.screenshot("camera")
        self.read_report("capture", 150)

    def test_attacks(self) -> None:
        """A hostile page gets nothing."""
        # The tests of the camera gave permissions to the other name of this machine.
        self.device.open(f"http://127.0.0.1:{PORT}/attacks.html")
        self.read_report("attacks", 150)

    def read_report(self, name: str, seconds: float) -> None:
        """Waits for the end of a page that checks things by itself, and fails with what failed there."""
        device = self.device
        try:
            device.wait_for("Finished: ", seconds)
        finally:
            device.screenshot(name)
            texts = [node.text or node.description for node in device.nodes()]
            lines = list(dict.fromkeys(text for text in texts if re.match(r"[✓✗] |Finished: ", text)))
            (device.output / f"{name}.txt").write_text("\n".join(lines))
            print("\n".join(f"        {line}" for line in lines), flush=True)
        failed = [line[2:] for line in lines if line.startswith("✗")]
        assert not failed, f"{len(failed)} checks failed"

    def online_test_certificates(self) -> None:
        """Nothing of a site is shown if its certificate is wrong, or its encryption is broken."""
        device = self.device
        failed = []
        for name in (
            "expired",
            "wrong.host",
            "self-signed",
            "untrusted-root",
            "revoked",
            "no-common-name",
            "sha1-intermediate",
            "dh480",
            "rc4",
            "null",
            "tls-v1-0:1010",
        ):
            device.open(f"https://{name}.badssl.com/" if ":" not in name else f"https://{name.replace(':', '.badssl.com:')}/")
            refusal = None
            deadline = time.monotonic() + 25
            while refusal is None and time.monotonic() < deadline:
                refusal = device.find("Can’t connect securely to", "text") or device.find("Can’t reach", "text")
            if refusal is None:
                failed.append(name)
                device.screenshot(f"certificate-{name.split(':')[0]}")
            elif name == "expired":
                device.screenshot("certificate-expired")
            print(f"        {'✗' if refusal is None else '✓'} {name}", flush=True)
        assert not failed, f"these were shown: {', '.join(failed)}"

    def online_test_blocker(self) -> None:
        """The extensions block advertising."""
        device = self.device
        device.open(f"http://localhost:{PORT}/advertising.html")
        self.read_report("blocker", 60)

    def online_test_protected_sites(self) -> None:
        """A film plays that a player of the web asks a server of Widevine for."""
        device = self.device
        device.open(f"http://localhost:{PORT}/widevine.html")
        try:
            self.read_report("widevine", 90)
        finally:
            device.open("https://kinescope.com/tools/drm-test")
            time.sleep(25)
            device.screenshot("drm-test")

    def online_test_sites(self) -> None:
        """Sites of the web are shown."""
        device = self.device
        for name, url, text in (
            ("example", "https://example.com/", "documentation examples"),
            ("wikipedia", "https://fr.m.wikipedia.org/wiki/Navigateur_web", "Navigateur web"),
            ("ladybird", "https://ladybird.org/", "Ladybird"),
            ("github", "https://github.com/joynix28/ladybird-android", "ladybird-android"),
        ):
            device.open(url)
            try:
                device.wait_for(text, 60)
            finally:
                time.sleep(4)
                device.screenshot(name)


class PageHandler(http.server.SimpleHTTPRequestHandler):
    """Serves the pages, some of them with the headers that what they test needs."""

    HEADERS = {
        "/csp.html": [("Content-Security-Policy", "default-src 'none'; script-src 'self'")],
        "/nosniff.txt": [("X-Content-Type-Options", "nosniff")],
        "/cookies": [("Set-Cookie", "visible=1; Path=/"), ("Set-Cookie", "hidden=1; Path=/; HttpOnly")],
    }

    def do_GET(self) -> None:
        if self.path == "/cookies":
            self.send_response(204)
            self.end_headers()
        else:
            super().do_GET()

    def end_headers(self) -> None:
        for name, value in self.HEADERS.get(self.path, []):
            self.send_header(name, value)
        super().end_headers()

    def log_message(self, *arguments) -> None:
        pass


def serve_pages() -> None:
    handler = functools.partial(PageHandler, directory=PAGES)
    server = http.server.ThreadingHTTPServer(("127.0.0.1", PORT), handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("application", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--online", action="store_true")
    parser.add_argument("--keep", action="store_true")
    options = parser.parse_args()
    options.output.mkdir(parents=True, exist_ok=True)

    adb("wait-for-device", timeout=600)
    if not options.keep:
        adb("uninstall", APPLICATION, check=False)
    adb("install", "-r", "-g", str(options.application), timeout=600)
    # The system writes a lot, and the lines of the engine are among the first that a small buffer loses.
    adb("logcat", "-G", "64M", check=False)
    adb("logcat", "-c", check=False)
    shell("settings", "put", "secure", "show_ime_with_hard_keyboard", "1", check=False)
    serve_pages()

    device = Device(options.output)
    tests = Tests(device)
    names = [name for name in Tests.__dict__ if name.startswith("test_")]
    if options.online:
        names += [name for name in Tests.__dict__ if name.startswith("online_test_")]

    failures = []
    for name in names:
        try:
            getattr(tests, name)()
            print(f"passed  {name}", flush=True)
        except Exception as error:
            failures.append(name)
            print(f"FAILED  {name}: {error}", flush=True)
            if not isinstance(error, AssertionError):
                traceback.print_exc()
            device.screenshot(f"failed-{name}")
            (options.output / f"{name}-nodes.txt").write_text("\n".join(map(repr, device.nodes())))

    log = adb("logcat", "-d", "-v", "threadtime", timeout=120)
    (options.output / "logcat.txt").write_text(log)
    (options.output / "processes.txt").write_text(shell("ps", "-A", "-o", "PID,PPID,RSS,NAME", check=False))
    crashes = [line for line in log.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|>>> .*ladybird.* <<<", line)]
    for line in crashes:
        print(f"CRASHED {line}", flush=True)

    print(f"{len(names) - len(failures)} of {len(names)} passed, {len(crashes)} lines about crashes", flush=True)
    return 1 if failures or crashes else 0


if __name__ == "__main__":
    sys.exit(main())
