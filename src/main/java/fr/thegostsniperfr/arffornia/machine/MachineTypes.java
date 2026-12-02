package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.MachineType.RecipeSelection;
import fr.thegostsniperfr.arffornia.recipe.CrafterRecipes;
import net.minecraft.resources.ResourceLocation;

public final class MachineTypes {
    public static final MachineType SMELTER = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter"),
            new SlotLayout(2, 2), 20_000, 1_000, "block.arffornia.smelter", RecipeSelection.AUTO);
    public static final MachineType ALLOY_FURNACE = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "alloy_furnace"),
            new SlotLayout(3, 2), 40_000, 2_000, "block.arffornia.alloy_furnace", RecipeSelection.AUTO);
    public static final MachineType SETTLING_TANK = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "settling_tank"),
            new SlotLayout(0, 1), 0, 0, "block.arffornia.settling_tank", RecipeSelection.AUTO);
    public static final MachineType TUNNEL_KILN = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tunnel_kiln"),
            new SlotLayout(1, 1), 40_000, 2_000, "block.arffornia.tunnel_kiln", RecipeSelection.AUTO);
    public static final MachineType INJECTOR = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "particle_accelerator"),
            new SlotLayout(2, 1), 200_000, 10_000, "block.arffornia.particle_injector", RecipeSelection.AUTO);
    public static final MachineType DETECTOR = new MachineType(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "accelerator_detector"),
            new SlotLayout(1, 1), 0, 0, "block.arffornia.spectrometer", RecipeSelection.AUTO);
    public static final MachineType CRAFTER = new MachineType(CrafterRecipes.MACHINE,
            new SlotLayout(9, 2), 12_000, 1_000, "block.arffornia.crafter_block", RecipeSelection.SELECTED);

    private MachineTypes() {
    }
}
