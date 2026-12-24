package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanView;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The names of a machine's ports along the two sides of its 3D view, each with a line to its port. */
final class PortLabels {
    private static final float H = 15;
    private static final float EDGE = 6;
    private static final float GAP = 3;
    private static final float ICON = 11;
    private static final float ELBOW = 5;
    private static final float DOT = 2.2F;
    private static final float TOP = 6;
    private static final float TOP_UNDER_HINT = 17;
    private static final float BOTTOM = 28;
    /** Above the layer slider. */
    private static final float BOTTOM_RIGHT = LayerSlider.HEIGHT + 9;
    private static final float MIN_SIDE = 48;
    private static final int LINE = 0xFFFFD9A0;
    private static final int LINE_EDGE = 0xBF120C13;
    private static final int FILL = 0xFF1B131D;
    private static final int FILL_LIT = 0xFF4A3A4F;

    private static final class Label {
        private final Block block;
        private final Component name;
        private final float width;
        private final Vec2 at;
        private final boolean isFacing;
        private boolean isRight;
        private float y;

        private Label(MachineSheet.Port port, MultiblockDefinition machine, PlanView view) {
            block = port.block().state().getBlock();
            name = name(block, machine);
            width = 2 + PlanIcons.itemSize(ICON) + 3 + ArfKit.width(name, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION) + 4;
            Direction front = port.front();
            at = view.project(port.block().pos(), Vec3.atCenterOf(port.block().pos()).relative(front, 0.5));
            isFacing = view.faces(front);
        }

        private float left(int viewWidth) {
            return isRight ? viewWidth - width - EDGE : EDGE;
        }

        /** Where the line leaves a label at height {@code y}: its side or, for a port above or below it, its top or bottom edge. */
        private Vec2 start(int viewWidth, float y) {
            float left = left(viewWidth);
            boolean isBeside = isRight ? at.x < left - ELBOW : at.x > left + width + ELBOW;
            return isBeside ? new Vec2(isRight ? left : left + width, y + H / 2)
                    : new Vec2(Math.clamp(at.x, left + ELBOW, left + width - ELBOW), at.y > y ? y + H : y);
        }

        private Vec2 elbow(int viewWidth, float y) {
            Vec2 start = start(viewWidth, y);
            if (start.y == y + H / 2) {
                return new Vec2(isRight ? start.x - ELBOW : start.x + ELBOW, start.y);
            }
            return new Vec2(start.x, start.y + (start.y > y ? ELBOW : -ELBOW));
        }
    }

    private final Map<Block, Boolean> sides = new HashMap<>();
    private List<Label> labels = List.of();
    private int width;

    /** A machine may name what goes through one of its ports. */
    static Component name(Block block, MultiblockDefinition machine) {
        String port = block == machine.trigger() ? "controller" : BuiltInRegistries.BLOCK.getKey(block).getPath();
        String own = "gui.arffornia.guide.port." + machine.id().getPath() + "." + port;
        return Component.translatable(Language.getInstance().has(own) ? own : "gui.arffornia.guide.port." + port);
    }

    /** The room the labels need beside the machine. */
    static float side(MachineSheet sheet, int viewWidth) {
        float widest = (float) sheet.ports().stream().map(port -> name(port.block().state().getBlock(), sheet.plan().definition()))
                .mapToDouble(name -> 9 + PlanIcons.itemSize(ICON) + ArfKit.width(name, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION)).max().orElse(0);
        return Math.min(Math.max(MIN_SIDE, widest + 8), viewWidth * 0.25F);
    }

    void clear() {
        labels = List.of();
    }

    void place(MachineSheet sheet, PlanView view, int width, int height, int layer, boolean isMachine, boolean hasHint) {
        this.width = width;
        Block controller = sheet.plan().definition().trigger();
        labels = new ArrayList<>(sheet.ports().stream().filter(port -> layer == 0 || port.block().pos().getY() < layer)
                .filter(port -> !isMachine || !port.block().state().is(controller)).map(port -> new Label(port, sheet.plan().definition(), view))
                // of several ports of a kind, one is named, on the side the player sees
                .collect(Collectors.toMap(label -> label.block, Function.identity(), (known, other) -> known.isFacing || !other.isFacing ? known : other, LinkedHashMap::new)).values());
        for (Label label : labels) {
            float off = (label.at.x - width / 2F) / width;
            // a port near the middle keeps its side, so its label does not jump while the machine turns
            label.isRight = !sides.containsKey(label.block) || Math.abs(off) > 0.05F ? off >= 0 : sides.get(label.block);
            sides.put(label.block, label.isRight);
        }
        for (boolean isRight : new boolean[]{false, true}) {
            stack(labels.stream().filter(label -> label.isRight == isRight).sorted(Comparator.comparingDouble(label -> label.at.y)).toList(),
                    isRight || !hasHint ? TOP : TOP_UNDER_HINT, height - (isRight ? BOTTOM_RIGHT : BOTTOM) - H);
        }
        for (int pass = 0; pass < 3; pass++) {
            for (Label upper : labels) {
                for (Label lower : labels) {
                    if (upper != lower && upper.isRight == lower.isRight && upper.y < lower.y && cross(upper, upper.y, lower, lower.y)
                            && !cross(upper, lower.y, lower, upper.y)) {
                        float swapped = upper.y;
                        upper.y = lower.y;
                        lower.y = swapped;
                    }
                }
            }
        }
        for (Label label : labels) {
            boolean isUnder = label.isRight ? label.at.x > width - label.width - EDGE - GAP : label.at.x < label.width + EDGE + GAP;
            if (isUnder && label.at.y > label.y - GAP && label.at.y < label.y + H + GAP) {
                label.y = Math.max(ELBOW, label.at.y - H - ELBOW);
            }
            label.y = ArfKit.pixel(label.y);
        }
    }

