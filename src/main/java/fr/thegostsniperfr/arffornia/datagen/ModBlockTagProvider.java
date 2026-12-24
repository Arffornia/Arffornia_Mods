package fr.thegostsniperfr.arffornia.datagen;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public final class ModBlockTagProvider extends BlockTagsProvider {
    public ModBlockTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries, ExistingFileHelper helper) {
        super(output, registries, Arffornia.MODID, helper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        tag(BlockTags.NEEDS_IRON_TOOL).add(
                ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(
                ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get(),
                ModBlocks.MULTIBLOCK_PART.get(), ModBlocks.MACHINE_CASING.get(),
                ModBlocks.ITEM_INPUT_PORT.get(), ModBlocks.ITEM_OUTPUT_PORT.get(), ModBlocks.ENERGY_INPUT_PORT.get(),
                ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.SMELTER.get(),
                ModBlocks.ALLOY_CRUCIBLE.get(), ModBlocks.MOLTEN_CHANNEL.get(), ModBlocks.ALLOY_FURNACE.get(),
                ModBlocks.STEAM_TURBINE.get(), ModBlocks.HELIOSTAT_RECEIVER.get(), ModBlocks.HELIOSTAT_MIRROR.get(),
                ModBlocks.FLUID_INPUT_PORT.get(), ModBlocks.FLUID_OUTPUT_PORT.get(), ModBlocks.SETTLING_TANK_CASING.get(),
                ModBlocks.SETTLING_TANK_CONTROLLER.get(), ModBlocks.SETTLING_TANK.get(), ModBlocks.TUNNEL_KILN_ENTRY.get(),
                ModBlocks.TUNNEL_KILN_EXIT.get(), ModBlocks.TUNNEL_KILN_CASING.get(), ModBlocks.TUNNEL_KILN.get(),
                ModBlocks.INJECTOR_CONTROLLER.get(), ModBlocks.PARTICLE_INJECTOR.get(), ModBlocks.SPECTROMETER_CORE.get(),
                ModBlocks.SPECTROMETER.get(), ModBlocks.CALORIMETER_CORE.get(), ModBlocks.CALORIMETER.get(),
                ModBlocks.QUANTUM_TRAP_CORE.get(), ModBlocks.QUANTUM_TRAP.get(), ModBlocks.VOID_ANALYSER_CORE.get(), ModBlocks.VOID_ANALYSER.get(),
                ModBlocks.PYLON_MK1.get(), ModBlocks.PYLON_MK2.get(), ModBlocks.PYLON_MK3.get(), ModBlocks.FIREBOX.get(),
                ModBlocks.ASSEMBLER_CONTROLLER.get(), ModBlocks.ASSEMBLER.get());
        // Registered only with Create (spec 028 kinetic input port).
        tag(BlockTags.MINEABLE_WITH_PICKAXE).addOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "kinetic_input_port"));
        // Registered only with Mekanism (spec 035 gas ports).
        tag(BlockTags.MINEABLE_WITH_PICKAXE).addOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "gas_input_port"))
                .addOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "gas_output_port"));
        // A contraption removes the block entity before the block, so a moved port could not take its structure apart.
        tag(BlockTags.create(ResourceLocation.fromNamespaceAndPath("create", "non_movable")))
                .addOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "kinetic_input_port"));
        // The Elevator's controller holds the only record of its tower: nothing may move it or blow holes in the tower.
        tag(BlockTags.WITHER_IMMUNE).add(ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get());
        tag(BlockTags.DRAGON_IMMUNE).add(ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get());
        tag(Tags.Blocks.RELOCATION_NOT_SUPPORTED).add(ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get());
        tag(CREATE_NON_MOVABLE).add(ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get());
        // What the plots have the player place: the Elevator and the Smelter's port in the tour, the ports and the hopper of the first line.
        tag(TutorialDimension.EDITABLE).add(
                ModBlocks.SPACE_ELEVATOR.get(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get(),
                ModBlocks.MACHINE_CASING.get(), ModBlocks.ITEM_INPUT_PORT.get(), ModBlocks.ITEM_OUTPUT_PORT.get(), ModBlocks.ENERGY_INPUT_PORT.get(),
                ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.SMELTER.get(), ModBlocks.MULTIBLOCK_PART.get(),
                ModBlocks.FLUID_OUTPUT_PORT.get(), ModBlocks.FIREBOX.get(), Blocks.HOPPER);
        // The field guide's builder tip fires on the first use of one of the pack's decoration workbenches (Chipped).
        var workbenches = tag(DECORATION_WORKBENCHES);
        for (String table : new String[]{"botanist_workbench", "glassblower", "carpenters_table", "loom_table", "mason_table", "alchemy_bench", "tinkering_table"}) {
            workbenches.addOptional(ResourceLocation.fromNamespaceAndPath("chipped", table));
        }
    }

    private static final TagKey<Block> CREATE_NON_MOVABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("create", "non_movable"));

    public static final TagKey<Block> DECORATION_WORKBENCHES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "decoration_workbenches"));
}
