package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/**
 * A coal-fired furnace in section: ore drops from the hopper into the crucible under a brick dome, the fire burns in
 * the firebox below, the metal melts, the tap pours it into a mould and the ingot goes out (the Smelter, spec 028 and
 * Mods#234). The Alloy Furnace draws one crucible per metal, poured together into one mould.
 * <p>
 * One progress drives the drawing: 0-12 % hopper, 12-42 % melt, 42-76 % pour, 76-100 % out. The fire is not a step of
 * the cycle but what feeds it, so it carries no number and follows the burn left.
 */
public final class FurnaceDiagram implements MachineDiagram {
    static final float[] PHASES = {0F, 0.12F, 0.42F, 0.76F, 1F};
    private static final int LOAD = 0;
    private static final int MELT = 1;
    private static final int POUR = 2;
    private static final int OUT = 3;

    private static final int DOME_X = 61;
    private static final int DOME_Y = 52;
    private static final int DOME_W = 56;
    private static final int DOME_H = 30;
    private static final int FIREBOX_Y = DOME_Y + DOME_H;
    private static final int HOPPER_X = DOME_X + DOME_W / 2 - 8;
    private static final int HOPPER_Y = 45;
    private static final int MOULD_X = 121;
    private static final int MOULD_Y = 83;
    private static final int ARROW_X = 147;
    private static final int ARROW_Y = 80;
    static final int TANK_X = 177;
    static final int TANK_Y = 17;
    static final int TANK_W = 14;
    static final int TANK_H = 41;

    private final int crucibles;
    private final String loadKey;

    private FurnaceDiagram(int crucibles, String loadKey) {
        this.crucibles = crucibles;
        this.loadKey = loadKey;
    }

    public static FurnaceDiagram smelter() {
        return new FurnaceDiagram(1, "gui.arffornia.machine.step.hopper");
    }

    public static FurnaceDiagram alloyFurnace() {
        return new FurnaceDiagram(3, "gui.arffornia.machine.step.load");
    }

    private static float crucibleLevel(DiagramState s) {
        float f = s.phaseFraction(PHASES);
        return switch (s.currentPhase(PHASES)) {
            case LOAD -> 0.1F;
            case MELT -> 0.1F + 0.75F * f;
            case POUR -> 0.85F * (1 - f);
            default -> 0F;
        };
    }

