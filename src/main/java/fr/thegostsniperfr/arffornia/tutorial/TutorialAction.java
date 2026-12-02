package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonObject;

/** One action of {@code on_enter}, {@code on_complete} or {@code solution}: its type and its arguments, validated at load. */
public record TutorialAction(String type, JsonObject args) {
    public String string(String key) {
        return args.get(key).getAsString();
    }

    public int integer(String key, int fallback) {
        return args.has(key) ? args.get(key).getAsInt() : fallback;
    }
}
