package fr.thegostsniperfr.arffornia.machine.alloy;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The formed Alloy Furnace. Each kiln melts one metal, so a recipe needs a kiln per ingredient, and never fewer than
 * two. Every further full set of kilns runs one more craft at once, in the recipe's time: four kilns make twice the
 * two-metal alloy, three kilns unlock three-metal alloys. Craft time never depends on the kiln count.
 */
public class AlloyFurnaceBlockEntity extends MultiblockMachineBlockEntity {
    public static final int MIN_KILNS = 2;

    public AlloyFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ALLOY_FURNACE_BE.get(), MachineTypes.ALLOY_FURNACE, pos, state);
    }

    public static int kilnsNeeded(MachineRecipe recipe) {
        return Math.max(MIN_KILNS, recipe.ingredients().size());
    }

    @Override
    protected int maxBatch(MachineRecipe recipe) {
        return units() / kilnsNeeded(recipe);
    }
}
