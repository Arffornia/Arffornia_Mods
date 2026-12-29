package fr.thegostsniperfr.arffornia.machine.assembler;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.TankView;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The formed Assembler (spec 028): up to four item inputs and one fluid joined into one part, one craft at a time. Its
 * tank fills through the fluid input port; recipes drain it when a craft completes. Clients know the items of the craft and
 * of the output, which its renderer lays on the line.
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

    private List<ItemStack> shownInputs = List.of();
    private ItemStack shownResult = ItemStack.EMPTY;
    private ItemStack shownOutput = ItemStack.EMPTY;
    @Nullable
    private MachineRecipe shownRecipe;
    private boolean itemsChanged = true;

    public AssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ASSEMBLER_BE.get(), MachineTypes.ASSEMBLER, pos, state);
    }

    /** Only fluids an Assembler recipe uses get in: the tank cannot be drained, so a stray fluid would block it. */
    private boolean isRecipeFluid(FluidStack stack) {
        return level == null || FluidStack.isSameFluidSameComponents(stack, fluidInput.getFluid()) || level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .map(RecipeHolder::value)
                .filter(recipe -> recipe.machine().equals(MachineTypes.ASSEMBLER.id()))
                .flatMap(recipe -> recipe.fluidIngredients().stream())
                .anyMatch(ingredient -> ingredient.ingredient().test(stack));
    }

    @Override
    public FluidTank fluidInput() {
        return fluidInput;
    }

    /** 2 is the five blocks long line; the one before was three blocks wide under iron bars. */
    @Override
    protected int layoutVersion() {
        return 2;
    }

    @Override
    protected boolean hasBlockedClips() {
        return false;
    }

    @Override
    protected boolean loopIsOneCraft() {
        return true;
    }

    @Override
    protected void onItemsChanged() {
        itemsChanged = true;
    }

    /** Up to two different items of the last craft, one of each, as the parts that go down the line; empty before the first one. */
    public List<ItemStack> shownInputs() {
        return shownInputs;
    }

    public ItemStack shownResult() {
        return shownResult;
    }

    /** What waits in the output slot. */
    public ItemStack shownOutput() {
        return shownOutput;
    }

    @Override
    public void serverTick(ServerLevel level) {
        super.serverTick(level);
        MachineRecipe recipe = recipe();
        if (recipe == shownRecipe && !itemsChanged) {
            return;
        }
        shownRecipe = recipe;
        itemsChanged = false;
        List<ItemStack> inputs = recipe != null ? itemsOf(recipe) : List.of();
        // the last parts are still on the line when the craft is over
        ItemStack result = recipe != null ? recipe.mainResult().copyWithCount(1) : shownResult;
        ItemStack output = items().getStackInSlot(type().layout().outputSlot(0)).copyWithCount(1);
        if (inputs.isEmpty()) {
            inputs = shownInputs;
        }
        if (!ItemStack.listMatches(inputs, shownInputs) || !ItemStack.matches(result, shownResult) || !ItemStack.matches(output, shownOutput)) {
            shownInputs = inputs;
            shownResult = result;
            shownOutput = output;
            sendState();
        }
    }

    private List<ItemStack> itemsOf(MachineRecipe recipe) {
        List<ItemStack> slots = IntStream.range(0, type().layout().inputs()).mapToObj(items()::getStackInSlot).toList();
        int[] taken = recipe.allocate(slots).orElse(new int[0]);
        List<ItemStack> used = new ArrayList<>();
        for (int slot = 0; slot < taken.length && used.size() < 2; slot++) {
            ItemStack stack = slots.get(slot);
            if (taken[slot] > 0 && used.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(other, stack))) {
                used.add(stack.copyWithCount(1));
            }
        }
        return List.copyOf(used);
    }

    @Override
    protected void writeState(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeState(tag, registries);
        ListTag inputs = new ListTag();
        shownInputs.forEach(stack -> inputs.add(stack.saveOptional(registries)));
        tag.put("shownInputs", inputs);
        tag.put("shownResult", shownResult.saveOptional(registries));
        tag.put("shownOutput", shownOutput.saveOptional(registries));
    }

    @Override
    protected void readState(CompoundTag tag, HolderLookup.Provider registries) {
        super.readState(tag, registries);
        shownInputs = tag.getList("shownInputs", Tag.TAG_COMPOUND).stream().map(entry -> ItemStack.parseOptional(registries, (CompoundTag) entry)).toList();
        shownResult = ItemStack.parseOptional(registries, tag.getCompound("shownResult"));
        shownOutput = ItemStack.parseOptional(registries, tag.getCompound("shownOutput"));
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
