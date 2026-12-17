import json
import tempfile
import unittest
from pathlib import Path

import check


def server_result(smelter_us=5.0, delta=1.0, working=50, bytes_per_second=1000.0, extra_types=()):
    entities = {"arffornia:smelter": {"count": 50, "mean_us_per_entity": smelter_us, "p95_us_per_entity": smelter_us, "total_us_per_tick": smelter_us * 50}}
    for type_id in extra_types:
        entities[type_id] = {"count": 1, "mean_us_per_entity": 1.0, "p95_us_per_entity": 1.0, "total_us_per_tick": 1.0}
    return {
        "commit": "abc", "env": {"cpus": 8, "java": "21"},
        "scenario": {"masters": 50, "masters_by_type": {"arffornia:smelter": {"count": 50, "working_at_start": 50, "working_at_end": working}}},
        "mspt": {"baseline": {"median_ms": 1.0}, "loaded": {"median_ms": 1.0 + delta, "p95_ms": 3.0}, "delta_median_ms": delta},
        "block_entities": entities,
        "network": {"bytes_per_second": bytes_per_second, "by_kind": {"be_data:arffornia:smelter": {"bytes_per_second": bytes_per_second}}},
    }


BUDGETS = {
    "ci_time_factor": 3,
    "server": {"delta_mspt_median_ms": 2, "loaded_mspt_p95_ms": 10, "working_fraction": {"arffornia:smelter": 0.9},
               "block_entities": {"arffornia:smelter": {"mean_us_per_entity": 10}}},
    "network": {"bytes_per_second": 5000, "by_kind_bytes_per_second": {"be_data:arffornia:smelter": 5000}},
    "client": {"reference_view": "sky", "delta_median_ms": 2, "views": {}},
    "models": {"world": {"cubes": 10, "bones": 3}, "world_lod": {"cubes": 4, "bones": 2, "max_share_of_world": 0.5},
               "gui_cutaway": {"cubes": 30, "bones": 6}, "overrides": {"world:tower": {"cubes": 20}}},
}


class CheckTest(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp())
        self.budgets = self.dir / "budgets.json"
        self.budgets.write_text(json.dumps(BUDGETS))

    def run_results(self, result, *extra):
        path = self.dir / "server.json"
        path.write_text(json.dumps(result))
        return check.main(["--budgets", str(self.budgets), "results", "--server", str(path), *extra])

    def test_results_pass_within_budgets(self):
        self.assertEqual(self.run_results(server_result()), 0)

    def test_results_fail_when_an_entity_type_is_over_its_budget(self):
        self.assertEqual(self.run_results(server_result(smelter_us=11)), 1)

    def test_results_scale_time_budgets_on_ci_but_not_bytes(self):
        self.assertEqual(self.run_results(server_result(smelter_us=25), "--ci"), 0)
        self.assertEqual(self.run_results(server_result(bytes_per_second=6000), "--ci"), 1)

    def test_results_accept_a_waived_value_up_to_its_ratchet_only(self):
        budgets = dict(BUDGETS, waivers={"network:be_data:arffornia:smelter": {"limit": 8000, "issue": "#1"},
                                         "network:clientbound bytes/s, whole factory": {"limit": 8000, "issue": "#1"}})
        self.budgets.write_text(json.dumps(budgets))
        self.assertEqual(self.run_results(server_result(bytes_per_second=7000)), 0)
        self.assertEqual(self.run_results(server_result(bytes_per_second=9000)), 1)

    def test_results_fail_when_machines_stopped_working(self):
        self.assertEqual(self.run_results(server_result(working=10)), 1)

    def test_results_fail_when_a_ticking_type_has_no_budget(self):
        self.assertEqual(self.run_results(server_result(extra_types=["arffornia:new_machine"])), 1)

    def write_geo(self, rel, cubes, bones=1):
        path = self.dir / "assets" / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        bone_list = [{"name": f"b{i}", "cubes": [{}] * (cubes if i == 0 else 0)} for i in range(bones)]
        path.write_text(json.dumps({"minecraft:geometry": [{"bones": bone_list}]}))

    def run_models(self, java=None):
        args = ["--budgets", str(self.budgets), "models", str(self.dir / "assets")]
        return check.main(args + ([str(java)] if java else []))

    def test_models_pass_within_budgets_with_overrides(self):
        self.write_geo("geo/block/smelter.geo.json", 8)
        self.write_geo("geo/block/tower.geo.json", 18)
        self.assertEqual(self.run_models(), 0)

    def test_models_fail_when_a_world_model_is_over_budget(self):
        self.write_geo("geo/block/smelter.geo.json", 11)
        self.assertEqual(self.run_models(), 1)

    def test_models_give_gui_cutaways_their_own_larger_budget(self):
        self.write_geo("geo/block/smelter.geo.json", 8)
        self.write_geo("geo/gui/smelter.geo.json", 25)
        self.assertEqual(self.run_models(), 0)

    def test_models_fail_when_a_lod_model_is_not_much_lighter(self):
        self.write_geo("geo/block/smelter.geo.json", 6)
        self.write_geo("geo/block/lod/smelter.geo.json", 4)
        self.assertEqual(self.run_models(), 1)

    def test_models_fail_when_a_world_renderer_names_a_gui_model(self):
        self.write_geo("geo/block/smelter.geo.json", 8)
        java = self.dir / "java" / "client" / "machine" / "SmelterRenderer.java"
        java.parent.mkdir(parents=True)
        java.write_text('ResourceLocation m = id("geo/gui/smelter.geo.json");')
        self.assertEqual(self.run_models(self.dir / "java"), 1)

    def test_fps_converts_scene_lines_to_json(self):
        fps = self.dir / "fps.txt"
        fps.write_text("perf_sky_fps frames=600 mean_ms=2.00 median_ms=1.90 p95_ms=2.50 fps=500.0\n")
        out = self.dir / "client.json"
        self.assertEqual(check.main(["fps", str(fps), str(out), "--gpu", "test"]), 0)
        self.assertEqual(json.loads(out.read_text())["views"][0]["p95_ms"], 2.5)


if __name__ == "__main__":
    unittest.main()