    @Override
    public void draw(GuiGraphics g, Font font, DiagramState s) {
        int phase = s.currentPhase(PHASES);
        float f = s.phaseFraction(PHASES);
        boolean moving = s.running();
        int inputsCentre = 10 + 3 * 18 / 2 - 1;
        int hopperCentre = HOPPER_X + 8;
        VanillaGui.pipe(g, 3, inputsCentre, 37, inputsCentre, 41, hopperCentre, 41, hopperCentre, HOPPER_Y - 1);
        if (phase == LOAD && moving) {
            DiagramParts.ore(g, inputsCentre - 3 + Math.round(Math.min(1F, f * 1.6F) * (hopperCentre - inputsCentre)), 39);
        }
        DiagramParts.chimney(g, DOME_X + DOME_W - 8, 40, 12, s.ticks(), moving);
        DiagramParts.dome(g, DOME_X, DOME_Y, DOME_W, DOME_H, 5);
        float level = s.status() == MachineStatus.OUTPUT_FULL ? 0F : crucibleLevel(s);
        if (crucibles == 1) {
            DiagramParts.crucible(g, hopperCentre - 7, FIREBOX_Y - 14, 14, 14, level, s.ticks());
        } else {
            for (int i = 0; i < crucibles; i++) {
                float own = s.inputFilled(i) || s.running() ? level : 0F;
                DiagramParts.crucible(g, hopperCentre - 20 + i * 14, FIREBOX_Y - 12, 12, 12, own, s.ticks());
            }
        }
        if (phase == LOAD && moving && f > 0.6F) {
            DiagramParts.ore(g, hopperCentre - 3, HOPPER_Y + 12 + Math.round((f - 0.6F) / 0.4F * 8));
        }
        DiagramParts.hopper(g, HOPPER_X, HOPPER_Y);
        int[] opening = DiagramParts.firebox(g, DOME_X - 2, FIREBOX_Y, DOME_W + 4, 18);
        if (s.onRotation()) {
            DiagramParts.gears(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, s.running() ? s.ticks() : 0);
        } else {
            float lit = s.firePowered() ? s.burn() : s.running() ? 1F : 0F;
            DiagramParts.fireBed(g, opening[0] + 1, opening[1] + 1, opening[2] - 2, opening[3] - 2, lit, s.ticks());
        }
        if (s.hasFuel()) {
            VanillaGui.flame(g, 12, 70, s.burn());
            VanillaGui.pipe(g, 3, 28, 95, DOME_X - 2, 95);
        } else if (!s.onRotation()) {
            DiagramParts.energy(g, 9, 70, 18, 34, s.energyCapacity() > 0 ? s.energy() / (float) s.energyCapacity() : 0);
            VanillaGui.pipe(g, 3, 28, 95, DOME_X - 2, 95);
        }
        int tapY = 74;
        int tapEnd = MOULD_X + 10;
        VanillaGui.pipe(g, 3, DOME_X + DOME_W - 1, tapY, tapEnd, tapY, tapEnd, MOULD_Y - 3);
        if (phase == POUR && moving) {
            int run = Math.round(f * 24);
            int horizontal = Math.min(run, tapEnd - (DOME_X + DOME_W - 1));
            g.fill(DOME_X + DOME_W - 1, tapY, DOME_X + DOME_W - 1 + horizontal, tapY + 1, DiagramParts.MOLTEN);
            DiagramParts.stream(g, tapEnd, tapY, tapY + Math.min(MOULD_Y - tapY, Math.max(0, run - horizontal)), s.ticks());
        }
        VanillaGui.inset(g, MOULD_X - 2, MOULD_Y - 2, 26, 10, VanillaGui.PIPE);
        float mould = phase == POUR ? f : phase == OUT ? 1F : 0F;
        DiagramParts.mould(g, MOULD_X, MOULD_Y, 22, s.status() == MachineStatus.OUTPUT_FULL ? 1F : mould, phase == OUT || !moving);
        VanillaGui.arrow(g, ARROW_X, ARROW_Y, moving && phase == OUT ? f : 0F);
        if (s.hasTank()) {
            VanillaGui.pipe(g, 3, DOME_X + DOME_W - 4, 60, TANK_X + TANK_W / 2, 60, TANK_X + TANK_W / 2, TANK_Y + TANK_H);
            DiagramParts.tank(g, TANK_X, TANK_Y, TANK_W, TANK_H, s.fluid(), s.fluidAmount(), s.fluidCapacity());
        } else if (s.status() == MachineStatus.NO_FLUID_PORT) {
            DiagramParts.missingTank(g, TANK_X, TANK_Y, TANK_W, TANK_H);
        }
    }

    @Override
    public void labels(GuiGraphics g, Font font, DiagramState s) {
        MachineStatus status = s.status();
        // the no-port note takes the title row down to y 26; the chimney only smokes while running, so the label can drop then
        DiagramParts.step(g, font, DiagramParts.numbered(1, loadKey), 66, status == MachineStatus.NO_FLUID_PORT ? 28 : 22, s.phase(LOAD, PHASES));
        DiagramParts.stepRight(g, font, DiagramParts.numbered(2, "gui.arffornia.machine.step.melt"), HOPPER_X - 3, 44, s.phase(MELT, PHASES));
        DiagramParts.step(g, font, DiagramParts.numbered(3, "gui.arffornia.machine.step.pour"), 121, 64, s.phase(POUR, PHASES));
        if (s.hasTank()) {
            Component tar = Component.translatable("gui.arffornia.machine.step.tar");
            DiagramParts.stepRight(g, font, tar, TANK_X - 3, 34, StepState.IDLE);
        }
        if (status == MachineStatus.OUTPUT_FULL) {
            outputFull(g, font, s, 4);
        } else {
            DiagramParts.stepRight(g, font, DiagramParts.numbered(4, "gui.arffornia.machine.step.out"), 192, outLabelY(s), s.phase(OUT, PHASES));
        }
        if (status == MachineStatus.NO_ENERGY) {
            noPower(g, font, s, DOME_X + 3, FIREBOX_Y + 2, DOME_W - 6, 14);
        } else {
            Component drive = Component.translatable(s.onRotation() ? "gui.arffornia.machine.step.rotation"
                    : s.hasFuel() ? "gui.arffornia.machine.step.fire" : "gui.arffornia.machine.step.energy");
            DiagramParts.step(g, font, drive, 30, 99, s.running() ? StepState.DONE : StepState.IDLE);
        }
        if (status == MachineStatus.NO_FLUID_PORT) {
            VanillaGui.blocked(g, TANK_X, 28, TANK_W, TANK_Y + TANK_H - 28);
            // over the title row, where the progress would be: the only free band next to the tank
            List<Component> lines = List.of(Component.translatable("gui.arffornia.machine.note.no_tank"),
                    Component.translatable("gui.arffornia.machine.note.no_tank_fix"));
            int noteX = TANK_X + TANK_W - VanillaGui.noteWidth(font, lines);
            VanillaGui.note(g, font, lines, noteX, 3);
            VanillaGui.badge(g, font, TANK_X + TANK_W - 5, 27);
        }
    }

