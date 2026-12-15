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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD)
public class CapabilityRegistration {

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        // --- Space Elevator Capabilities  ---
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.SPACE_ELEVATOR_BE.get(),
                (blockEntity, side) -> blockEntity.getAutomationItemHandler()
        );

        event.registerBlock(
                Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> {
                    if (state.getValue(SpaceElevatorPartBlock.LOOK) == PartLook.PORT) {
                        for (Direction facing : Direction.Plane.HORIZONTAL) {
                            BlockPos controller = pos.subtract(ElevatorLayout.toWorld(BlockPos.ZERO, facing, ElevatorLayout.CAPSULE_PORT));
                            if (level.getBlockEntity(controller) instanceof SpaceElevatorBlockEntity elevator && elevator.facing() == facing) {
                                return elevator.getAutomationItemHandler();
                            }
                        }
                        return null;
                    }
                    if (side == Direction.UP) {
                        return null;
                    }

                    BlockPos mainBlockPos = pos.below();
                    if (level.getBlockEntity(mainBlockPos) instanceof SpaceElevatorBlockEntity mainBe) {
                        return mainBe.getAutomationItemHandler();
                    }

                    return null;
                },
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
