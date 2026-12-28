package fr.thegostsniperfr.arffornia.compat;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import java.util.Optional;

@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD)
public class CapabilityRegistration {

    private static Optional<SpaceElevatorBlockEntity> portController(Level level, BlockPos pos) {
        return level instanceof ServerLevel server ? SpaceElevatorPartBlock.controllerOfPort(server, pos) : SpaceElevatorPartBlock.controllerOf(level, pos);
    }

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        // --- Space Elevator Capabilities  ---
        event.registerBlock(
                Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> state.getValue(SpaceElevatorPartBlock.LOOK) != PartLook.PORT ? null
                        : portController(level, pos).filter(elevator -> elevator.portFront(pos).filter(front -> front == side).isPresent())
                        .map(SpaceElevatorBlockEntity::intake).orElse(null),
                ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()
        );

        event.registerBlock(Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> be instanceof MultiblockPartBlockEntity part ? part.items(side) : null,
                ModBlocks.MULTIBLOCK_PART.get());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                (level, pos, state, be, side) -> be instanceof MultiblockPartBlockEntity part ? part.energy(side) : null,
                ModBlocks.MULTIBLOCK_PART.get());
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> be instanceof MultiblockPartBlockEntity part ? part.fluids(side) : null,
                ModBlocks.MULTIBLOCK_PART.get());
    }
}
