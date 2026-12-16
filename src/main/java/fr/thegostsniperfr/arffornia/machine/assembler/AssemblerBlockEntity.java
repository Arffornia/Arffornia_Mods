package fr.thegostsniperfr.arffornia.machine.assembler;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.TankView;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

/**
 * The formed Assembler (spec 028): up to four item inputs and one fluid joined into one part, one craft at a time. Its
 * tank fills through the fluid input port; recipes drain it when a craft completes.
 */
public class AssemblerBlockEntity extends MultiblockMachineBlockEntity {
    public static final int FLUID_CAPACITY = 4_000;

    private final FluidTank fluidInput = new FluidTank(FLUID_CAPACITY, this::isRecipeFluid) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler fluidInputPort = new TankView(fluidInput, true);

    public AssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ASSEMBLER_BE.get(), MachineTypes.ASSEMBLER, pos, state);
    }

    /** Only fluids an Assembler recipe uses get in: the tank cannot be drained, so a stray fluid would block it. */
    private boolean isRecipeFluid(FluidStack stack) {
        return level == null || level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .map(RecipeHolder::value)
                .filter(recipe -> recipe.machine().equals(MachineTypes.ASSEMBLER.id()))
                .flatMap(recipe -> recipe.fluidIngredients().stream())
                .anyMatch(ingredient -> ingredient.ingredient().test(stack));
    }

    @Override
    public FluidTank fluidInput() {
        return fluidInput;
    }

    @Nullable
    @Override
    public IFluidHandler fluidView(SideMode mode) {
        return mode.allowsInsert() ? fluidInputPort : super.fluidView(mode);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("fluidInput", fluidInput.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fluidInput.readFromNBT(registries, tag.getCompound("fluidInput"));
    }
}
