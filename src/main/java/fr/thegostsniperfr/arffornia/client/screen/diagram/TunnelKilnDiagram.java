package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The Tunnel Kiln in section: lots ride the conveyor through a brick tunnel over a long fire and come out fired.
 * 0-10 % load, 10-90 % fire, 90-100 % out.
 */
public final class TunnelKilnDiagram implements MachineDiagram {
    private static final float[] PHASES = {0F, 0.1F, 0.9F, 1F};
    private static final int LOAD = 0;
    private static final int FIRE = 1;
    private static final int OUT = 2;
    private static final int TUNNEL_X = 36;
    private static final int TUNNEL_Y = 48;
    private static final int TUNNEL_W = 128;
    private static final int TUNNEL_H = 28;

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        boolean moving = s.running();
        VanillaGui.tile(g, DiagramParts.BRICKS, TUNNEL_X, TUNNEL_Y, TUNNEL_W, TUNNEL_H);
        g.renderOutline(TUNNEL_X, TUNNEL_Y, TUNNEL_W, TUNNEL_H, DiagramParts.SOOT);
        g.fill(TUNNEL_X + 3, TUNNEL_Y + 6, TUNNEL_X + TUNNEL_W - 3, TUNNEL_Y + TUNNEL_H - 4, DiagramParts.CAVITY);
        VanillaGui.tile(g, DiagramParts.RAIL, TUNNEL_X + 3, TUNNEL_Y + TUNNEL_H - 8, TUNNEL_W - 6, 4, 0, 0, 0, 1);
        int[] opening = DiagramParts.firebox(g, TUNNEL_X, TUNNEL_Y + TUNNEL_H, TUNNEL_W, 16);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving ? s.ticks() : 0);
        } else {
            float lit = s.firePowered() ? s.burn() : moving ? 1F : 0F;
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, lit, s.ticks());
        }
        int lotY = TUNNEL_Y + TUNNEL_H - 13;
        int span = TUNNEL_W - 6 - 10;
        int lotX = TUNNEL_X + 3 + Math.round(s.progress() * span);
        if (moving || s.progress() > 0) {
            int colour = s.progress() < 0.1F ? 0xFF9C6A4E : s.progress() < 0.9F ? DiagramParts.MOLTEN_DARK : 0xFFB0603E;
            g.fill(lotX, lotY, lotX + 10, lotY + 5, colour);
            g.fill(lotX, lotY + 5, lotX + 10, lotY + 6, 0xFF3C3C40);
        }
        VanillaGui.pipe(g, 3, 28, 58, TUNNEL_X, 58);
        VanillaGui.pipe(g, 3, TUNNEL_X + TUNNEL_W, 66, 168, 66, 168, 88, 173, 88);
        if (s.hasFuel()) {
            VanillaGui.flame(g, 12, 70, s.burn());
        } else if (!s.onRotation()) {
            DiagramParts.energy(g, 9, 70, 18, 34, s.energyCapacity() > 0 ? s.energy() / (float) s.energyCapacity() : 0);
        }
    }

    static void powerLabel(GuiGraphics g, Font font, DiagramState s, int x, int y) {
        if (!s.hasFuel() && !s.onRotation() && s.status() != MachineStatus.NO_ENERGY) {
            DiagramParts.step(g, font, Component.translatable("gui.arffornia.machine.step.energy"), x, y,
                    s.running() ? StepState.DONE : StepState.IDLE);
        }
    }

    @Override
    public void labels(GuiGraphics g, Font font, DiagramState s) {
        DiagramParts.step(g, font, DiagramParts.numbered(1, "gui.arffornia.machine.step.load"), 30, 34, s.phase(LOAD, PHASES));
        powerLabel(g, font, s, 9, 107);
        if (s.status() == MachineStatus.NO_ENERGY) {
            FurnaceDiagram.noPower(g, font, s, TUNNEL_X + 5, TUNNEL_Y + TUNNEL_H + 2, TUNNEL_W - 10, 12);
        } else {
            DiagramParts.step(g, font, DiagramParts.numbered(2, "gui.arffornia.machine.step.fire"), 84, 34, s.phase(FIRE, PHASES));
        }
        if (s.status() == MachineStatus.OUTPUT_FULL) {
            FurnaceDiagram.outputFull(g, font, s, 3);
        } else {
            DiagramParts.stepRight(g, font, DiagramParts.numbered(3, "gui.arffornia.machine.step.out"), 192, FurnaceDiagram.outLabelY(s), s.phase(OUT, PHASES));
        }
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (MachineDiagram.inside(mouseX, mouseY, TUNNEL_X, TUNNEL_Y + TUNNEL_H, TUNNEL_W, 16)) {
            return List.of(FurnaceDiagram.driveLine(s));
        }
        return List.of();
    }
}
