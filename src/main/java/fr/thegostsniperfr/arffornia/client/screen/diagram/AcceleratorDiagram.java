package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The Particle Accelerator seen from above (spec 022): the charge is injected into the ring, laps faster and faster,
 * then collides in the detector. 0-20 % inject, 20-80 % accelerate, 80-100 % collide.
 */
public final class AcceleratorDiagram implements MachineDiagram {
    private static final float[] PHASES = {0F, 0.2F, 0.8F, 1F};
    private static final int CX = 100;
    private static final int CY = 64;
    private static final int R = 26;

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        for (int a = 0; a < 360; a += 6) {
            double rad = Math.toRadians(a);
            int x = CX + (int) Math.round(Math.cos(rad) * R);
            int y = CY + (int) Math.round(Math.sin(rad) * R);
            g.fill(x - 2, y - 2, x + 2, y + 2, DiagramParts.IRON_DARK);
            g.fill(x - 1, y - 1, x + 1, y + 1, DiagramParts.IRON_LIGHT);
        }
        VanillaGui.tile(g, DiagramParts.IRON, CX + R - 6, CY - 8, 12, 16);
        g.renderOutline(CX + R - 6, CY - 8, 12, 16, 0xFF1E1E1E);
        VanillaGui.pipe(g, 3, 28, CY, CX - R - 3, CY);
        VanillaGui.pipe(g, 3, CX + R + 6, CY, 182, CY, 182, 77);
        if (s.running()) {
            int phase = s.currentPhase(PHASES);
            float f = s.phaseFraction(PHASES);
            float laps = phase == 0 ? 0 : s.ticks() * (0.05F + 0.25F * (phase == 1 ? f : 1F));
            double rad = Math.PI + laps;
            int x = CX + (int) Math.round(Math.cos(rad) * R);
            int y = CY + (int) Math.round(Math.sin(rad) * R);
            g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF64C8FF);
            g.fill(x - 1, y - 1, x + 1, y + 1, VanillaGui.WHITE);
            if (phase == 2 && ((int) s.ticks() / 3) % 2 == 0) {
                g.fill(CX + R - 4, CY - 3, CX + R + 4, CY + 3, 0xFFFFF0A0);
            }
        }
        if (!s.hasFuel() && !s.onRotation()) {
            DiagramParts.energy(g, 9, 86, 18, 18, s.energyCapacity() > 0 ? s.energy() / (float) s.energyCapacity() : 0);
        }
    }

    @Override
    public void labels(GuiGraphics g, Font font, DiagramState s) {
        DiagramParts.step(g, font, DiagramParts.numbered(1, "gui.arffornia.machine.step.inject"), 30, 22, s.phase(0, PHASES));
        if (s.status() == MachineStatus.NO_ENERGY) {
            FurnaceDiagram.noPower(g, font, s, CX - R, CY - R, 2 * R, 2 * R);
        } else {
            DiagramParts.step(g, font, DiagramParts.numbered(2, "gui.arffornia.machine.step.accelerate"), 34, 96, s.phase(1, PHASES));
        }
        if (s.status() == MachineStatus.OUTPUT_FULL) {
            FurnaceDiagram.outputFull(g, font, s, 3);
        } else {
            DiagramParts.stepRight(g, font, DiagramParts.numbered(3, "gui.arffornia.machine.step.collide"), 192, FurnaceDiagram.outLabelY(s),
                    s.phase(2, PHASES));
        }
        TunnelKilnDiagram.powerLabel(g, font, s, 9, 107);
    }
}
