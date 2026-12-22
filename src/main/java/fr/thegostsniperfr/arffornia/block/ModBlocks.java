package fr.thegostsniperfr.arffornia.block;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorItem;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.crate.CrateBlock;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlock;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlock;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlock;
import fr.thegostsniperfr.arffornia.machine.alloy.AlloyFurnaceBlock;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlock;
import fr.thegostsniperfr.arffornia.machine.alloy.MoltenChannelBlock;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorBlock;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlock;
import fr.thegostsniperfr.arffornia.machine.heliostat.SteamTurbineBlock;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlock;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlock;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlock;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import fr.thegostsniperfr.arffornia.tutorial.gate.TutorialGateBlock;

import java.util.function.Function;
import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(Arffornia.MODID);

    public static final DeferredBlock<SpaceElevator> SPACE_ELEVATOR = registerBlock("space_elevator", () -> new SpaceElevator(),
            block -> new SpaceElevatorItem(block, new Item.Properties()));
    public static final DeferredBlock<Block> SPACE_ELEVATOR_PART_BLOCK = BLOCKS.register("space_elevator_part_block", SpaceElevatorPartBlock::new);

    public static final DeferredBlock<MultiblockPartBlock> MULTIBLOCK_PART = BLOCKS.register("multiblock_part", () -> new MultiblockPartBlock());

    public static final DeferredBlock<Block> MACHINE_CASING = registerBlock("machine_casing",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<ControllerBlock> SMELTER_CONTROLLER = registerBlock("smelter_controller",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<PortBlock> ITEM_INPUT_PORT = registerBlock("item_input_port", () -> port(PortKind.ITEM_INPUT));
    public static final DeferredBlock<PortBlock> ITEM_OUTPUT_PORT = registerBlock("item_output_port", () -> port(PortKind.ITEM_OUTPUT));
    public static final DeferredBlock<PortBlock> ENERGY_INPUT_PORT = registerBlock("energy_input_port", () -> port(PortKind.ENERGY_INPUT));
    public static final DeferredBlock<CrateBlock> CRATE = registerBlock("crate", () -> new CrateBlock());

    public static final DeferredBlock<SmelterBlock> SMELTER = BLOCKS.register("smelter", () -> new SmelterBlock());

    public static final DeferredBlock<ControllerBlock> ALLOY_CRUCIBLE = registerBlock("alloy_crucible",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().lightLevel(state -> 3)));
    public static final DeferredBlock<MoltenChannelBlock> MOLTEN_CHANNEL = registerBlock("molten_channel",
            () -> new MoltenChannelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<TutorialGateBlock> TUTORIAL_GATE = registerBlock("tutorial_gate",
            () -> new TutorialGateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(-1.0F, 3600000.0F).noCollission()
                    .noLootTable().lightLevel(state -> 10).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<AlloyFurnaceBlock> ALLOY_FURNACE = BLOCKS.register("alloy_furnace", () -> new AlloyFurnaceBlock());

    public static final DeferredBlock<SteamTurbineBlock> STEAM_TURBINE = registerBlock("steam_turbine",
            () -> new SteamTurbineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));
    public static final DeferredBlock<ReceiverBlock> HELIOSTAT_RECEIVER = registerBlock("heliostat_receiver",
            () -> new ReceiverBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(3.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(ReceiverBlock.LIT) ? 12 : 0)));
    public static final DeferredBlock<MirrorBlock> HELIOSTAT_MIRROR = registerBlock("heliostat_mirror",
            () -> new MirrorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F, 6.0F).sound(SoundType.GLASS)
                    .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK).noOcclusion()));

    public static final DeferredBlock<PortBlock> FLUID_INPUT_PORT = registerBlock("fluid_input_port", () -> port(PortKind.FLUID_INPUT));
    public static final DeferredBlock<PortBlock> FLUID_OUTPUT_PORT = registerBlock("fluid_output_port", () -> port(PortKind.FLUID_OUTPUT));
    public static final DeferredBlock<Block> SETTLING_TANK_CASING = registerBlock("settling_tank_casing",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.COPPER).requiresCorrectToolForDrops()));
    public static final DeferredBlock<ControllerBlock> SETTLING_TANK_CONTROLLER = registerBlock("settling_tank_controller",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.COPPER).requiresCorrectToolForDrops()));
    public static final DeferredBlock<SettlingTankBlock> SETTLING_TANK = BLOCKS.register("settling_tank", () -> new SettlingTankBlock());
    public static final DeferredBlock<ControllerBlock> INJECTOR_CONTROLLER = registerBlock("injector_controller",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));
    public static final DeferredBlock<InjectorBlock> PARTICLE_INJECTOR = BLOCKS.register("particle_injector", () -> new InjectorBlock());
    public static final DeferredBlock<PylonBlock> PYLON_MK1 = registerBlock("accelerator_pylon_mk1", () -> pylon(45));
    public static final DeferredBlock<PylonBlock> PYLON_MK2 = registerBlock("accelerator_pylon_mk2", () -> pylon(60));
    public static final DeferredBlock<PylonBlock> PYLON_MK3 = registerBlock("accelerator_pylon_mk3", () -> pylon(90));
    public static final DeferredBlock<ControllerBlock> SPECTROMETER_CORE = registerBlock("spectrometer_core",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(3.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));
    public static final DeferredBlock<DetectorBlock> SPECTROMETER = BLOCKS.register("spectrometer", () -> new DetectorBlock());
    public static final DeferredBlock<ControllerBlock> CALORIMETER_CORE = registerBlock("calorimeter_core", () -> detectorCore(MapColor.COLOR_RED));
    public static final DeferredBlock<DetectorBlock> CALORIMETER = BLOCKS.register("calorimeter", () -> new DetectorBlock());
    public static final DeferredBlock<ControllerBlock> QUANTUM_TRAP_CORE = registerBlock("quantum_trap_core", () -> detectorCore(MapColor.COLOR_CYAN));
    public static final DeferredBlock<DetectorBlock> QUANTUM_TRAP = BLOCKS.register("quantum_trap", () -> new DetectorBlock());
    public static final DeferredBlock<ControllerBlock> VOID_ANALYSER_CORE = registerBlock("void_analyser_core", () -> detectorCore(MapColor.COLOR_BLACK));
    public static final DeferredBlock<DetectorBlock> VOID_ANALYSER = BLOCKS.register("void_analyser", () -> new DetectorBlock());

    private static ControllerBlock detectorCore(MapColor colour) {
        return new ControllerBlock(BlockBehaviour.Properties.of().mapColor(colour).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());
    }

    private static PylonBlock pylon(int maxBend) {
        return new PylonBlock(maxBend, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL)
                .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK).noOcclusion().lightLevel(state -> state.getValue(PylonBlock.PART) == PylonBlock.Part.HEAD ? 6 : 0));
    }

    public static final DeferredBlock<ControllerBlock> TUNNEL_KILN_ENTRY = registerBlock("tunnel_kiln_entry",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.5F, 6.0F).sound(SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> TUNNEL_KILN_EXIT = registerBlock("tunnel_kiln_exit",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.5F, 6.0F).sound(SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> TUNNEL_KILN_CASING = registerBlock("tunnel_kiln_casing",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.5F, 6.0F).sound(SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops()));
    public static final DeferredBlock<TunnelKilnBlock> TUNNEL_KILN = BLOCKS.register("tunnel_kiln", () -> new TunnelKilnBlock());

    /**
     * Spec 028: the neutral drive of the Smelter, the Alloy Furnace kilns and the Assembler. It fits their energy port
     * position and burns vanilla furnace fuel while a craft runs.
     */
    public static final DeferredBlock<PortBlock> FIREBOX = registerBlock("firebox",
            () -> new PortBlock(PortKind.FIREBOX, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(3.5F, 6.0F)
                    .sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion()));
    /** Spec 028: the Assembler joins parts from up to four items and one fluid. */
    public static final DeferredBlock<ControllerBlock> ASSEMBLER_CONTROLLER = registerBlock("assembler_controller",
            () -> new ControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<AssemblerBlock> ASSEMBLER = BLOCKS.register("assembler", () -> new AssemblerBlock());
    public static final DeferredBlock<LiquidBlock> WOOD_TAR = BLOCKS.register("wood_tar",
            () -> new LiquidBlock(ModFluids.WOOD_TAR.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(MapColor.COLOR_BLACK)));

    private static PortBlock port(PortKind kind) {
        return new PortBlock(kind, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    }


    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> block) {
        DeferredBlock<T> toReturn = BLOCKS.register(name, block);
        registerBlockItem(name, toReturn);
        return toReturn;
    }

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> block, Function<T, BlockItem> item) {
        DeferredBlock<T> toReturn = BLOCKS.register(name, block);
        ModItems.ITEMS.register(name, () -> item.apply(toReturn.get()));
        return toReturn;
    }

    private static <T extends Block> void registerBlockItem(String name, DeferredBlock<T> block) {
        ModItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    public static void register(IEventBus eventBus) {
        aliasRetiredCrafter();
        BLOCKS.register(eventBus);
    }

    /**
     * The Crafter Block was retired on 2026-12-09. Worlds that still hold one load it as a crafting table, the station
     * it was replaced by, and its invisible top part as air; its block entity type is gone, so vanilla drops that data
     * with a log line when the chunk loads.
     */
    private static void aliasRetiredCrafter() {
        ResourceLocation crafter = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "crafter_block");
        BLOCKS.addAlias(crafter, ResourceLocation.withDefaultNamespace("crafting_table"));
        BLOCKS.addAlias(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "crafter_part_block"), ResourceLocation.withDefaultNamespace("air"));
        ModItems.ITEMS.addAlias(crafter, ResourceLocation.withDefaultNamespace("crafting_table"));
    }
}