    private static void stack(List<Label> labels, float top, float bottom) {
        float next = top;
        for (Label label : labels) {
            label.y = Math.max(next, Math.min(bottom, label.at.y - H / 2));
            next = label.y + H + GAP;
        }
        float limit = bottom;
        for (Label label : labels.reversed()) {
            label.y = Math.max(top, Math.min(label.y, limit));
            limit = label.y - H - GAP;
        }
    }

    /** Whether the lines of two labels would cross with the labels at these heights. */
    private boolean cross(Label a, float ay, Label b, float by) {
        Vec2 from = a.elbow(width, ay), other = b.elbow(width, by);
        return side(from.x, from.y, other.x, other.y, b.at.x, b.at.y) != side(a.at.x, a.at.y, other.x, other.y, b.at.x, b.at.y)
                && side(other.x, other.y, from.x, from.y, a.at.x, a.at.y) != side(b.at.x, b.at.y, from.x, from.y, a.at.x, a.at.y);
    }

    private static float side(float px, float py, float ax, float ay, float bx, float by) {
        return Math.signum((bx - ax) * (py - ay) - (by - ay) * (px - ax));
    }

    Optional<Block> at(double x, double y) {
        return labels.stream().filter(label -> x >= label.left(width) && x < label.left(width) + label.width && y >= label.y && y < label.y + H)
                .map(label -> label.block).findFirst();
    }

    /** The middle of the top edge of the label at (x, y), when its port is on a side the player does not see. */
    Optional<Vec2> hiddenAt(double x, double y) {
        return labels.stream().filter(label -> !label.isFacing && at(x, y).filter(block -> block == label.block).isPresent())
                .map(label -> new Vec2(label.left(width) + label.width / 2, label.y)).findFirst();
    }

    void draw(GuiGraphics g, @Nullable Block lit) {
        for (Label label : labels) {
            Vec2 from = label.start(width, label.y);
            Vec2 elbow = label.elbow(width, label.y);
            ArfKit.stroke(g, LINE_EDGE, from.x, from.y, elbow.x, elbow.y, 2.4F);
            ArfKit.stroke(g, LINE_EDGE, elbow.x, elbow.y, label.at.x, label.at.y, 2.4F);
            ArfKit.stroke(g, LINE, from.x, from.y, elbow.x, elbow.y, 0.8F);
            line(g, elbow.x, elbow.y, label.at.x, label.at.y, label.isFacing);
            dot(g, label.at, DOT + 0.4F, label.isFacing ? 0xFF120C13 : LINE);
            dot(g, label.at, DOT - 0.4F, label.isFacing ? LINE : 0xFF17101A);
        }
        for (Label label : labels) {
            float x = ArfKit.pixel(label.left(width));
            boolean isLit = label.block == lit;
            ArfPlate.box(g, x, label.y, label.width, H, isLit ? LINE : ArfPlate.KEY_EDGE, isLit ? FILL_LIT : FILL);
            float icon = PlanIcons.itemSize(ICON);
            TutorialPaint.item(g, new ItemStack(label.block), x + 2 + icon / 2, label.y + H / 2, icon);
            ArfKit.centredText(g, label.name, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + 5 + icon, label.y, H, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
            GuiLint.box(g, "button", x, label.y, label.width, H, ArfPlate.KEY_EDGE, 0, label.name.getString(), true);
        }
    }

    /** Dashed when the port is on a side the player does not see. */
    private static void line(GuiGraphics g, float x1, float y1, float x2, float y2, boolean isFacing) {
        float length = (float) Math.hypot(x2 - x1, y2 - y1);
        float dash = isFacing ? length : 2;
        for (float at = 0; at < length; at += isFacing ? length : 3.6F) {
            float a = at / length, b = Math.min(1, (at + dash) / length);
            ArfKit.stroke(g, LINE, x1 + (x2 - x1) * a, y1 + (y2 - y1) * a, x1 + (x2 - x1) * b, y1 + (y2 - y1) * b, 0.8F);
        }
    }

    private static void dot(GuiGraphics g, Vec2 at, float radius, int colour) {
        float cut = radius * 0.586F;
        ArfKit.chamfer(g, at.x - radius, at.y - radius, 2 * radius, 2 * radius, cut, cut, cut, cut, colour);
    }
}
