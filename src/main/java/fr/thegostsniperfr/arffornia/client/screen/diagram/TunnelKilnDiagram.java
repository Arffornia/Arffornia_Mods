package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The Tunnel Kiln in section: lots ride the conveyor through a brick tunnel over a long fire and come out fired.
 * Steps: 1 load, 2 fire (heat and glowing elements when FE drives it), 3 out; 0-10 % load, 10-90 % fire, 90-100 % out.
 */
public final class TunnelKilnDiagram extends ProcessDiagram {
    private static final int TUNNEL_X = 2;
    private static final int TUNNEL_Y = 30;
    private static final int TUNNEL_W = W - 4;
    private static final int TUNNEL_H = 28;
    private static final int FIRE_H = 16;

    public TunnelKilnDiagram() {
        super(new float[] {0F, 0.1F, 0.9F, 1F}, new int[] {0, 1, 2}, 1, "gui.arffornia.machine.step.load", "gui.arffornia.machine.step.fire",
                "gui.arffornia.machine.step.out");
    }

    @Override
    public MachineFamily family() {
        return MachineFamily.HEAT;
    }

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        boolean moving = s.running();
        VanillaGui.pipe(g, 3, 0, TUNNEL_Y + 16, TUNNEL_X, TUNNEL_Y + 16);
        VanillaGui.pipe(g, 3, TUNNEL_X + TUNNEL_W, TUNNEL_Y + 16, W, TUNNEL_Y + 16);
        VanillaGui.tile(g, DiagramParts.BRICKS, TUNNEL_X, TUNNEL_Y, TUNNEL_W, TUNNEL_H);
        g.renderOutline(TUNNEL_X, TUNNEL_Y, TUNNEL_W, TUNNEL_H, DiagramParts.SOOT);
        g.fill(TUNNEL_X + 3, TUNNEL_Y + 6, TUNNEL_X + TUNNEL_W - 3, TUNNEL_Y + TUNNEL_H - 4, DiagramParts.CAVITY);
        VanillaGui.tile(g, DiagramParts.RAIL, TUNNEL_X + 3, TUNNEL_Y + TUNNEL_H - 8, TUNNEL_W - 6, 4, 0, 0, 0, 1);
        int[] opening = DiagramParts.firebox(g, TUNNEL_X, TUNNEL_Y + TUNNEL_H, TUNNEL_W, FIRE_H);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving ? s.ticks() : 0);
        } else if (electric(s)) {
            DiagramParts.heater(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving, s.ticks());
        } else {
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, s.fireLit(), s.embers(), s.ticks());
        }
        if (moving || s.progress() > 0) {
            int lotY = TUNNEL_Y + TUNNEL_H - 13;
            int lotX = TUNNEL_X + 3 + Math.round(s.progress() * (TUNNEL_W - 16));
            int colour = s.progress() < 0.1F ? 0xFF9C6A4E : s.progress() < 0.9F ? DiagramParts.MOLTEN_DARK : 0xFFB0603E;
            g.fill(lotX, lotY, lotX + 10, lotY + 5, colour);
            g.fill(lotX, lotY + 5, lotX + 10, lotY + 6, 0xFF3C3C40);
        }
    }

    @Override
    public void chips(GuiGraphics g, Font font, DiagramState s, List<StepState> steps) {
        MachineKit.tag(g, font, 2, 10, 8, TUNNEL_Y, 1, steps.get(0));
        MachineKit.tag(g, font, 2, TUNNEL_Y + TUNNEL_H + FIRE_H + 4, 12, TUNNEL_Y + TUNNEL_H + FIRE_H - 1, 2, steps.get(1));
        MachineKit.tag(g, font, W - 12, 10, W - 8, TUNNEL_Y, 3, steps.get(2));
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (MachineDiagram.inside(mouseX, mouseY, TUNNEL_X, TUNNEL_Y + TUNNEL_H, TUNNEL_W, FIRE_H)) {
            return List.of(DiagramLines.drive(s));
        }
        return List.of();
    }
}
