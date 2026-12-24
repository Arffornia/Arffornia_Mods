package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The plate over a machine being built: its name, how far it is and which blocks are still missing. It says less from
 * farther away. Drawn in GUI pixels at the place the world point projects to, so its text stays sharp. Sizes are GUI pixels.
 */
final class BuildSign {
    /** How much a sign says, by the distance from the eye to the structure. */
    enum Reach {
        NEAR, MIDDLE, FAR;

        static final double NEAR_BLOCKS = 6;
        static final double MIDDLE_BLOCKS = 12;

        static Reach of(double blocks) {
            return blocks <= NEAR_BLOCKS ? NEAR : blocks <= MIDDLE_BLOCKS ? MIDDLE : FAR;
        }
    }

    enum Tone {
        PLAIN(ArfPlate.EDGE, ArfPlate.SOFT), WRONG(ArfPlate.EDGE_WRONG, ArfPlate.SOFT_WRONG), DONE(ArfPlate.EDGE_DONE, ArfPlate.SOFT_DONE);

        final int edge;
        final int soft;

        Tone(int edge, int soft) {
            this.edge = edge;
            this.soft = soft;
        }
    }

    /** One kind of block still to place; {@code carried} is how many the player has on them. */
    record Part(ItemStack item, int left, int carried) {
        int lacking() {
            return Math.max(0, left - carried);
        }
    }

    /** The block that stands in the way, crossed out, and the one that goes there; {@code wanted} is empty when the place must stay free. */
    record Swap(ItemStack found, ItemStack wanted, Component name) {
    }

    /**
     * @param shortTitle what the sign is reduced to from farther away
     * @param built      the filled share of the gauge, negative for no gauge
     */
    record Content(Tone tone, ItemStack item, MultiblockDefinition machine, Component title, Component line, Component shortTitle, Component farTitle,
                   float built, List<Part> parts, List<Swap> swaps) {
        int lacking() {
            return parts.stream().mapToInt(Part::lacking).sum();
        }
    }

    private static final float TITLE = 12;
    private static final float TEXT = ArfKit.CAPTION;
    private static final float COUNT = ArfKit.BODY;
    private static final float TITLE_H = 13;
    private static final float LINE_H = 11;
    private static final int CUT = 4;
    private static final int GAP = 5;
    private static final int PART_GAP = 6;
    private static final int ROW_GAP = 3;
    private static final int COUNT_GAP = 2;
    private static final int PARTS_PER_ROW = 4;
    private static final int GAUGE_H = 3;
    private static final int MARGIN = 4;
    private static final int[] MACHINE_ICONS = {32, 48, 64, 96};

    private BuildSign() {
    }

    /** The size closest to {@code size} at which an item's texels are whole physical pixels. */
    private static float itemSize(float size) {
        double pixels = FitScale.pixelScale();
        return (float) (Math.max(1, Math.round(size * pixels / 16)) * 16 / pixels);
    }

    private static int machineIcon(float size) {
        double wanted = size * FitScale.pixelScale();
        return IntStream.of(MACHINE_ICONS).boxed().min(java.util.Comparator.comparingDouble(pixels -> Math.abs(pixels - wanted))).orElseThrow();
    }

