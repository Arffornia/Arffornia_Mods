package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The line of the lesson {@code first_line} as one plan, front to the north: the Smelter's output stands on a hopper that
 * fills the Assembler's Firebox. The lesson's room is the same line facing south ({@code TutorialPlotProvider}).
 *
 * @param plan      both machines, the hopper, the Smelter's tar port and what holds the Smelter up
 * @param assembler the Assembler's definition, whose controller is at {@link #ASSEMBLER_CONTROLLER}
 */
public record FirstLine(MultiblockPlan plan, MultiblockDefinition assembler) {
    public static final BlockPos ASSEMBLER_CONTROLLER = new BlockPos(2, 0, 0);
    public static final BlockPos FIREBOX = new BlockPos(4, 0, 1);
    public static final BlockPos HOPPER = new BlockPos(5, 0, 1);
    public static final BlockPos SMELTER_CONTROLLER = new BlockPos(6, 2, 0);
    public static final BlockPos TAR_OUT = new BlockPos(5, 2, 0);
    public static final BlockPos TAR_IN = new BlockPos(0, 0, 1);

    private static final BlockPos SMELTER = new BlockPos(5, 1, 0);
    private static final List<BlockPos> LEGS = List.of(new BlockPos(6, 0, 0), new BlockPos(7, 0, 0), new BlockPos(6, 0, 2), new BlockPos(7, 0, 2));

    public static Optional<FirstLine> of(Collection<MultiblockDefinition> definitions) {
        Optional<MultiblockDefinition> smelter = triggeredBy(definitions, ModBlocks.SMELTER_CONTROLLER.get());
        Optional<MultiblockDefinition> assembler = triggeredBy(definitions, ModBlocks.ASSEMBLER_CONTROLLER.get());
        return smelter.isEmpty() || assembler.isEmpty() ? Optional.empty() : Optional.of(new FirstLine(plan(smelter.get(), assembler.get()), assembler.get()));
    }

    private static Optional<MultiblockDefinition> triggeredBy(Collection<MultiblockDefinition> definitions, Block controller) {
        return definitions.stream().filter(definition -> definition.trigger() == controller).findFirst();
    }

    private static MultiblockPlan plan(MultiblockDefinition smelter, MultiblockDefinition assembler) {
        List<BlockPlacement> blocks = new ArrayList<>();
        for (BlockPlacement block : MultiblockPlan.of(assembler).blocks()) {
            blocks.add(block.pos().equals(FIREBOX) ? new BlockPlacement(FIREBOX, MachineSheet.inPlaceOf(block.state(), ModBlocks.FIREBOX.get())) : block);
        }
        for (BlockPlacement block : MultiblockPlan.of(smelter).blocks()) {
            BlockPos pos = block.pos().offset(SMELTER);
            blocks.add(new BlockPlacement(pos, pos.equals(TAR_OUT) ? PortBlock.of(PortKind.FLUID_OUTPUT, Direction.NORTH) : block.state()));
        }
        blocks.add(new BlockPlacement(HOPPER, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST)));
        BlockState leg = Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState();
        LEGS.forEach(pos -> blocks.add(new BlockPlacement(pos, leg)));
        return new MultiblockPlan(smelter, List.copyOf(blocks), SMELTER_CONTROLLER);
    }
}
