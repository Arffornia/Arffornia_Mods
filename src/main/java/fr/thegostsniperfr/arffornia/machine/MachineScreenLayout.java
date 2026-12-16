package fr.thegostsniperfr.arffornia.machine;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a machine screen puts its slots (decision 2026-12-16: the vanilla frame, inputs on the left, the machine drawn
 * in the middle, outputs on the right). The menu places its slots from it on both sides; the screen draws its diagram
 * around them. Positions are those of the item, one pixel inside the slot frame, as vanilla's {@code Slot}.
 */
public record MachineScreenLayout(List<Pos> inputs, List<Pos> outputs, Pos fuel) {
    public static final int WIDTH = 200;
    public static final int HEIGHT = 222;
    public static final int INVENTORY_X = (WIDTH - 9 * 18) / 2 + 1;
    public static final int INVENTORY_Y = HEIGHT - 82;
    public static final int INVENTORY_LABEL_Y = HEIGHT - 94;
    public static final int OUTPUT_X = WIDTH - 26;
    private static final int SLOT = 18;

    public record Pos(int x, int y) {
    }

    public static MachineScreenLayout of(ResourceLocation machine, SlotLayout slots) {
        List<Pos> inputs = new ArrayList<>();
        List<Pos> outputs = new ArrayList<>();
        String path = machine.getPath();
        if (slots.inputs() == 4) {
            for (int i = 0; i < 4; i++) {
                inputs.add(new Pos(10 + (i % 2) * SLOT, 18 + (i / 2) * SLOT));
            }
        } else if (path.equals("smelter") || path.equals("alloy_furnace") || slots.inputs() == 3) {
            for (int i = 0; i < slots.inputs(); i++) {
                inputs.add(new Pos(10 + (i % 3) * SLOT, 18 + (i / 3) * SLOT));
            }
        } else {
            int top = 54 - slots.inputs() * SLOT / 2;
            for (int i = 0; i < slots.inputs(); i++) {
                inputs.add(new Pos(10, top + i * SLOT));
            }
        }
        int outputTop = slots.outputs() == 1 ? 80 : 71;
        for (int i = 0; i < slots.outputs(); i++) {
            outputs.add(new Pos(OUTPUT_X - (i / 3) * SLOT, outputTop + (i % 3) * SLOT));
        }
        return new MachineScreenLayout(List.copyOf(inputs), List.copyOf(outputs), new Pos(10, 87));
    }
}
