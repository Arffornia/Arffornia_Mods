package fr.thegostsniperfr.arffornia.machine.alloy;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The formed Alloy Furnace. Two kilns run a recipe at its listed time; each further kiln adds half of that speed, so a
 * third kiln makes it 1.5 times faster for the same energy per craft.
 */
public class AlloyFurnaceBlockEntity extends MultiblockMachineBlockEntity {
    public static final int BASE_KILNS = 2;

    public AlloyFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ALLOY_FURNACE_BE.get(), MachineTypes.ALLOY_FURNACE, pos, state);
    }

    @Override
    protected int craftTicks(MachineRecipe recipe) {
        int kilns = Math.max(BASE_KILNS, units());
        return Math.max(1, (recipe.time() * BASE_KILNS + kilns - 1) / kilns);
    }
}
