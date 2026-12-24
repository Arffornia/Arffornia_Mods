import pathlib
import sys
import unittest

from PIL import Image, ImageDraw

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import gui_lint  # noqa: E402

GUI = 2
INK = 0xFFE0E0E0


def run_text_centre(text, baseline=18):
    """A 64x10 widget with a one-character run whose ink sits on the widget's bottom rows, like an EditBox cursor."""
    layout = {"guiScale": GUI, "guiWidth": 200, "guiHeight": 120}
    widget = {"order": 0, "kind": "widget", "x": 31, "y": 10, "w": 64, "h": 10, "text": "Search..."}
    run = {"order": 1, "kind": "text", "x": 35, "y": 11, "w": 6, "h": 8, "text": text, "cap": 7, "baseline": baseline,
           "fg": INK, "pixelScale": GUI}
    image = Image.new("RGB", (layout["guiWidth"] * GUI, layout["guiHeight"] * GUI), (0, 0, 0))
    ImageDraw.Draw(image).rectangle((35 * GUI, 18 * GUI, 41 * GUI - 1, 19 * GUI - 1), fill=(0xE0, 0xE0, 0xE0))
    found = []
    gui_lint.text_centre(layout, image, [widget, run], [run], lambda check, box, detail: found.append((check, detail)))
    return found


def covered(tracker):
    """The checks a tutorial tracker at this place fails over a screen with one Launch button."""
    button = {"order": 0, "kind": "button", "x": 100, "y": 60, "w": 72, "h": 20, "text": "Launch", "interactive": True, "bg": 0, "fg": 0}
    panel = {"order": 1, "kind": "tracker", "x": tracker[0], "y": tracker[1], "w": 60, "h": 40, "text": "", "interactive": False, "bg": 0, "fg": 0}
    layout = {"screen": "space_elevator_step", "guiScale": GUI, "guiWidth": 200, "guiHeight": 120, "windowWidth": 400, "windowHeight": 240,
              "boxes": [button, panel]}
    return [v["check"] for v in gui_lint.check(layout, Image.new("RGB", (400, 240), (0, 0, 0)))]


class TrackerCoverTest(unittest.TestCase):
    def test_a_tracker_over_a_button_is_reported(self):
        self.assertIn("toast-cover", covered((120, 50)))

    def test_a_tracker_beside_the_button_is_fine(self):
        self.assertNotIn("toast-cover", covered((10, 50)))


class TextCentreTest(unittest.TestCase):
    def test_edit_box_cursor_is_not_held_to_the_centring_rule(self):
        self.assertEqual(run_text_centre("_"), [])

    def test_a_low_label_without_letters_is_still_reported(self):
        self.assertEqual([check for check, _ in run_text_centre("-")], ["text-centre"])

    def test_fours_and_sevens_are_measured_by_their_font_baseline(self):
        for text in ("4", "7/7"):
            self.assertEqual(run_text_centre(text), [])
            self.assertEqual([check for check, _ in run_text_centre(text, baseline=21)], ["text-centre"])


if __name__ == "__main__":
    unittest.main()
