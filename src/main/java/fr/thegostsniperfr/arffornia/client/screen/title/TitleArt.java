package fr.thegostsniperfr.arffornia.client.screen.title;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

/** {@code textures/gui/title/menu/menu.json}, written by Arffornia_Assets {@code concepts/game-menu-2/export.mjs}. */
record TitleArt(Map<String, Place> places, Map<String, Stage> stages, Map<String, int[]> plates, int[] word) {
    /** A place behind the menu in its own pixels; {@code focus} is the share of its width where its main machine stands. */
    record Place(int w, int h, @SerializedName("to") float focus, List<Strip> regions, List<float[]> smoke, @Nullable Box near) {}

    record Box(int x, int y, int w, int h) {}

    /** The frames of a machine's moving part, {@code cols} a row, drawn over the still picture at (x, y). */
    record Strip(int x, int y, int w, int h, int frames, int cols, float fps, float len) {
        int frame(float seconds) {
            float rate = fps > 0 ? fps : frames / len;
            return Math.floorMod((int) Math.floor(seconds * rate), frames);
        }

        int rows() {
            return (frames + cols - 1) / cols;
        }
    }

    /** A small stage: the visible box of its picture, its centre, and {@code k} picture pixels a block. */
    record Stage(int x, int y, int w, int h, float cx, float cy, float k, @Nullable Strip anim) {}

    static TitleArt parse(String json) {
        return new Gson().fromJson(json, TitleArt.class);
    }
}
