package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

/**
 * The Assembler as a forge (spec 028): the parts heat on the coal fire, the hammer joins them on the anvil, the piece
 * is dipped in the wood tar bath fed from the tank, then goes out. 0-35 % heat, 35-70 % hammer, 70-88 % tar, 88-100 % out.
 */
public final class AssemblerDiagram implements MachineDiagram {
    private static final float[] PHASES = {0F, 0.35F, 0.7F, 0.88F, 1F};
    private static final int HEAT = 0;
    private static final int HAMMER = 1;
    private static final int TAR = 2;
    private static final int OUT = 3;
    private static final int FORGE_X = 59;
    private static final int FORGE_Y = 82;
    private static final int FORGE_W = 60;
    private static final int ANVIL_X = 73;
    private static final int ANVIL_Y = 64;
    private static final int BATH_X = 122;
    private static final int BATH_Y = 80;
    private static final int BATH_W = 22;

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        int phase = s.currentPhase(PHASES);
        float f = s.phaseFraction(PHASES);
        boolean moving = s.running();
        VanillaGui.pipe(g, 3, 47, 44, ANVIL_X - 5, 44, ANVIL_X - 5, ANVIL_Y + 2);
        int[] opening = DiagramParts.firebox(g, FORGE_X, FORGE_Y, FORGE_W, 18);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving ? s.ticks() : 0);
        } else {
            float lit = s.firePowered() ? s.burn() : moving ? 1F : 0F;
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, lit, s.ticks());
        }
        anvil(g, ANVIL_X, ANVIL_Y);
        boolean onAnvil = !moving || phase <= HAMMER;
        if (onAnvil) {
            int glow = phase == HEAT && moving ? blend(0xFF8C8C92, DiagramParts.MOLTEN, f) : phase == HAMMER && moving ? DiagramParts.MOLTEN_DARK : 0xFF8C8C92;
            g.fill(ANVIL_X + 9, ANVIL_Y - 3, ANVIL_X + 23, ANVIL_Y, glow);
            g.fill(ANVIL_X + 9, ANVIL_Y - 3, ANVIL_X + 23, ANVIL_Y - 2, 0xFFFFE0A0 & glow | 0xFF000000);
        }
        int lift = 0;
        if (phase == HAMMER && moving) {
            float swing = (f * 4) % 1F;
            lift = Math.round(Math.abs(1 - 2 * swing) * 12);
        } else {
            lift = 12;
        }
        hammer(g, ANVIL_X + 11, ANVIL_Y - 19 - lift);
        if (s.hasTank() || s.status() == MachineStatus.NO_FLUID_PORT) {
            int tx = FurnaceDiagram.TANK_X + FurnaceDiagram.TANK_W / 2;
            VanillaGui.pipe(g, 3, tx, FurnaceDiagram.TANK_Y + FurnaceDiagram.TANK_H, tx, 70, BATH_X + BATH_W / 2, 70, BATH_X + BATH_W / 2, BATH_Y - 2);
            if (s.hasTank()) {
                DiagramParts.tank(g, FurnaceDiagram.TANK_X, FurnaceDiagram.TANK_Y, FurnaceDiagram.TANK_W, FurnaceDiagram.TANK_H, s.fluid(),
                        s.fluidAmount(), s.fluidCapacity());
            } else {
                DiagramParts.missingTank(g, FurnaceDiagram.TANK_X, FurnaceDiagram.TANK_Y, FurnaceDiagram.TANK_W, FurnaceDiagram.TANK_H);
            }
        }
        VanillaGui.inset(g, BATH_X - 1, BATH_Y - 1, BATH_W + 2, 12, VanillaGui.PIPE);
        boolean tarIn = s.fluidAmount() > 0 && s.fluid() != Fluids.EMPTY;
        g.fill(BATH_X + 1, BATH_Y + 3, BATH_X + BATH_W - 1, BATH_Y + 10, tarIn ? 0xFF2E1C0E : 0xFF555555);
        if (tarIn) {
            g.fill(BATH_X + 1, BATH_Y + 3, BATH_X + BATH_W - 1, BATH_Y + 4, 0xFF6E4A28);
        }
        if (phase == TAR && moving) {
            int dip = Math.round((1 - Math.abs(1 - 2 * f)) * 6);
            g.fill(BATH_X + 4, BATH_Y - 3 + dip, BATH_X + BATH_W - 4, BATH_Y + dip, 0xFF5A3A1E);
        }
        if (phase == OUT && moving) {
            DiagramParts.ingot(g, BATH_X + 6 + Math.round(f * 16), BATH_Y - 5);
        }
        VanillaGui.arrow(g, 147, 80, moving && phase == OUT ? f : 0F);
        if (s.hasFuel()) {
            VanillaGui.flame(g, 12, 70, s.burn());
            VanillaGui.pipe(g, 3, 28, 95, FORGE_X, 95);
        } else if (!s.onRotation()) {
            DiagramParts.energy(g, 9, 70, 18, 34, s.energyCapacity() > 0 ? s.energy() / (float) s.energyCapacity() : 0);
            VanillaGui.pipe(g, 3, 28, 95, FORGE_X, 95);
        }
    }

    private static int blend(int a, int b, float t) {
        int r = (int) ((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
        int gr = (int) ((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    /** A vanilla-coloured anvil 32 wide, its top at {@code y}, standing on the forge. */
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
    public void labels(GuiGraphics g, Font font, DiagramState s) {
        MachineStatus status = s.status();
        if (status == MachineStatus.NO_ENERGY) {
            FurnaceDiagram.noPower(g, font, s, FORGE_X + 5, FORGE_Y + 2, FORGE_W - 10, 14);
        } else {
            DiagramParts.stepRight(g, font, DiagramParts.numbered(1, "gui.arffornia.machine.step.heat"), 58, 60, s.phase(HEAT, PHASES));
        }
        DiagramParts.step(g, font, DiagramParts.numbered(2, "gui.arffornia.machine.step.hammer"), 52, 22, s.phase(HAMMER, PHASES));
        DiagramParts.step(g, font, DiagramParts.numbered(3, "gui.arffornia.machine.step.dip"), 110, 58, s.phase(TAR, PHASES));
        Component tar = Component.translatable("gui.arffornia.machine.step.tar");
        DiagramParts.stepRight(g, font, tar, FurnaceDiagram.TANK_X - 3, 34, s.hasTank() ? StepState.IDLE : StepState.BLOCKED);
        if (status == MachineStatus.OUTPUT_FULL) {
            FurnaceDiagram.outputFull(g, font, s, 4);
        } else {
            DiagramParts.stepRight(g, font, DiagramParts.numbered(4, "gui.arffornia.machine.step.out"), 192, FurnaceDiagram.outLabelY(s), s.phase(OUT, PHASES));
        }
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (s.hasTank() && MachineDiagram.inside(mouseX, mouseY, FurnaceDiagram.TANK_X, FurnaceDiagram.TANK_Y, FurnaceDiagram.TANK_W,
                FurnaceDiagram.TANK_H)) {
            return List.of(FurnaceDiagram.tankLine(s));
        }
        if (MachineDiagram.inside(mouseX, mouseY, FORGE_X, FORGE_Y, FORGE_W, 18)) {
            return List.of(FurnaceDiagram.driveLine(s));
        }
        return List.of();
    }
}
