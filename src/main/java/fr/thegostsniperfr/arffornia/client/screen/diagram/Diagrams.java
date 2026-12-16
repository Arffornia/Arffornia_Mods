package fr.thegostsniperfr.arffornia.client.screen.diagram;

import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/** The diagram each machine's screen draws, by the {@code machine} id of its recipes. */
public final class Diagrams {
    private static final Map<ResourceLocation, MachineDiagram> BY_MACHINE = Map.of(
            MachineTypes.SMELTER.id(), FurnaceDiagram.smelter(),
            MachineTypes.ALLOY_FURNACE.id(), FurnaceDiagram.alloyFurnace(),
            MachineTypes.ASSEMBLER.id(), new AssemblerDiagram(),
            MachineTypes.TUNNEL_KILN.id(), new TunnelKilnDiagram(),
            MachineTypes.INJECTOR.id(), new AcceleratorDiagram(),
            MachineTypes.DETECTOR.id(), new AcceleratorDiagram());

    private Diagrams() {
    }

    /** The machine's diagram; an unknown machine gets the Smelter's furnace, which every slot layout fits. */
    public static MachineDiagram of(ResourceLocation machine) {
        return BY_MACHINE.getOrDefault(machine, FurnaceDiagram.smelter());
    }
}
