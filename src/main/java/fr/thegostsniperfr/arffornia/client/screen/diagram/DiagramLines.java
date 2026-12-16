package fr.thegostsniperfr.arffornia.client.screen.diagram;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Tooltip lines the machine screens share. */
public final class DiagramLines {
    private DiagramLines() {
    }

    public static Component tank(DiagramState s) {
        return s.fluidAmount() > 0 && s.fluid() != Fluids.EMPTY
                ? Component.translatable("gui.arffornia.machine.tank", new FluidStack(s.fluid(), 1).getHoverName(), s.fluidAmount(), s.fluidCapacity())
                : Component.translatable("gui.arffornia.machine.tank_empty", s.fluidCapacity());
    }

    public static Component drive(DiagramState s) {
        if (s.onRotation()) {
            return Component.translatable("gui.arffornia.machine.drive.rotation");
        }
        if (s.hasFuel() && s.firePowered()) {
            return Component.translatable("gui.arffornia.machine.drive.fire", Math.round(s.burn() * 100));
        }
        return Component.translatable("gui.arffornia.machine.energy", s.energy(), s.energyCapacity());
    }
}
