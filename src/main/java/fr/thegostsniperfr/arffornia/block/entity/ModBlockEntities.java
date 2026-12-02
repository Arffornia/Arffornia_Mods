package fr.thegostsniperfr.arffornia.block.entity;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.crate.CrateBlockEntity;
import fr.thegostsniperfr.arffornia.tutorial.gate.TutorialGateBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.machine.alloy.AlloyFurnaceBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.SteamTurbineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Arffornia.MODID);

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpaceElevatorBlockEntity>> SPACE_ELEVATOR_BE =
            BLOCK_ENTITIES.register("space_elevator", () ->
                    BlockEntityType.Builder.of(SpaceElevatorBlockEntity::new,
                            ModBlocks.SPACE_ELEVATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrafterBlockEntity>> CRAFTER_BE =
            BLOCK_ENTITIES.register("crafter_block", () ->
                    BlockEntityType.Builder.of(CrafterBlockEntity::new,
                            ModBlocks.CRAFTER_BLOCK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MultiblockPartBlockEntity>> MULTIBLOCK_PART_BE =
            BLOCK_ENTITIES.register("multiblock_part", () ->
                    BlockEntityType.Builder.of(MultiblockPartBlockEntity::new, ModBlocks.MULTIBLOCK_PART.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MultiblockMachineBlockEntity>> SMELTER_BE =
            BLOCK_ENTITIES.register("smelter", () ->
                    BlockEntityType.Builder.<MultiblockMachineBlockEntity>of((pos, state) -> new MultiblockMachineBlockEntity(
                            ModBlockEntities.SMELTER_BE.get(), MachineTypes.SMELTER, pos, state), ModBlocks.SMELTER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AlloyFurnaceBlockEntity>> ALLOY_FURNACE_BE =
            BLOCK_ENTITIES.register("alloy_furnace", () ->
                    BlockEntityType.Builder.of(AlloyFurnaceBlockEntity::new, ModBlocks.ALLOY_FURNACE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TutorialGateBlockEntity>> TUTORIAL_GATE_BE =
            BLOCK_ENTITIES.register("tutorial_gate", () -> BlockEntityType.Builder.of(TutorialGateBlockEntity::new, ModBlocks.TUTORIAL_GATE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SettlingTankBlockEntity>> SETTLING_TANK_BE =
            BLOCK_ENTITIES.register("settling_tank", () ->
                    BlockEntityType.Builder.of(SettlingTankBlockEntity::new, ModBlocks.SETTLING_TANK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TunnelKilnBlockEntity>> TUNNEL_KILN_BE =
            BLOCK_ENTITIES.register("tunnel_kiln", () ->
                    BlockEntityType.Builder.of(TunnelKilnBlockEntity::new, ModBlocks.TUNNEL_KILN.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrateBlockEntity>> CRATE_BE =
            BLOCK_ENTITIES.register("crate", () -> BlockEntityType.Builder.of(CrateBlockEntity::new, ModBlocks.CRATE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamTurbineBlockEntity>> STEAM_TURBINE_BE =
            BLOCK_ENTITIES.register("steam_turbine", () -> BlockEntityType.Builder.of(SteamTurbineBlockEntity::new, ModBlocks.STEAM_TURBINE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReceiverBlockEntity>> HELIOSTAT_RECEIVER_BE =
            BLOCK_ENTITIES.register("heliostat_receiver", () -> BlockEntityType.Builder.of(ReceiverBlockEntity::new, ModBlocks.HELIOSTAT_RECEIVER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InjectorBlockEntity>> ACCELERATOR_INJECTOR_BE =
            BLOCK_ENTITIES.register("particle_injector", () -> BlockEntityType.Builder.of(InjectorBlockEntity::new, ModBlocks.PARTICLE_INJECTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DetectorBlockEntity>> ACCELERATOR_DETECTOR_BE =
            BLOCK_ENTITIES.register("accelerator_detector", () -> BlockEntityType.Builder.of(DetectorBlockEntity::new, ModBlocks.SPECTROMETER.get(),
                    ModBlocks.CALORIMETER.get(), ModBlocks.QUANTUM_TRAP.get(), ModBlocks.VOID_ANALYSER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonBlockEntity>> ACCELERATOR_PYLON_BE =
            BLOCK_ENTITIES.register("accelerator_pylon", () -> BlockEntityType.Builder.of(PylonBlockEntity::new,
                    ModBlocks.PYLON_MK1.get(), ModBlocks.PYLON_MK2.get(), ModBlocks.PYLON_MK3.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MirrorBlockEntity>> HELIOSTAT_MIRROR_BE =
            BLOCK_ENTITIES.register("heliostat_mirror", () -> BlockEntityType.Builder.of(MirrorBlockEntity::new, ModBlocks.HELIOSTAT_MIRROR.get()).build(null));
}
