package fr.thegostsniperfr.arffornia.client.gui;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.diagram.StepState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/**
 * The widgets of the machine screens (docs design/game-screens.md, owner pick 2026-12-16: direction A with B's title
 * plaque and glass gauge and C's ready stamp): the process window with its stepper rail, numbered step chips, the big
 * result slot, ghost items, the energy column, the glass fluid gauge, the title plaque and the ready stamp. Everything
 * is drawn at one texel per GUI pixel on {@link VanillaGui}'s grey panel.
 */
public final class MachineKit {
    /** Height of the stepper band at the bottom of the process window. */
    public static final int STEPPER_H = 14;
    public static final int CHIP_W = 10;
    public static final int CHIP_H = 11;
    public static final int CHIP_GAP = 12;
    public static final int BIG_SLOT = 26;
    public static final int PLAQUE_H = 15;
    public static final int ROLE_INPUT = 0xFF3C6EC8;
    public static final int ROLE_OUTPUT = 0xFFE08A2C;
    public static final int ROLE_ENERGY = 0xFFC83228;
    public static final int WINDOW_FILL = 0xFF373737;
    private static final int BAND = 0xFF222224;
    private static final int BAND_LINE = 0xFF46464A;
    private static final int RAIL = 0xFF969696;
    private static final int LEADER = 0xFFB4B4B4;
    /** Chip fills; white digits keep 4.5:1 on each but the active one, which takes dark ink. */
    private static final int CHIP_IDLE = 0xFF646464;
    private static final int CHIP_DONE = 0xFF3C783C;
    private static final int CHIP_ACTIVE = 0xFFFAFAFA;
    private static final int CHIP_ACTIVE_INK = 0xFF1E1E1E;
    private static final int CHIP_BLOCKED = 0xFFB22222;
    private static final ResourceLocation CHECKMARK = ResourceLocation.withDefaultNamespace("icon/checkmark");

    private MachineKit() {
    }

    public static int shade(int colour, float k) {
        int r = Math.min(255, Math.round((colour >> 16 & 0xFF) * k));
        int g = Math.min(255, Math.round((colour >> 8 & 0xFF) * k));
        int b = Math.min(255, Math.round((colour & 0xFF) * k));
        return colour & 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** A block texture tiled at one texel per pixel and darkened to {@code shade}. */
    public static void shadedTile(GuiGraphics g, ResourceLocation texture, float shade, int x, int y, int w, int h, int ox, int oy) {
        g.setColor(shade, shade, shade, 1F);
        VanillaGui.tile(g, texture, x, y, w, h, ox, oy, 0, 1);
        g.setColor(1F, 1F, 1F, 1F);
    }

    /**
     * The process window: a sunken frame, the family's wall dimmed behind the drawing and a dark band for the stepper
     * at the bottom. The drawing area is ({@code x + 1}, {@code y + 1}) to the band's top.
     */
    public static void processWindow(GuiGraphics g, MachineFamily family, int x, int y, int w, int h) {
        VanillaGui.inset(g, x, y, w, h, WINDOW_FILL);
        shadedTile(g, family.wall(), family.wallShade(), x + 1, y + 1, w - 2, h - 2, x + 1, y + 1);
        int bandTop = y + h - 1 - STEPPER_H;
        g.fill(x + 1, bandTop, x + w - 1, y + h - 1, BAND);
        g.fill(x + 1, bandTop, x + w - 1, bandTop + 1, BAND_LINE);
    }

    private static int chipFill(StepState state) {
        return switch (state) {
            case IDLE -> CHIP_IDLE;
            case DONE -> CHIP_DONE;
            case ACTIVE -> CHIP_ACTIVE;
            case BLOCKED -> CHIP_BLOCKED;
        };
    }

    private static int chipInk(StepState state) {
        return state == StepState.ACTIVE ? CHIP_ACTIVE_INK : VanillaGui.WHITE;
    }

    /** A rounded box: the corners left out, as vanilla's buttons. */
    private static void notched(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x + 1, y, x + w - 1, y + h, fill);
        g.fill(x, y + 1, x + w, y + h - 1, fill);
    }

    private static void centredDigit(GuiGraphics g, Font font, String text, int x, int y, int w, int colour) {
        int ink = font.width(text) - 1;
        g.drawString(font, text, x + (w - ink + 1) / 2, y + 2, colour, false);
    }

