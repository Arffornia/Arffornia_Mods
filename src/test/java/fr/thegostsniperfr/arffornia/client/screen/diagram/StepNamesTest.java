package fr.thegostsniperfr.arffornia.client.screen.diagram;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import org.junit.jupiter.api.Test;

class StepNamesTest {
    private static DiagramState running(boolean hasFuel, int drive) {
        return new DiagramState(MachineStatus.RUNNING, 0.5F, 0F, drive, hasFuel, false, null, 0, 0, 1_000, 40_000, 200, 0F, null, 1);
    }

    @Test
    void tunnelKilnStep2_isNamedHeat_whenFeOnlyDrivesIt() {
        TunnelKilnDiagram kiln = new TunnelKilnDiagram();

        String step = kiln.stepKeys(running(false, MachineData.DRIVE_ENERGY)).get(1);

        assertEquals("gui.arffornia.machine.step.heat", step);
    }

    @Test
    void tunnelKilnStep2_staysFire_onRotation() {
        TunnelKilnDiagram kiln = new TunnelKilnDiagram();

        String step = kiln.stepKeys(running(false, MachineData.DRIVE_ROTATION)).get(1);

        assertEquals("gui.arffornia.machine.step.fire", step);
    }

    @Test
    void smelterFireStep_staysFire_whenItsFireboxRunsOnFe() {
        FurnaceDiagram smelter = FurnaceDiagram.smelter();

        String step = smelter.stepKeys(running(true, MachineData.DRIVE_ENERGY)).get(1);

        assertEquals("gui.arffornia.machine.step.fire", step);
    }

    @Test
    void alloyFurnaceFireStep_isNamedHeat_whenBuiltWithAnEnergyPortAndNoFirebox() {
        FurnaceDiagram alloy = FurnaceDiagram.alloyFurnace();

        String step = alloy.stepKeys(running(false, MachineData.DRIVE_ENERGY)).get(1);

        assertEquals("gui.arffornia.machine.step.heat", step);
    }
}
