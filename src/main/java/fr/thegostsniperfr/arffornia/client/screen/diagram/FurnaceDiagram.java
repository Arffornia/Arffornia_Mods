package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * A coal-fired furnace in section (the Smelter, spec 028 and Mods#234): ore drops from the hopper into the crucible
 * under a brick dome, the fire burns in the firebox below, the metal melts, the tap pours it into a mould and the ingot
 * slides out along the tray; tar drains from the base to the tank. The Alloy Furnace draws one crucible per metal.
 * <p>
 * Steps: 1 hopper, 2 fire, 3 melt, 4 pour, 5 out. One progress drives them: 0-12 % hopper, 12-42 % melt, 42-76 % pour,
 * 76-100 % out; the fire is not a phase but what feeds them, lit while the machine runs.
 */
public final class FurnaceDiagram extends ProcessDiagram {
    private static final int LOAD = 0;
    private static final int MELT = 1;
    private static final int POUR = 2;
    private static final int OUT = 3;
    private static final int DOME_X = 16;
    private static final int DOME_Y = 30;
    private static final int DOME_W = 60;
    private static final int DOME_H = 34;
    private static final int CENTRE = DOME_X + DOME_W / 2;
    private static final int BASE_Y = DOME_Y + DOME_H;
    private static final int BASE_H = 18;
    private static final int HOPPER_Y = 18;
    private static final int TAP_Y = 54;
    private static final int STREAM_X = 89;
    private static final int MOULD_X = 82;
    private static final int MOULD_Y = 74;
    private static final int TRAY_Y = 80;
    /** Where the tar line leaves the window, level with the gauge's inlet outside. */
    static final int TAR_Y = 86;

    private final int crucibles;

    private FurnaceDiagram(int crucibles, String loadKey) {
        super(new float[] {0F, 0.12F, 0.42F, 0.76F, 1F}, new int[] {0, 2, 3, 4}, 1, loadKey, "gui.arffornia.machine.step.fire",
                "gui.arffornia.machine.step.melt", "gui.arffornia.machine.step.pour", "gui.arffornia.machine.step.out");
        this.crucibles = crucibles;
    }

    public static FurnaceDiagram smelter() {
        return new FurnaceDiagram(1, "gui.arffornia.machine.step.hopper");
    }

    public static FurnaceDiagram alloyFurnace() {
        return new FurnaceDiagram(3, "gui.arffornia.machine.step.load");
    }

    @Override
    public MachineFamily family() {
        return MachineFamily.HEAT;
    }

    private float crucibleLevel(DiagramState s) {
        if (!s.running()) {
            return s.status() == MachineStatus.NO_ENERGY && s.progress() > 0.12F && s.progress() < 0.76F ? 0.5F : 0F;
        }
        float f = s.phaseFraction(phases());
        return switch (s.currentPhase(phases())) {
            case LOAD -> 0.1F;
            case MELT -> 0.1F + 0.75F * f;
            case POUR -> 0.85F * (1 - f);
            default -> 0F;
        };
    }

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        int phase = s.currentPhase(phases());
        float f = s.phaseFraction(phases());
        boolean moving = s.running();
        VanillaGui.pipe(g, 3, 0, 9, CENTRE, 9, CENTRE, HOPPER_Y - 1);
        if (phase == LOAD && moving) {
            DiagramParts.ore(g, Math.round(Math.min(1F, f * 1.6F) * (CENTRE - 3)), 7);
        }
        DiagramParts.chimney(g, 58, 2, 32, s.ticks(), moving);
        DiagramParts.dome(g, DOME_X, DOME_Y, DOME_W, DOME_H, 5);
        float level = crucibleLevel(s);
        if (crucibles == 1) {
            DiagramParts.crucible(g, CENTRE - 9, BASE_Y - 17, 18, 16, level, s.ticks());
        } else {
            for (int i = 0; i < crucibles; i++) {
                float own = s.inputFilled(i) || moving ? level : 0F;
                DiagramParts.crucible(g, CENTRE - 20 + i * 14, BASE_Y - 13, 12, 12, own, s.ticks());
            }
        }
        if (phase == LOAD && moving && f > 0.6F) {
            DiagramParts.ore(g, CENTRE - 3, HOPPER_Y + 12 + Math.round((f - 0.6F) / 0.4F * 10));
        }
        DiagramParts.hopper(g, CENTRE - 8, HOPPER_Y);
        if (s.hasTank()) {
            VanillaGui.pipe(g, 3, DOME_X + DOME_W, TAR_Y, W, TAR_Y);
        }
        int[] opening = DiagramParts.firebox(g, DOME_X - 2, BASE_Y, DOME_W + 4, BASE_H);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving ? s.ticks() : 0);
        } else if (electric(s)) {
            DiagramParts.heater(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, moving, s.ticks());
        } else {
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, s.fireLit(), s.embers(), s.ticks());
        }
        g.fill(DOME_X + DOME_W - 3, TAP_Y - 1, STREAM_X + 2, TAP_Y + 3, 0xFF1E1E1E);
        g.fill(DOME_X + DOME_W - 2, TAP_Y, STREAM_X + 1, TAP_Y + 2, DiagramParts.IRON_MID);
        g.fill(DOME_X + DOME_W - 2, TAP_Y, STREAM_X + 1, TAP_Y + 1, DiagramParts.IRON_LIGHT);
        if (phase == POUR && moving) {
            DiagramParts.stream(g, STREAM_X - 1, TAP_Y + 3, MOULD_Y + 1, s.ticks());
        }
        DiagramParts.tray(g, MOULD_X - 2, TRAY_Y, W - MOULD_X + 2);
        float mould = !moving ? 0F : phase == POUR ? f : 0F;
        DiagramParts.mould(g, MOULD_X, MOULD_Y, 20, mould, false);
        if (moving && phase == OUT) {
            DiagramParts.ingot(g, MOULD_X + 4 + Math.round(f * (W - MOULD_X - 13)), TRAY_Y - 4);
        } else if (s.status() == MachineStatus.OUTPUT_FULL) {
            DiagramParts.ingot(g, W - 10, TRAY_Y - 4);
        }
    }

    @Override
    public void chips(GuiGraphics g, Font font, DiagramState s, List<StepState> steps) {
        MachineKit.tag(g, font, 2, 22, CENTRE - 9, 27, 1, steps.get(0));
        MachineKit.tag(g, font, 2, 68, DOME_X + 5, 73, 2, steps.get(1));
        MachineKit.tag(g, font, 2, 46, CENTRE - 9, 51, 3, steps.get(2));
        MachineKit.tag(g, font, W - 12, 38, STREAM_X, TAP_Y - 1, 4, steps.get(3));
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (MachineDiagram.inside(mouseX, mouseY, DOME_X - 2, BASE_Y, DOME_W + 4, BASE_H)) {
            return List.of(DiagramLines.drive(s));
        }
        return List.of();
    }
}
