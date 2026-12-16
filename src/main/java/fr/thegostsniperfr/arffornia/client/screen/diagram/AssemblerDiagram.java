package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

/**
 * The Assembler as a forge (spec 028): the parts heat on the coal fire, the hammer joins them on the anvil, the piece
 * is dipped in the wood tar bath fed from the tank, then goes out. Steps: 1 heat (the fire), 2 hammer, 3 dip, 4 out;
 * 0-35 % heat, 35-70 % hammer, 70-88 % dip, 88-100 % out.
 */
public final class AssemblerDiagram extends ProcessDiagram {
    private static final int HEAT = 0;
    private static final int HAMMER = 1;
    private static final int TAR = 2;
    private static final int OUT = 3;
    private static final int FORGE_X = 2;
    private static final int FORGE_Y = 62;
    private static final int FORGE_W = 34;
    private static final int FORGE_H = 20;
    private static final int ANVIL_X = 40;
    private static final int ANVIL_Y = 64;
    private static final int BATH_X = 78;
    private static final int BATH_Y = 72;
    private static final int BATH_W = 22;

    public AssemblerDiagram() {
        super(new float[] {0F, 0.35F, 0.7F, 0.88F, 1F}, new int[] {0, 1, 2, 3}, 0, "gui.arffornia.machine.step.heat",
                "gui.arffornia.machine.step.hammer", "gui.arffornia.machine.step.dip", "gui.arffornia.machine.step.out");
    }

    @Override
    public MachineFamily family() {
        return MachineFamily.WORKSHOP;
    }

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        int phase = s.currentPhase(phases());
        float f = s.phaseFraction(phases());
        boolean moving = s.running();
        VanillaGui.pipe(g, 3, 0, 40, FORGE_X + FORGE_W / 2, 40, FORGE_X + FORGE_W / 2, FORGE_Y - 1);
        if (s.hasTank()) {
            VanillaGui.pipe(g, 3, W, FurnaceDiagram.TAR_Y, BATH_X + BATH_W / 2, FurnaceDiagram.TAR_Y, BATH_X + BATH_W / 2, BATH_Y + 11);
        }
        int[] opening = DiagramParts.firebox(g, FORGE_X, FORGE_Y, FORGE_W, FORGE_H);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving ? s.ticks() : 0);
        } else {
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, s.fireLit(), s.embers(), s.ticks());
        }
        if (moving && phase == HEAT) {
            int glow = blend(0xFF8C8C92, DiagramParts.MOLTEN, f);
            g.fill(FORGE_X + 10, FORGE_Y - 3, FORGE_X + 24, FORGE_Y, glow);
        }
        anvil(g, ANVIL_X, ANVIL_Y);
        if (moving && phase == HAMMER) {
            g.fill(ANVIL_X + 9, ANVIL_Y - 3, ANVIL_X + 23, ANVIL_Y, DiagramParts.MOLTEN_DARK);
            g.fill(ANVIL_X + 9, ANVIL_Y - 3, ANVIL_X + 23, ANVIL_Y - 2, DiagramParts.MOLTEN_LIGHT);
        }
        int lift = moving && phase == HAMMER ? Math.round(Math.abs(1 - 2 * ((f * 4) % 1F)) * 12) : 12;
        hammer(g, ANVIL_X + 11, ANVIL_Y - 19 - lift);
        VanillaGui.inset(g, BATH_X - 1, BATH_Y - 1, BATH_W + 2, 12, VanillaGui.PIPE);
        boolean tarIn = s.fluidAmount() > 0 && s.fluid() != Fluids.EMPTY;
        g.fill(BATH_X + 1, BATH_Y + 3, BATH_X + BATH_W - 1, BATH_Y + 10, tarIn ? 0xFF2E1C0E : 0xFF555555);
        if (tarIn) {
            g.fill(BATH_X + 1, BATH_Y + 3, BATH_X + BATH_W - 1, BATH_Y + 4, 0xFF6E4A28);
        }
        if (moving && phase == TAR) {
            int dip = Math.round((1 - Math.abs(1 - 2 * f)) * 6);
            g.fill(BATH_X + 4, BATH_Y - 3 + dip, BATH_X + BATH_W - 4, BATH_Y + dip, 0xFF5A3A1E);
        }
        if (moving && phase == OUT) {
            DiagramParts.ingot(g, BATH_X + 6 + Math.round(f * (W - BATH_X - 15)), BATH_Y - 5);
        }
    }

    private static int blend(int a, int b, float t) {
        int r = (int) ((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
        int gr = (int) ((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    /** A vanilla-textured anvil 32 wide, its top at {@code y}. */
    private static void anvil(GuiGraphics g, int x, int y) {
        VanillaGui.tile(g, DiagramParts.ANVIL, x, y, 32, 6, x, y, 0, 1);
        g.renderOutline(x, y, 32, 6, 0xFF1E1E1E);
        VanillaGui.tile(g, DiagramParts.ANVIL, x + 10, y + 6, 12, 6, x, y, 0, 1);
        g.renderOutline(x + 10, y + 6, 12, 6, 0xFF1E1E1E);
        VanillaGui.tile(g, DiagramParts.ANVIL, x + 4, y + 12, 24, 6, x, y, 0, 1);
        g.renderOutline(x + 4, y + 12, 24, 6, 0xFF1E1E1E);
    }

    /** A hammer head 10x6 on its handle, the head's bottom at {@code y + 16}. */
    private static void hammer(GuiGraphics g, int x, int y) {
        g.fill(x + 4, y, x + 6, y + 10, 0xFF6E5030);
        g.fill(x - 1, y + 9, x + 11, y + 17, 0xFF1E1E1E);
        g.fill(x, y + 10, x + 10, y + 16, DiagramParts.IRON_MID);
        g.fill(x, y + 10, x + 10, y + 11, DiagramParts.IRON_LIGHT);
    }

    @Override
    public void chips(GuiGraphics g, Font font, DiagramState s, List<StepState> steps) {
        MachineKit.tag(g, font, 2, 48, FORGE_X + 8, 61, 1, steps.get(0));
        MachineKit.tag(g, font, 70, 20, ANVIL_X + 22, 30, 2, steps.get(1));
        MachineKit.tag(g, font, W - 12, 52, BATH_X + BATH_W / 2, BATH_Y - 2, 3, steps.get(2));
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (MachineDiagram.inside(mouseX, mouseY, FORGE_X, FORGE_Y, FORGE_W, FORGE_H)) {
            return List.of(DiagramLines.drive(s));
        }
        if (MachineDiagram.inside(mouseX, mouseY, BATH_X - 1, BATH_Y - 1, BATH_W + 2, 12)) {
            return List.of(DiagramLines.tank(s));
        }
        return List.of();
    }
}