    /** A numbered step chip, 10x11: grey waiting, white running, green done, red stuck. */
    public static void chip(GuiGraphics g, Font font, int x, int y, int n, StepState state) {
        notched(g, x, y, CHIP_W, CHIP_H, chipFill(state));
        GuiLint.box(g, "chip", x, y, CHIP_W, CHIP_H, chipInk(state), chipFill(state), "", false);
        centredDigit(g, font, Integer.toString(n), x, y, CHIP_W, chipInk(state));
    }

    /** A chip in the drawing's margin with a 1 px leader to the part it names, so no chip covers the drawing. */
    public static void tag(GuiGraphics g, Font font, int chipX, int chipY, int targetX, int targetY, int n, StepState state) {
        int midY = chipY + CHIP_H / 2;
        int fromX = targetX > chipX ? chipX + CHIP_W : chipX - 1;
        hline(g, Math.min(fromX, targetX), Math.max(fromX, targetX), midY, LEADER);
        vline(g, targetX, Math.min(midY, targetY), Math.max(midY, targetY), LEADER);
        g.fill(targetX, targetY, targetX + 1, targetY + 1, VanillaGui.WHITE);
        chip(g, font, chipX, chipY, n, state);
    }

    private static void hline(GuiGraphics g, int x0, int x1, int y, int colour) {
        g.fill(x0, y, x1 + 1, y + 1, colour);
    }

    private static void vline(GuiGraphics g, int x, int y0, int y1, int colour) {
        g.fill(x, y0, x + 1, y1 + 1, colour);
    }

    /** The width the stepper needs with the current step opened into a pill. */
    public static int stepperWidth(Font font, int steps, Component current) {
        return (steps - 1) * CHIP_GAP + pillWidth(font, current);
    }

    private static int pillWidth(Font font, Component name) {
        return CHIP_W + 3 + font.width(name) + 2;
    }

    /**
     * Chips 1..n joined by a rail; the current step opens into a pill with its name ({@code 1 2 3 [4 Pour] 5}). When the
     * pill would pass {@code maxW} the rail shows the chips only (the step name stays in the window's chips' tooltip and
     * the status tab). {@code current} below 0 opens no pill.
     */
    public static void stepper(GuiGraphics g, Font font, int x, int y, int maxW, List<Component> names, List<StepState> states, int current) {
        int n = names.size();
        boolean pill = current >= 0 && stepperWidth(font, n, names.get(current)) <= maxW;
        int total = pill ? stepperWidth(font, n, names.get(current)) : (n - 1) * CHIP_GAP + CHIP_W;
        hline(g, x + CHIP_W / 2, x + total - CHIP_W / 2, y + CHIP_H / 2, RAIL);
        int cx = x;
        for (int i = 0; i < n; i++) {
            StepState state = states.get(i);
            if (pill && i == current) {
                int pw = pillWidth(font, names.get(i));
                int fill = chipFill(state);
                int ink = chipInk(state);
                notched(g, cx, y, pw, CHIP_H, fill);
                GuiLint.box(g, "chip", cx, y, pw, CHIP_H, ink, fill, "", false);
                centredDigit(g, font, Integer.toString(i + 1), cx, y, CHIP_W, ink);
                g.fill(cx + CHIP_W, y + 2, cx + CHIP_W + 1, y + CHIP_H - 2, shade(fill, 0.7F));
                g.drawString(font, names.get(i), cx + CHIP_W + 3, y + 2, ink, false);
                cx += pw + CHIP_GAP - CHIP_W;
            } else {
                chip(g, font, cx, y, i + 1, state);
                cx += CHIP_GAP;
            }
        }
    }

    /** The crafting table's 26 px result slot: sunken, the item at ({@code x + 5}, {@code y + 5}). */
    public static void bigSlot(GuiGraphics g, int x, int y) {
        VanillaGui.inset(g, x, y, BIG_SLOT, BIG_SLOT, VanillaGui.SLOT_FILL);
    }

