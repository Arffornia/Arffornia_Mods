package fr.thegostsniperfr.arffornia.machine;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a machine screen puts its slots (owner pick 2026-12-16, docs design/game-screens.md): inputs in a column on the
 * left with the fire under them, the process window in the middle, the progress arrow and the 26 px result slot on the
 * right, and under them direction B's corner: the second output under the arrow's head and the tank's glass gauge in the
 * bottom-right corner. The menu places its slots from it on both sides; the screen draws around them. Positions are those of the item, one pixel inside the slot frame, as vanilla's {@code Slot}.
 */
public record MachineScreenLayout(List<Pos> inputs, List<Pos> outputs, Pos fuel) {
    public static final int WIDTH = 190;
    public static final int HEIGHT = 222;
    public static final int INVENTORY_X = (WIDTH - 9 * 18) / 2 + 1;
    public static final int INVENTORY_Y = HEIGHT - 82;
    public static final int INVENTORY_LABEL_Y = HEIGHT - 94;
    /** The process window's frame. */
    public static final int WINDOW_X = 27;
    public static final int WINDOW_Y = 19;
    public static final int WINDOW_W = 106;
    public static final int WINDOW_H = 106;
    /** The furnace arrow from the window to the result slot. */
    public static final int ARROW_X = WINDOW_X + WINDOW_W;
    public static final int ARROW_Y = 44;
    /** The 26 px result slot's frame; the first output's item sits 5 px inside it. */
    public static final int BIG_SLOT_X = 157;
    public static final int BIG_SLOT_Y = 39;
    /** The tank's glass gauge in the bottom-right corner, right-aligned with the result slot, its fluid drop above it. */
    public static final int GAUGE_W = 12;
    public static final int GAUGE_X = BIG_SLOT_X + 26 - GAUGE_W;
    public static final int GAUGE_Y = 78;
    public static final int GAUGE_H = WINDOW_Y + WINDOW_H - GAUGE_Y;
    /** The second output's item, under the arrow's head and overlapping the result slot's left edge, clear of the gauge. */
    public static final int SECOND_OUTPUT_X = 147;
    private static final int INPUT_X = 8;
    private static final int SLOT = 18;

    public record Pos(int x, int y) {
    }

    public static MachineScreenLayout of(ResourceLocation machine, SlotLayout slots) {
        List<Pos> inputs = new ArrayList<>();
        for (int i = 0; i < slots.inputs(); i++) {
            inputs.add(new Pos(INPUT_X, WINDOW_Y + 1 + i * SLOT));
        }
        List<Pos> outputs = new ArrayList<>();
        for (int i = 0; i < slots.outputs(); i++) {
            outputs.add(i == 0 ? new Pos(BIG_SLOT_X + 5, BIG_SLOT_Y + 5) : new Pos(SECOND_OUTPUT_X, BIG_SLOT_Y + 33 + (i - 1) * SLOT));
        }
        int flameY = WINDOW_Y + slots.inputs() * SLOT + 1;
        return new MachineScreenLayout(List.copyOf(inputs), List.copyOf(outputs), new Pos(INPUT_X, flameY + 16));
    }

    /** The flame meter above the fuel slot. */
    public Pos flame() {
        return new Pos(fuel.x() + 1, fuel.y() - 16);
    }
}
