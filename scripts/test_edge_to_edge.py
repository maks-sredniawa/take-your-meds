"""python3 -m unittest discover -s scripts"""

import contextlib
import importlib.util
import io
import sys
import unittest
from pathlib import Path
from unittest import mock

spec = importlib.util.spec_from_file_location("edge_to_edge", Path(__file__).with_name("edge-to-edge.py"))
e2e = importlib.util.module_from_spec(spec)
sys.modules["edge_to_edge"] = e2e
spec.loader.exec_module(e2e)


def node(package, cls, bounds, text="", resource_id=""):
    return (
        f'<node index="0" text="{text}" resource-id="{resource_id}" class="{cls}" package="{package}" '
        f'content-desc="" clickable="false" selected="false" bounds="{bounds}" />'
    )


def dialog(title):
    return (
        node("android", "android.widget.TextView", "[95,1080][985,1160]", title, "android:id/alertTitle")
        + node("android", "android.widget.Button", "[95,1200][985,1326]", "Zamknij", "android:id/aerr_close")
        + node("android", "android.widget.Button", "[95,1326][985,1452]", "Czekaj", "android:id/aerr_wait")
    )


APP = node(e2e.PACKAGE, "android.widget.TextView", "[0,200][500,300]", "Continue")
EMPTY_WINDOW = node(e2e.PACKAGE, "androidx.compose.ui.platform.ComposeView", "[0,0][1080,2424]")


class Phone:
    """Answers each dump with the next screen, and keeps the last one."""

    def __init__(self, *screens):
        self.screens = list(screens)
        self.taps = []

    def shell(self, command):
        if command.startswith("input"):
            self.taps.append(command)
        return ""

    def adb(self, *args, binary=False):
        screen = self.screens.pop(0) if len(self.screens) > 1 else self.screens[0]
        return f"<hierarchy>{screen}</hierarchy>".encode()


class OnAPhone(unittest.TestCase):
    def attach(self, *screens):
        phone = Phone(*screens)
        patched = mock.patch.multiple(e2e, shell=phone.shell, adb=phone.adb, settle=lambda seconds=0: None)
        patched.start()
        self.addCleanup(patched.stop)
        return phone


class NotResponding(OnAPhone):
    def test_a_system_dialog_is_answered_with_wait_and_the_screen_read_again(self):
        phone = self.attach(dialog("System UI isn't responding"), dialog("Quickstep isn't responding"), APP)
        printed = io.StringIO()
        with contextlib.redirect_stdout(printed):
            nodes = e2e.dump_ui()
        self.assertEqual(["Continue"], [n.text for n in nodes])
        self.assertEqual(["input touchscreen tap 540 1389"] * 2, phone.taps)
        self.assertEqual(2, len(printed.getvalue().splitlines()))

    def test_our_own_app_hanging_is_never_dismissed(self):
        for name in (e2e.project.APP_NAME, e2e.project.DEBUG_APP_NAME, f"Process {e2e.PACKAGE}"):
            phone = self.attach(dialog(f"{name} isn't responding"))
            with self.assertRaises(e2e.AppNotResponding):
                e2e.dump_ui()
            self.assertEqual([], phone.taps)

    def test_a_dialog_that_keeps_coming_back_fails_the_step(self):
        phone = self.attach(dialog("System UI isn't responding"))
        with contextlib.redirect_stdout(io.StringIO()), self.assertRaises(e2e.StepFailed):
            e2e.dump_ui()
        self.assertEqual(e2e.NOT_RESPONDING_LIMIT, len(phone.taps))


class Content(OnAPhone):
    def test_an_app_window_with_nothing_drawn_in_it_is_not_content(self):
        self.attach(EMPTY_WINDOW)
        with self.assertRaises(e2e.StepFailed):
            e2e.wait_for_content(timeout=0.05)

    def test_text_is_content(self):
        self.attach(EMPTY_WINDOW, APP)
        e2e.wait_for_content()


if __name__ == "__main__":
    unittest.main()
