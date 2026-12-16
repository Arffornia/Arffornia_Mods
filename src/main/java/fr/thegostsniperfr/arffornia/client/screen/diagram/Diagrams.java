package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/** The diagram each machine's screen draws, by the {@code machine} id of its recipes. */
public final class Diagrams {
    private Diagrams() {
    }

    /** The machine's diagram; an unknown machine gets the Smelter's furnace, which every slot layout fits. */
    public static MachineDiagram of(ResourceLocation machine) {
        Supplier<MachineDiagram> diagram = machine.equals(MachineTypes.ALLOY_FURNACE.id()) ? FurnaceDiagram::alloyFurnace
                : machine.equals(MachineTypes.ASSEMBLER.id()) ? AssemblerDiagram::new
                : machine.equals(MachineTypes.TUNNEL_KILN.id()) ? TunnelKilnDiagram::new
                : machine.equals(MachineTypes.INJECTOR.id()) || machine.equals(MachineTypes.DETECTOR.id()) ? AcceleratorDiagram::new
                : FurnaceDiagram::smelter;
        return diagram.get();
    }
}