    /** The outputs framed in red, a badge and the note under them, in place of the last step's label. */
    static void outputFull(GuiGraphics g, Font font, DiagramState s, int step) {
        int x = s.layout().outputs().get(0).x() - 1;
        int top = s.layout().outputs().stream().mapToInt(p -> p.y()).min().orElse(0) - 1;
        int bottom = s.layout().outputs().stream().mapToInt(p -> p.y()).max().orElse(0) + 17;
        int left = s.layout().outputs().stream().mapToInt(p -> p.x()).min().orElse(0) - 1;
        VanillaGui.blocked(g, left, top, x + 18 - left, bottom - top);
        VanillaGui.badge(g, font, x + 13, top - 6);
        List<Component> lines = List.of(Component.translatable("gui.arffornia.machine.step", step,
                Component.translatable("gui.arffornia.machine.status.output_full")), Component.translatable("gui.arffornia.machine.note.output_full_fix"));
        VanillaGui.note(g, font, lines, 193 - VanillaGui.noteWidth(font, lines), bottom + 2);
    }

    /** The fuel slot (or the power gauge) and the fire framed in red, a badge and the note under them. */
    static void noPower(GuiGraphics g, Font font, DiagramState s, int fireX, int fireY, int fireW, int fireH) {
        VanillaGui.blocked(g, fireX, fireY, fireW, fireH);
        if (s.hasFuel()) {
            VanillaGui.blocked(g, s.layout().fuel().x() - 1, s.layout().fuel().y() - 1, 18, 18);
        }
        VanillaGui.badge(g, font, fireX + fireW - 5, fireY - 6);
        String cause = s.hasFuel() ? "fire_out" : s.onRotation() ? "too_slow" : "no_power";
        List<Component> lines = List.of(Component.translatable("gui.arffornia.machine.note." + cause),
                Component.translatable("gui.arffornia.machine.note." + cause + "_fix", KineticDrive.MIN_RPM));
        VanillaGui.note(g, font, lines, 30, fireY + fireH + 3);
    }

    /** Under the lowest output slot, so the last step's label stays by its slot. */
    static int outLabelY(DiagramState s) {
        return s.layout().outputs().stream().mapToInt(p -> p.y()).max().orElse(80) + 19;
    }

    @Override
    public List<Component> tooltip(DiagramState s, int mouseX, int mouseY) {
        if (s.hasTank() && MachineDiagram.inside(mouseX, mouseY, TANK_X, TANK_Y, TANK_W, TANK_H)) {
            return List.of(tankLine(s));
        }
        if (MachineDiagram.inside(mouseX, mouseY, DOME_X - 2, FIREBOX_Y, DOME_W + 4, 18)) {
            return List.of(driveLine(s));
        }
        return List.of();
    }

    static Component tankLine(DiagramState s) {
        return s.fluidAmount() > 0 && s.fluid() != Fluids.EMPTY
                ? Component.translatable("gui.arffornia.machine.tank", new FluidStack(s.fluid(), 1).getHoverName(), s.fluidAmount(), s.fluidCapacity())
                : Component.translatable("gui.arffornia.machine.tank_empty", s.fluidCapacity());
    }

    static Component driveLine(DiagramState s) {
        if (s.onRotation()) {
            return Component.translatable("gui.arffornia.machine.drive.rotation");
        }
        if (s.hasFuel() && s.firePowered()) {
            return Component.translatable("gui.arffornia.machine.drive.fire", Math.round(s.burn() * 100));
        }
        return Component.translatable("gui.arffornia.machine.energy", s.energy(), s.energyCapacity());
    }
}