    /** A 1 px outline in a role colour around a slot whose role a player could confuse; never alone, a tooltip says it. */
    public static void roleOutline(GuiGraphics g, int x, int y, int w, int h, int colour) {
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, colour);
    }

    /** An item shown at about 30 % in an empty slot: what the recipe needs there, or what will come out. */
    public static void ghostItem(GuiGraphics g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        g.renderFakeItem(stack, x, y);
        g.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0xB48B8B8B);
    }

    /** A sunken FE column filled from the bottom in 3 px rungs (Mekanism and Thermal grammar), flat colours. */
    public static void energyGauge(GuiGraphics g, int x, int y, int w, int h, float fraction) {
        VanillaGui.inset(g, x, y, w, h, 0xFF301010);
        int inner = h - 2;
        int filled = Math.round(inner * VanillaGui.clamp(fraction));
        int bottom = y + h - 1;
        for (int row = 0; row < filled; row++) {
            int yy = bottom - 1 - row;
            int colour = row % 3 == 2 ? 0xFF961414 : row == filled - 1 ? 0xFFFF826E : 0xFFE13228;
            g.fill(x + 1, yy, x + w - 1, yy + 1, colour);
        }
        if (filled > 2) {
            g.fill(x + 2, bottom - filled + 1, x + 3, bottom - 1, 0xFFF05A50);
        }
    }

    /**
     * A glass tube with caps in the family's metal: dark inside, the fluid's still texture up to its level with a lighter
     * surface line so dark fluids such as tar read, a 1 px highlight and quarter ticks.
     */
    public static void glassGauge(GuiGraphics g, MachineFamily family, int x, int y, int w, int h, Fluid fluid, int amount, int capacity) {
        int cap = family.plate();
        int tubeTop = y + 4;
        int tubeBottom = y + h - 4;
        g.fill(x, tubeTop - 1, x + w, tubeBottom + 1, 0xFF141416);
        g.fill(x + 1, tubeTop, x + w - 1, tubeBottom, 0xFF222428);
        fluid(g, x + 1, tubeTop, w - 2, tubeBottom - tubeTop, fluid, amount, capacity);
        g.fill(x + 2, tubeTop + 1, x + 3, tubeBottom - 1, 0x90C8D2DC);
        for (int i = 1; i < 4; i++) {
            int ty = tubeTop + (tubeBottom - tubeTop) * i / 4;
            g.fill(x + w - 3, ty, x + w - 1, ty + 1, 0xFFC8C8C8);
        }
        for (int cy : new int[] {y, y + h - 4}) {
            g.fill(x - 1, cy, x + w + 1, cy + 4, shade(cap, 0.5F));
            g.fill(x, cy + 1, x + w, cy + 3, cap);
            g.fill(x, cy + 1, x + w, cy + 2, shade(cap, 1.35F));
        }
    }

    /** Half-widths of direction B's fluid drop inside its outline, one per row from its tip down. */
    private static final int[] DROP_ROWS = {0, 0, 1, 2, 3, 3, 3, 3, 2, 1};
    public static final int DROP_W = 9;
    public static final int DROP_H = DROP_ROWS.length + 1;

    /**
     * Direction B's drop over the tank: what the tank holds, painted with the fluid's own texture and outlined dark; grey
     * when the tank is empty.
     */
    public static void fluidDrop(GuiGraphics g, int x, int y, Fluid fluid, boolean empty) {
        int cx = x + DROP_W / 2;
        for (int row = 0; row < DROP_ROWS.length; row++) {
            int half = DROP_ROWS[row];
            g.fill(cx - half - 1, y + row, cx + half + 2, y + row + 1, 0xFF1E1E1E);
        }
        g.fill(cx - 1, y + DROP_ROWS.length, cx + 2, y + DROP_ROWS.length + 1, 0xFF1E1E1E);
        for (int row = 1; row < DROP_ROWS.length; row++) {
            int half = DROP_ROWS[row];
            int left = cx - half;
            int right = cx + half + 1;
            if (half == 0) {
                continue;
            }
            if (empty || fluid == Fluids.EMPTY) {
                g.fill(left, y + row, right, y + row + 1, 0xFF8B8B8B);
            } else {
                g.enableScissor(left, y + row, right, y + row + 1);
                fluidTile(g, x, y, fluid);
                g.disableScissor();
            }
        }
        g.fill(cx - 1, y + 4, cx, y + 6, 0xB4FFFFFF);
    }

    private static void fluidTile(GuiGraphics g, int x, int y, Fluid fluid) {
        FluidStack stack = new FluidStack(fluid, 1);
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(stack));
        int tint = extensions.getTintColor(stack);
        g.blit(x, y, 0, 16, 16, sprite, (tint >> 16 & 0xFF) / 255F, (tint >> 8 & 0xFF) / 255F, (tint & 0xFF) / 255F, 1F);
    }

    /** A short label centred over a gauge, so the player knows what the column holds without hovering it. */
    public static void gaugeLabel(GuiGraphics g, Font font, Component text, int x, int y, int w) {
        g.drawString(font, text, x + (w - font.width(text) + 1) / 2, y, VanillaGui.LABEL, false);
    }

    /** A tube that is not built: a dashed outline where it would stand. */
    public static void missingGauge(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 3) {
            g.fill(x + i, y, x + Math.min(i + 2, w), y + 1, 0xFF555555);
            g.fill(x + i, y + h - 1, x + Math.min(i + 2, w), y + h, 0xFF555555);
        }
        for (int i = 0; i < h; i += 3) {
            g.fill(x, y + i, x + 1, y + Math.min(i + 2, h), 0xFF555555);
            g.fill(x + w - 1, y + i, x + w, y + Math.min(i + 2, h), 0xFF555555);
        }
    }

    /** A fluid's still texture, tinted, from the bottom of the box up to {@code amount / capacity}, its surface marked. */
    public static void fluid(GuiGraphics g, int x, int y, int w, int h, Fluid fluid, int amount, int capacity) {
        if (capacity <= 0 || amount <= 0 || fluid == Fluids.EMPTY) {
            return;
        }
        int filled = Math.max(1, (int) ((long) h * Math.min(amount, capacity) / capacity));
        FluidStack stack = new FluidStack(fluid, 1);
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(stack));
        int tint = extensions.getTintColor(stack);
        float red = (tint >> 16 & 0xFF) / 255.0F;
        float green = (tint >> 8 & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        int top = y + h - filled;
        g.enableScissor(x, top, x + w, y + h);
        for (int tileY = y + h - 16; tileY > top - 16; tileY -= 16) {
            for (int tileX = x; tileX < x + w; tileX += 16) {
                g.blit(tileX, tileY, 0, 16, 16, sprite, red, green, blue, 1.0F);
            }
        }
        g.disableScissor();
        g.fill(x, top, x + w, top + 1, 0xFFB08C5A);
    }

    private static void rivet(GuiGraphics g, int x, int y, int colour) {
        g.fill(x, y, x + 1, y + 1, shade(colour, 1.45F));
        g.fill(x + 1, y, x + 2, y + 1, shade(colour, 1.1F));
        g.fill(x, y + 1, x + 1, y + 2, shade(colour, 1.1F));
        g.fill(x + 1, y + 1, x + 2, y + 2, shade(colour, 0.55F));
    }

    /** The width {@link #plaque} takes for {@code text}. */
    public static int plaqueWidth(Font font, Component text) {
        return font.width(text) + 14 + 6;
    }

    /**
     * Direction B's title plaque: a light plate with two rivets on a strip of the family's material, {@link #PLAQUE_H}
     * high; returns its width.
     */
    public static int plaque(GuiGraphics g, Font font, MachineFamily family, int x, int y, Component text) {
        int w = plaqueWidth(font, text);
        shadedTile(g, family.band(), family.bandShade(), x, y, w, PLAQUE_H, x, y);
        g.renderOutline(x, y, w, PLAQUE_H, shade(family.plate(), 0.5F));
        int px = x + 3;
        int py = y + 1;
        int pw = w - 6;
        int ph = PLAQUE_H - 2;
        g.fill(px, py, px + pw, py + ph, shade(family.field(), 0.45F));
        g.fill(px + 1, py + 1, px + pw - 1, py + ph - 1, family.field());
        g.fill(px + 1, py + 1, px + pw - 1, py + 2, shade(family.field(), 1.1F));
        g.fill(px + 1, py + ph - 2, px + pw - 1, py + ph - 1, shade(family.field(), 0.82F));
        rivet(g, px + 2, py + 5, family.plate());
        rivet(g, px + pw - 4, py + 5, family.plate());
        GuiLint.box(g, "well", px + 1, py + 1, pw - 2, ph - 2, family.ink(), family.field(), "", false);
        g.drawString(font, text, px + 7, py + 3, family.ink(), false);
        return w;
    }

    /** The width {@link #readyStamp} takes. */
    public static int readyStampWidth(Font font) {
        return 11 + font.width(Component.translatable("gui.arffornia.machine.ready"));
    }

    /** Direction C's ready stamp: a green check and "Ready" in white on a dark plate rimmed green, over whatever the drawing has there. */
    public static void readyStamp(GuiGraphics g, Font font, int x, int y) {
        int w = readyStampWidth(font);
        g.fill(x - 3, y - 2, x + w + 2, y + 10, 0xFF3C783C);
        g.fill(x - 2, y - 1, x + w + 1, y + 9, 0xFF1E1E1E);
        g.blitSprite(CHECKMARK, x, y, 9, 8);
        GuiLint.box(g, "well", x - 2, y - 1, w + 3, 10, VanillaGui.WHITE, 0xFF1E1E1E, "", false);
        g.drawString(font, Component.translatable("gui.arffornia.machine.ready"), x + 11, y, VanillaGui.WHITE, true);
    }
}
