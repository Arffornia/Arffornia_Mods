package fr.thegostsniperfr.arffornia.datagen;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Set;

public final class ModBlockLootProvider extends BlockLootSubProvider {
    private static final List<Block> SELF_DROPPING = List.of(
            ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.MACHINE_CASING.get(),
            ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.ITEM_INPUT_PORT.get(), ModBlocks.ITEM_OUTPUT_PORT.get(),
            ModBlocks.ENERGY_INPUT_PORT.get(), ModBlocks.ALLOY_CRUCIBLE.get(), ModBlocks.MOLTEN_CHANNEL.get(),
            ModBlocks.STEAM_TURBINE.get(), ModBlocks.HELIOSTAT_RECEIVER.get(), ModBlocks.HELIOSTAT_MIRROR.get(),
            ModBlocks.FLUID_INPUT_PORT.get(), ModBlocks.FLUID_OUTPUT_PORT.get(), ModBlocks.SETTLING_TANK_CASING.get(),
            ModBlocks.SETTLING_TANK_CONTROLLER.get(), ModBlocks.TUNNEL_KILN_ENTRY.get(), ModBlocks.TUNNEL_KILN_EXIT.get(),
            ModBlocks.TUNNEL_KILN_CASING.get(),
            ModBlocks.INJECTOR_CONTROLLER.get(), ModBlocks.SPECTROMETER_CORE.get(), ModBlocks.CALORIMETER_CORE.get(),
            ModBlocks.QUANTUM_TRAP_CORE.get(), ModBlocks.VOID_ANALYSER_CORE.get(),
            ModBlocks.PYLON_MK1.get(), ModBlocks.PYLON_MK2.get(), ModBlocks.PYLON_MK3.get(), ModBlocks.FIREBOX.get(),
            ModBlocks.ASSEMBLER_CONTROLLER.get());

    public ModBlockLootProvider(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    @Override
    protected void generate() {
        SELF_DROPPING.forEach(this::dropSelf);
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        return SELF_DROPPING;
    }
}
