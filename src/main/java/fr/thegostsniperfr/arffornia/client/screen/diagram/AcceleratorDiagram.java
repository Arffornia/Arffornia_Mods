package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * The Particle Accelerator seen from above (spec 022): the charge is injected into the ring, laps faster and faster,
 * then collides in the detector. Steps: 1 inject, 2 accelerate, 3 collide; 0-20 %, 20-80 %, 80-100 %.
 */
public final class AcceleratorDiagram extends ProcessDiagram {
    private static final int CX = 46;
    private static final int CY = 44;
    private static final int R = 28;

    public AcceleratorDiagram() {
        super(new float[] {0F, 0.2F, 0.8F, 1F}, new int[] {0, 1, 2}, -1, "gui.arffornia.machine.step.inject",
                "gui.arffornia.machine.step.accelerate", "gui.arffornia.machine.step.collide");
    }

    @Override
    public MachineFamily family() {
        return MachineFamily.ELECTRIC;
    }

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        VanillaGui.pipe(g, 3, 0, CY, CX - R - 3, CY);
        VanillaGui.pipe(g, 3, CX + R + 6, CY, W, CY);
        for (int a = 0; a < 360; a += 6) {
            double rad = Math.toRadians(a);
            int x = CX + (int) Math.round(Math.cos(rad) * R);
            int y = CY + (int) Math.round(Math.sin(rad) * R);
            g.fill(x - 2, y - 2, x + 2, y + 2, DiagramParts.IRON_DARK);
            g.fill(x - 1, y - 1, x + 1, y + 1, DiagramParts.IRON_LIGHT);
        }
        VanillaGui.tile(g, DiagramParts.IRON, CX + R - 6, CY - 8, 12, 16);
        g.renderOutline(CX + R - 6, CY - 8, 12, 16, 0xFF1E1E1E);
        if (s.running()) {
            int phase = s.currentPhase(phases());
            float f = s.phaseFraction(phases());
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
    }

    @Override
    public void chips(GuiGraphics g, Font font, DiagramState s, List<StepState> steps) {
        MachineKit.tag(g, font, 2, 20, CX - R + 2, 25, 1, steps.get(0));
        MachineKit.tag(g, font, 2, 72, CX - 10, CY + R - 1, 2, steps.get(1));
        MachineKit.tag(g, font, W - 12, 20, CX + R, CY - 9, 3, steps.get(2));
    }
}