    private static ResourceLocation machineTexture(MultiblockDefinition machine, int pixels) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/gui/machine/" + machine.id().getPath() + "_" + pixels + ".png");
    }

    private static boolean hasMachineIcon(Content sign) {
        return sign.item().isEmpty() && Minecraft.getInstance().getResourceManager().getResource(machineTexture(sign.machine(), MACHINE_ICONS[0])).isPresent();
    }

    private static float iconSize(boolean hasMachineIcon, float size) {
        return hasMachineIcon ? (float) (machineIcon(size) / FitScale.pixelScale()) : itemSize(size);
    }

    /** The finished machine, or the block that starts it when no picture of it exists. */
    private static void icon(GuiGraphics g, Content sign, boolean hasMachineIcon, float x, float y, float size) {
        if (!hasMachineIcon) {
            TutorialPaint.item(g, sign.item().isEmpty() ? new ItemStack(sign.machine().trigger()) : sign.item(), x + size / 2, y + size / 2, size);
            return;
        }
        int pixels = machineIcon(size);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / pixels, size / pixels, 1);
        g.blit(machineTexture(sign.machine(), pixels), 0, 0, 0, 0, pixels, pixels, pixels, pixels);
        g.pose().popPose();
    }

    /** A sign laid out for one distance, ready to be put somewhere. */
    static final class Laid {
        private final Content sign;
        private final Reach asked;
        private final Reach reach;
        private final Component title;
        private final float icon;
        private final float part;
        private final int columns;
        private final float[] columnWidths;
        private final Component lacking;
        private final boolean hasMachineIcon;
        private final double pixels = FitScale.pixelScale();
        final float width;
        final float height;

        /** Whether this layout still holds: another sign, distance or GUI scale needs a new one. */
        boolean isFor(Content sign, Reach reach) {
            return this.sign == sign && asked == reach && pixels == FitScale.pixelScale();
        }

        Laid(Content sign, Reach reach) {
            this.sign = sign;
            asked = reach;
            hasMachineIcon = hasMachineIcon(sign);
            this.reach = sign.parts().isEmpty() && sign.swaps().isEmpty() && reach != Reach.FAR || sign.tone() == Tone.DONE ? Reach.NEAR : reach;
            title = switch (this.reach) {
                case NEAR -> sign.title();
                case MIDDLE -> sign.shortTitle();
                case FAR -> sign.farTitle();
            };
            icon = iconSize(hasMachineIcon, switch (this.reach) {
                case NEAR -> 24;
                case MIDDLE -> 18;
                case FAR -> 15;
            });
            part = itemSize(15);
            int kinds = sign.parts().size();
            columns = kinds > PARTS_PER_ROW ? Math.min(PARTS_PER_ROW, Math.ceilDiv(kinds, 2)) : Math.max(1, kinds);
            columnWidths = new float[columns];
            for (int i = 0; i < kinds; i++) {
                columnWidths[i % columns] = Math.max(columnWidths[i % columns], part + COUNT_GAP + ArfKit.width(count(sign.parts().get(i).left()), ArfKit.Font.TEXT_STRONG, COUNT));
            }
            int missing = sign.lacking();
            lacking = missing == 0 || this.reach != Reach.NEAR ? null
                    : missing == 1 ? Component.translatable("gui.arffornia.plan.lacking_one") : Component.translatable("gui.arffornia.plan.lacking", missing);
            float content = icon + GAP + ArfKit.width(title, ArfKit.Font.DISPLAY, TITLE);
            float h = Math.max(icon, TITLE_H);
            if (this.reach == Reach.NEAR) {
                content = Math.max(content, icon + GAP + ArfKit.width(sign.line(), ArfKit.Font.TEXT, TEXT));
                h = Math.max(icon, TITLE_H + LINE_H);
                if (sign.built() >= 0) {
                    h += 4 + GAUGE_H;
                }
            }
            if (this.reach != Reach.FAR && kinds > 0) {
                float row = (columns - 1) * PART_GAP;
                for (float width : columnWidths) {
                    row += width;
                }
                int rows = Math.ceilDiv(kinds, columns);
                content = Math.max(content, row);
                h += 4 + rows * part + (rows - 1) * ROW_GAP;
            }
            if (lacking != null) {
                content = Math.max(content, ArfKit.width(lacking, ArfKit.Font.TEXT_STRONG, TEXT));
                h += 3 + LINE_H;
            }
            if (this.reach != Reach.FAR) {
                for (Swap swap : sign.swaps()) {
                    content = Math.max(content, swapWidth(swap));
                    h += 4 + itemSize(18);
                }
            }
            width = (float) Math.ceil(content) + 13;
            height = (float) Math.ceil(h) + (this.reach == Reach.NEAR ? 10 : 7);
        }

        private static float swapWidth(Swap swap) {
            float item = itemSize(18);
            return (swap.found().isEmpty() ? 0 : item + 12) + (swap.wanted().isEmpty() ? 0 : item + 4) + ArfKit.width(swap.name(), ArfKit.Font.TEXT_STRONG, TEXT);
        }

        void draw(GuiGraphics g, float x, float y) {
            ArfPlate.plate(g, x, y, width, height, CUT, sign.tone().edge);
            float left = x + 6;
            float top = y + (reach == Reach.NEAR ? 5 : 3);
            boolean near = reach == Reach.NEAR;
            float head = near ? Math.max(icon, TITLE_H + LINE_H) : Math.max(icon, TITLE_H);
            icon(g, sign, hasMachineIcon, ArfKit.pixel(left), ArfKit.pixel(top + (head - icon) / 2), icon);
            float textX = left + icon + GAP;
            if (near) {
                float textTop = top + (head - TITLE_H - LINE_H) / 2;
                ArfKit.text(g, title, ArfKit.Font.DISPLAY, TITLE, textX, textTop, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
                ArfKit.text(g, sign.line(), ArfKit.Font.TEXT, TEXT, textX, textTop + TITLE_H + 1, sign.tone().soft, TutorialPaint.Align.LEFT);
            } else {
                ArfKit.centredText(g, title, ArfKit.Font.DISPLAY, TITLE, textX, top, head, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            }
            float at = top + head;
            if (near && sign.built() >= 0) {
                ArfPlate.gauge(g, left, at + 4, width - 13, GAUGE_H, sign.built());
                at += 4 + GAUGE_H;
            }
            if (reach != Reach.FAR && !sign.parts().isEmpty()) {
                at = parts(g, left, at + 4);
            }
            if (lacking != null) {
                ArfKit.text(g, lacking, ArfKit.Font.TEXT_STRONG, TEXT, left, at + 4, ArfPlate.LACKING, TutorialPaint.Align.LEFT);
                at += 3 + LINE_H;
            }
            if (reach != Reach.FAR) {
                for (Swap swap : sign.swaps()) {
                    swap(g, swap, left, at + 4);
                    at += 4 + itemSize(18);
                }
            }
        }

        private float parts(GuiGraphics g, float left, float top) {
            float x = left;
            float y = top;
            for (int i = 0; i < sign.parts().size(); i++) {
                if (i > 0 && i % columns == 0) {
                    x = left;
                    y += part + ROW_GAP;
                }
                Part kind = sign.parts().get(i);
                TutorialPaint.item(g, kind.item(), ArfKit.pixel(x) + part / 2, ArfKit.pixel(y) + part / 2, part);
                ArfKit.centredText(g, count(kind.left()), ArfKit.Font.TEXT_STRONG, COUNT, x + part + COUNT_GAP, y, part,
                        kind.lacking() > 0 ? ArfPlate.LACKING : ArfPlate.TEXT, TutorialPaint.Align.LEFT);
                x += columnWidths[i % columns] + PART_GAP;
            }
            return y + part;
        }

        private static void swap(GuiGraphics g, Swap swap, float left, float top) {
            float item = itemSize(18);
            float x = ArfKit.pixel(left);
            float y = ArfKit.pixel(top);
            if (!swap.found().isEmpty()) {
                TutorialPaint.item(g, swap.found(), x + item / 2, y + item / 2, item);
                ArfPlate.crossOut(g, x, y, item);
                ArfPlate.arrow(g, x + item + 6, y + item / 2);
                x += item + 12;
            }
            if (!swap.wanted().isEmpty()) {
                TutorialPaint.item(g, swap.wanted(), ArfKit.pixel(x) + item / 2, y + item / 2, item);
                x += item + 4;
            }
            ArfKit.centredText(g, swap.name(), ArfKit.Font.TEXT_STRONG, TEXT, x, y, item, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
        }
    }

    private static Component count(int count) {
        return Component.translatable("gui.arffornia.plan.count", count);
    }

    /** Where a box {@code size} long centred on {@code centre} starts, kept inside a window {@code room} long. */
    static float inside(float centre, float size, int room) {
        return ArfKit.pixel(Math.max(MARGIN, Math.min(room - size - MARGIN, centre - size / 2)));
    }

    // ------------------------------------------------------------------ the block under the crosshair

    /** What goes in the place under the crosshair, and what else it accepts. */
    record Aim(ItemStack item, Component name, Component line, boolean isWrong, List<Component> choices) {
    }

    static final class LaidAim {
        private static final float WRAP = 170;

        private final Aim aim;
        private final float icon = itemSize(15);
        private final List<FormattedText> choices;
        final float width;
        final float height;

        LaidAim(Aim aim) {
            this.aim = aim;
            choices = aim.choices().stream().flatMap(line -> ArfKit.wrap(line, ArfKit.Font.TEXT, TEXT, WRAP, 4).stream()).toList();
            float content = textLeft() + Math.max(ArfKit.width(aim.name(), ArfKit.Font.DISPLAY, TITLE), ArfKit.width(aim.line(), ArfKit.Font.TEXT, TEXT));
            for (Component line : aim.choices()) {
                content = Math.max(content, Math.min(WRAP, ArfKit.width(line, ArfKit.Font.TEXT, TEXT)));
            }
            width = (float) Math.ceil(content) + 11;
            height = 7 + TITLE_H + LINE_H + (choices.isEmpty() ? 0 : 3 + choices.size() * LINE_H);
        }

        private float textLeft() {
            return aim.item().isEmpty() ? 0 : icon + GAP;
        }

        void draw(GuiGraphics g, float x, float y) {
            ArfPlate.plate(g, x, y, width, height, CUT, aim.isWrong() ? ArfPlate.EDGE_WRONG : ArfPlate.EDGE);
            float left = x + 5;
            if (!aim.item().isEmpty()) {
                TutorialPaint.item(g, aim.item(), ArfKit.pixel(left) + icon / 2, ArfKit.pixel(y + 3 + (TITLE_H + LINE_H - icon) / 2) + icon / 2, icon);
            }
            ArfKit.text(g, aim.name(), ArfKit.Font.DISPLAY, TITLE, left + textLeft(), y + 3, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            ArfKit.text(g, aim.line(), ArfKit.Font.TEXT, TEXT, left + textLeft(), y + 4 + TITLE_H, aim.isWrong() ? ArfPlate.SOFT_WRONG : ArfPlate.SOFT,
                    TutorialPaint.Align.LEFT);
            ArfKit.lines(g, choices, TEXT, LINE_H, left, y + 7 + TITLE_H + LINE_H, ArfPlate.SOFT);
        }
    }
}
