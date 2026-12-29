package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** The names in the scene of a lesson: a row over it and a row under it, each name with a line to what it names. */
final class LessonNotes {
    private static final float H = 15;
    private static final float EDGE = 6;
    private static final float GAP = 4;
    private static final float DOT = 2.2F;
    private static final int LINE = 0xFFFFD9A0;
    private static final int LINE_EDGE = 0xBF120C13;
    private static final int FILL = 0xFF1B131D;
    private static final int INK = 0xFF1B0F05;

    private record Name(Component text, float width, Vec2 at, boolean isMain) {
    }

    private LessonNotes() {
    }

    /** @param top the room the hint takes over the names */
    static void draw(GuiGraphics g, List<Lesson.Note> notes, Function<Lesson.Note, Component> words, LessonView view, int width, int height, float top) {
        for (boolean isBelow : new boolean[] {false, true}) {
            List<Name> row = notes.stream().filter(note -> note.isBelow() == isBelow).map(note -> {
                Component text = words.apply(note);
                return new Name(text, ArfKit.width(text, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) + 10, view.project(note.at()), note.box().isPresent());
            }).sorted(Comparator.comparingDouble(name -> name.at().x)).toList();
            float y = ArfKit.pixel(isBelow ? height - H - EDGE : top);
            List<Float> lefts = spread(row.stream().map(name -> name.at().x - name.width() / 2).toList(), row.stream().map(Name::width).toList(), EDGE, width - EDGE);
            for (int i = 0; i < row.size(); i++) {
                line(g, row.get(i), lefts.get(i), isBelow ? y : y + H, width, height);
            }
            for (int i = 0; i < row.size(); i++) {
                box(g, row.get(i), ArfKit.pixel(lefts.get(i)), y);
            }
        }
    }

    /** Moves boxes that would touch apart, in their order, between {@code from} and {@code to}. */
    static List<Float> spread(List<Float> wanted, List<Float> widths, float from, float to) {
        List<Float> lefts = new ArrayList<>(wanted);
        float next = from;
        for (int i = 0; i < lefts.size(); i++) {
            lefts.set(i, Math.max(next, lefts.get(i)));
            next = lefts.get(i) + widths.get(i) + GAP;
        }
        float limit = to;
        for (int i = lefts.size() - 1; i >= 0; i--) {
            lefts.set(i, Math.min(lefts.get(i), limit - widths.get(i)));
            limit = lefts.get(i) - GAP;
        }
        return lefts;
    }

    private static void line(GuiGraphics g, Name name, float left, float edge, int width, int height) {
        Vec2 at = new Vec2(Math.clamp(name.at().x, 2, width - 2), Math.clamp(name.at().y, 2, height - 2));
        float from = Math.clamp(at.x, left + 6, left + name.width() - 6);
        ArfKit.stroke(g, LINE_EDGE, from, edge, at.x, at.y, 2.4F);
        ArfKit.stroke(g, LINE, from, edge, at.x, at.y, 0.8F);
        dot(g, at, DOT + 0.4F, 0xFF120C13);
        dot(g, at, DOT - 0.4F, LINE);
    }

    private static void dot(GuiGraphics g, Vec2 at, float radius, int colour) {
        ArfKit.chamfer(g, at.x - radius, at.y - radius, 2 * radius, 2 * radius, 0, 0, 0, 0, colour);
    }

    private static void box(GuiGraphics g, Name name, float x, float y) {
        int fill = name.isMain() ? ArfPlate.GAUGE : FILL;
        ArfPlate.box(g, x, y, name.width(), H, name.isMain() ? ArfPlate.GAUGE : ArfPlate.KEY_EDGE, fill);
        ArfKit.centredText(g, name.text(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + name.width() / 2, y, H, name.isMain() ? INK : ArfPlate.TEXT, TutorialPaint.Align.CENTER);
        GuiLint.box(g, "label", x, y, name.width(), H, fill, 0, name.text().getString(), false);
    }
}
