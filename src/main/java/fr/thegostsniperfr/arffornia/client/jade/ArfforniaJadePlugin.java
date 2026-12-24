package fr.thegostsniperfr.arffornia.client.jade;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade names a block by its type. The console over the launch post shares its type with the tower and the rocket, so
 * Jade is told it looks at the post itself. Only Jade loads this class.
 */
@WailaPlugin
public class ArfforniaJadePlugin implements IWailaPlugin {

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addRayTraceCallback((hit, accessor, original) ->
                accessor instanceof BlockAccessor block ? consoleAsPost(registration, block) : accessor);
    }

    private static Accessor<?> consoleAsPost(IWailaClientRegistration registration, BlockAccessor block) {
        BlockState state = block.getBlockState();
        if (!state.is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()) || state.getValue(SpaceElevatorPartBlock.LOOK) != PartLook.CONSOLE) {
            return block;
        }
        BlockState below = block.getLevel().getBlockState(block.getPosition().below());
        return below.is(ModBlocks.SPACE_ELEVATOR.get()) ? registration.blockAccessor().from(block).blockState(below).build() : block;
    }
}
