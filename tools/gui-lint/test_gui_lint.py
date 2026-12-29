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


def clickable(order, kind, x, y, w, h):
    return {"order": order, "kind": kind, "x": x, "y": y, "w": w, "h": h, "text": "", "interactive": True, "bg": 0, "fg": 0}


def checks(*boxes):
    layout = {"screen": "machine_sheet", "guiScale": GUI, "guiWidth": 200, "guiHeight": 120, "windowWidth": 400, "windowHeight": 240, "boxes": list(boxes)}
    return [v["check"] for v in gui_lint.check(layout, Image.new("RGB", (400, 240), (0, 0, 0)))]


def is_thin(text, font, size):
    return gui_lint.thin_text({"text": text, "font": font, "size": size}) is not None


class ThinTextTest(unittest.TestCase):
    def test_a_medium_weight_at_a_small_size_is_reported(self):
        self.assertTrue(is_thin("Menu", "arffornia:body/p18", 9))

    def test_a_medium_weight_in_a_title_is_fine(self):
        self.assertFalse(is_thin("Menu", "arffornia:body/p28", 14))

    def test_a_counter_out_of_the_square_bold_face_is_reported(self):
        self.assertTrue(is_thin("1 / 5", "arffornia:text_strong/p18", 9))

    def test_a_counter_in_the_square_bold_face_is_fine(self):
        self.assertFalse(is_thin("1 / 5", "arffornia:display/p18", 9))

    def test_minecrafts_own_font_is_fine(self):
        self.assertFalse(is_thin("1 / 5", "minecraft:default", 9))


class SurfaceTest(unittest.TestCase):
    """A 3D view of 100x80 at (10, 10), registered after its own buttons."""
    VIEW = clickable(5, "surface", 10, 10, 100, 80)

    def test_the_buttons_of_a_view_may_lie_on_it(self):
        self.assertNotIn("overlap", checks(clickable(1, "widget", 20, 60, 40, 20), self.VIEW))

    def test_a_button_partly_on_the_view_is_reported(self):
        self.assertIn("overlap", checks(clickable(1, "widget", 90, 40, 60, 20), self.VIEW))

    def test_a_button_on_the_view_that_is_asked_after_it_is_reported(self):
        self.assertIn("overlap", checks(self.VIEW, clickable(6, "widget", 20, 60, 40, 20)))

    def test_a_view_as_wide_as_a_button_is_not_taken_for_it(self):
        self.assertIn("overlap", checks(clickable(1, "widget", 10, 85, 100, 20), self.VIEW))

    def test_a_view_past_the_screen_is_reported(self):
        self.assertIn("fit", checks(clickable(1, "surface", 120, 10, 100, 80)))

    def test_a_toast_over_the_view_is_reported(self):
        self.assertIn("toast-cover", checks(self.VIEW, dict(clickable(6, "tracker", 90, 10, 60, 30), interactive=False)))


class StackedButtonsTest(unittest.TestCase):
    """The kit draws a 17 px button as a face of 14 px over its lip; the screen registers the whole."""

    @staticmethod
    def stacked(step):
        return checks(clickable(0, "button", 20, 20, 60, 14), clickable(1, "button", 20, 20 + step, 60, 14),
                      clickable(2, "widget", 20, 20, 60, 17), clickable(3, "widget", 20, 20 + step, 60, 17))

    def test_click_boxes_that_overlap_under_the_faces_are_reported(self):
        self.assertIn("overlap", self.stacked(15))

    def test_buttons_one_under_the_other_are_fine(self):
        self.assertNotIn("overlap", self.stacked(17))


class TextCentreTest(unittest.TestCase):
    def test_edit_box_cursor_is_not_held_to_the_centring_rule(self):
        self.assertEqual(run_text_centre("_"), [])

    def test_a_low_label_without_letters_is_still_reported(self):
        self.assertEqual([check for check, _ in run_text_centre("-")], ["text-centre"])

    def test_fours_and_sevens_are_measured_by_their_font_baseline(self):
        for text in ("4", "7/7"):
            self.assertEqual(run_text_centre(text), [])
            self.assertEqual([check for check, _ in run_text_centre(text, baseline=21)], ["text-centre"])


def slot_border_checks(kind, size, pitch):
    """What a 2 x 2 grid of slots of this kind, frame size and pitch fails."""
    boxes = [{"order": i, "kind": kind, "x": 10 + i % 2 * pitch, "y": 10 + i // 2 * pitch, "w": size, "h": size, "pixelScale": GUI} for i in range(4)]
    found = []
    gui_lint.slot_borders({"guiScale": GUI}, boxes, lambda check, box, detail: found.append(check))
    return found


class SlotBorders(unittest.TestCase):
    def test_slots_that_share_their_border_line_pass(self):
        self.assertEqual(slot_border_checks("slot", 19, 18), [])

    def test_slots_that_stand_apart_pass(self):
        self.assertEqual(slot_border_checks("slot", 24, 27), [])

    def test_frames_that_touch_draw_the_border_twice(self):
        self.assertEqual(set(slot_border_checks("slot", 18, 18)), {"slot-border"})

    def test_frames_drawn_by_hand_as_fills_are_caught_too(self):
        self.assertEqual(set(slot_border_checks("fill", 18, 18)), {"slot-border"})


def one_sided_checks(*rules):
    """What a 100x20 card at (10, 10) fails with these lines (x, width) down its height."""
    boxes = [{"order": 0, "kind": "card", "x": 10, "y": 10, "w": 100, "h": 20, "bg": 0}]
    boxes += [{"order": i + 1, "kind": "fill", "x": x, "y": 12, "w": w, "h": 17, "bg": 0xFFFF7300} for i, (x, w) in enumerate(rules)]
    found = []
    gui_lint.one_sided_borders(boxes, lambda check, box, detail: found.append(check))
    return found


def lid_checks(*lids):
    """What a 100x20 card at (10, 10) fails with these lines (y, height) along its width."""
    boxes = [{"order": 0, "kind": "card", "x": 10, "y": 10, "w": 100, "h": 20, "bg": 0}]
    boxes += [{"order": i + 1, "kind": "fill", "x": 12, "y": y, "w": 96, "h": h, "bg": 0xFFFF7300} for i, (y, h) in enumerate(lids)]
    found = []
    gui_lint.one_sided_borders(boxes, lambda check, box, detail: found.append(check))
    return found


class OneSidedBorders(unittest.TestCase):
    def test_a_coloured_line_on_the_left_only_is_reported(self):
        self.assertEqual(one_sided_checks((10, 2)), ["one-sided-border"])

    def test_an_edge_all_round_passes(self):
        self.assertEqual(one_sided_checks((10, 1), (109, 1)), [])

    def test_a_line_inside_the_card_is_no_border(self):
        self.assertEqual(one_sided_checks((50, 2)), [])

    def test_a_coloured_line_on_the_top_only_is_reported(self):
        self.assertEqual(lid_checks((10, 2)), ["one-sided-border"])

    def test_a_line_on_the_top_and_the_bottom_passes(self):
        self.assertEqual(lid_checks((10, 1), (29, 1)), [])


if __name__ == "__main__":
    unittest.main()
