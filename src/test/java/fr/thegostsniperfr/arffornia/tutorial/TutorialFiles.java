package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** A valid tutorial file to change one field at a time in tests. */
final class TutorialFiles {
    static final String VALID = """
            {
              "format": "arffornia.tutorial/1",
              "id": "arffornia:new_player",
              "version": 1,
              "title": "tutorial.arffornia.new_player.title",
              "minutes": 4,
              "space": {"type": "instanced", "template": "arffornia:tutorial/factory_v1", "party_max": 4},
              "requires": [],
              "rewards": [{"type": "key", "crate": "arffornia:streak", "count": 1}],
              "steps": [
                {
                  "id": "arrival",
                  "objective": "tutorial.arffornia.new_player.arrival.objective",
                  "complete_when": {"trigger": "cinematic_done"},
                  "solution": [{"type": "client_report", "trigger": "cinematic_done"}]
                },
                {
                  "id": "pick_goal",
                  "objective": "tutorial.arffornia.new_player.pick_goal.objective",
                  "hint": {"en": "Press G", "fr": "Appuie sur G"},
                  "on_enter": [
                    {"type": "highlight", "target": {"viewer_card": "first_power"}},
                    {"type": "hud", "icon": "arffornia:space_elevator"}
                  ],
                  "complete_when": {"trigger": "milestone_targeted", "milestone": "first_power"},
                  "on_complete": [{"type": "power_on", "group": "elevator_lights"}, {"type": "sound", "id": "arffornia:tutorial.step"}],
                  "solution": [{"type": "target_milestone", "milestone": "first_power"}]
                }
              ]
            }
            """;

    private TutorialFiles() {
    }

    static JsonObject valid() {
        return JsonParser.parseString(VALID).getAsJsonObject();
    }

    static JsonObject step(JsonObject file, int index) {
        return file.getAsJsonArray("steps").get(index).getAsJsonObject();
    }
}
