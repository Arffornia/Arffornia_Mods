import pathlib
import sys
import unittest

from PIL import Image, ImageDraw

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import gui_lint  # noqa: E402

GUI = 2
INK = 0xFFE0E0E0


def run_text_centre(text):
    """A 64x10 widget with a one-character run whose ink sits on the widget's bottom rows, like an EditBox cursor."""
    layout = {"guiScale": GUI, "guiWidth": 200, "guiHeight": 120}
    widget = {"order": 0, "kind": "widget", "x": 31, "y": 10, "w": 64, "h": 10, "text": "Search..."}
    run = {"order": 1, "kind": "text", "x": 35, "y": 11, "w": 6, "h": 8, "text": text, "cap": 7, "baseline": 18,
           "fg": INK, "pixelScale": GUI}
    image = Image.new("RGB", (layout["guiWidth"] * GUI, layout["guiHeight"] * GUI), (0, 0, 0))
    ImageDraw.Draw(image).rectangle((35 * GUI, 18 * GUI, 41 * GUI - 1, 19 * GUI - 1), fill=(0xE0, 0xE0, 0xE0))
    found = []
    gui_lint.text_centre(layout, image, [widget, run], [run], lambda check, box, detail: found.append((check, detail)))
    return found


class TextCentreTest(unittest.TestCase):
    def test_edit_box_cursor_is_not_held_to_the_centring_rule(self):
        self.assertEqual(run_text_centre("_"), [])

    def test_a_low_label_without_letters_is_still_reported(self):
        self.assertEqual([check for check, _ in run_text_centre("-")], ["text-centre"])

    def test_a_four_is_measured_from_its_foot_not_its_crossbar(self):
        four = [2, 2, 2, 2, 5, 1, 1]

        centre = gui_lint.cap_band_centre(four, 7, True, 7)

        self.assertEqual(centre, 3.5)


class OverflowTest(unittest.TestCase):
    def test_text_in_a_declared_chip_over_a_texture_tile_is_held_to_the_chip(self):
        layout = {"guiScale": 1, "guiWidth": 200, "guiHeight": 120, "screen": "machine",
                  "boxes": [{"order": 0, "kind": "texture", "x": 40, "y": 10, "w": 16, "h": 16, "text": "minecraft:textures/block/stone",
                             "interactive": False},
                            {"order": 1, "kind": "chip", "x": 50, "y": 12, "w": 40, "h": 11, "text": "", "interactive": False,
                             "fg": 0xFF1E1E1E, "bg": 0xFFFAFAFA},
                            {"order": 2, "kind": "text", "x": 52, "y": 14, "w": 30, "h": 8, "text": "Pour", "fg": 0xFF1E1E1E, "size": 9, "cap": 7, "baseline": 21,
                             "interactive": False}]}
        image = Image.new("RGB", (200, 120), (0xFA, 0xFA, 0xFA))

        found = gui_lint.check(layout, image)

        self.assertEqual([f for f in found if f["check"] == "overflow"], [])


if __name__ == "__main__":
    unittest.main()
