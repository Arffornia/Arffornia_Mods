package fr.thegostsniperfr.arffornia.machine;

import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;

import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * Runs the {@code arffornia:machine} recipes of one machine: find a recipe the inputs satisfy, the machine's own
 * progression has unlocked and whose results fit the outputs, then draw energy tick by tick and commit. Inputs are
 * only taken at commit, so stopping or breaking the machine mid-craft never loses items.
 * <p>
 * The search runs again after the inventory changed, and every second while idle. Recipes with more ingredients come first,
 * even over a craft in progress: a player who fills the slots one by one passes through smaller recipes (iron alone is a
 * sheet). Among as many ingredients a craft in progress keeps its recipe, then those that give more win, so an optional
 * combo (spec 028: crucible steel with coke, a thermopile with constantan) comes before its base recipe.
 * A player may lock a {@link MachineType.RecipeSelection#LOCKABLE} machine on one recipe: it then waits for the parts of that
 * one, whatever smaller recipe the first parts to arrive would make.
 * <p>
 * A machine may run a batch of several crafts at once, in the recipe's time: inputs, results and energy scale with the
 * batch. The batch is the largest the inputs and outputs allow, up to the machine's limit for that recipe; a craft in
 * progress keeps its batch while it still fits, so items arriving mid-craft do not restart it.
 * <p>
 * Fluid results (spec 028) go into the machine's fluid output; a recipe that has some waits while the machine has none
 * ({@link MachineStatus#NO_FLUID_PORT}) or while it is full. Fluid ingredients (the Assembler's wood tar) must be in the
 * machine's fluid input when the recipe is chosen and are drained at commit, with the items; a machine without a fluid
 * input skips such recipes.
 */
public final class RecipeProcessor {
    /** An idle machine looks again this often, so a milestone completed meanwhile starts it without an inventory change. */
    private static final int RETRY_TICKS = 20;

    private final ResourceLocation machine;
    private final SlotLayout layout;
    private final boolean isLockable;
    private final ToIntFunction<MachineRecipe> maxBatch;
    @Nullable
    private ResourceLocation selected;
    @Nullable
    private RecipeHolder<MachineRecipe> current;
    @Nullable
    private ResourceLocation savedRecipeId;
    private boolean inventoryChanged = true;
    private int progress;
    private int maxProgress;
    private int batch = 1;
    private int foundBatch = 1;
    private MachineStatus status = MachineStatus.IDLE;
    private Fluid missingFluid = Fluids.EMPTY;
    @Nullable
    private IFluidHandler fluidInput;
    @Nullable
    private IFluidHandler fluidOutput;

    /** How a machine powers one tick of a craft: FE, fuel or rotation. */
    @FunctionalInterface
    public interface Power {
        /** Powers one tick of a craft of {@code batch} crafts at once, {@code fePerTick} on FE; false when nothing powers it. */
        boolean draw(int fePerTick, int batch);
    }

    /** {@code maxBatch} is how many crafts of a recipe this machine may run at once; 0 means it cannot run the recipe. */
    public RecipeProcessor(MachineType type, ToIntFunction<MachineRecipe> maxBatch) {
        this.machine = type.id();
        this.layout = type.layout();
        this.isLockable = type.selection() == MachineType.RecipeSelection.LOCKABLE;
        this.maxBatch = maxBatch;
    }

    /** Returns true when the selection changed; the craft in progress, if any, starts over. */
    public boolean select(@Nullable ResourceLocation recipeId) {
        if (Objects.equals(selected, recipeId)) {
            return false;
        }
        selected = recipeId;
        current = null;
        savedRecipeId = null;
        progress = 0;
        inventoryChanged = true;
        return true;
    }

    @Nullable
    public ResourceLocation selected() {
        return selected;
    }

    /** A refusal made while the machine was not reporting is reported again on the next try. */
    public void forgetLock() {
        if (status == MachineStatus.LOCKED) {
            status = MachineStatus.IDLE;
        }
    }

    public void onInventoryChanged() {
        inventoryChanged = true;
    }

    /** Stops where it is, keeping the craft's progress for when it may go on. */
    public void hold(MachineStatus why) {
        status = why;
    }

    /** Stops without losing anything; returns true when the saved state changed. */
    public boolean halt(MachineStatus why) {
        boolean changed = progress != 0;
        progress = 0;
        status = why;
        return changed;
    }

    /**
     * One server tick; returns true when the saved state changed. {@code reportsTriggers} false keeps this machine off
     * the trigger bus (a replayed tutorial machine). {@code fluidInput} and {@code fluidOutput} are null when the machine
     * has none.
     */
    public boolean tick(ServerLevel level, IItemHandlerModifiable items, Power power, @Nullable IFluidHandler fluidInput,
                        @Nullable IFluidHandler fluidOutput, long progressionId, boolean reportsTriggers) {
        this.fluidInput = fluidInput;
        this.fluidOutput = fluidOutput;
        MinecraftServer server = level.getServer();
        if (!Progressions.isServing(server, progressionId)) {
            return halt(MachineStatus.STOPPED);
        }
        if (inventoryChanged || (current == null && level.getGameTime() % RETRY_TICKS == 0)) {
            inventoryChanged = false;
            ResourceLocation previous = current != null ? current.id() : savedRecipeId;
            RecipeHolder<MachineRecipe> found = find(level, items, progressionId);
            if (found == null || !found.id().equals(previous) || foundBatch != batch) {
                progress = 0;
            }
            current = found;
            batch = found != null ? foundBatch : 1;
            if (found != null) {
                savedRecipeId = null;
            }
        }
        if (current == null) {
            return false;
        }
        MachineRecipe recipe = current.value();
        if (!Stages.isUnlocked(server, progressionId, recipe.stage())) {
            current = null;
            boolean newlyLocked = status != MachineStatus.LOCKED;
            boolean changed = halt(MachineStatus.LOCKED);
            if (newlyLocked && reportsTriggers) {
                // Once per refusal, not on every retry: a joke badge for meeting many locks (spec 024 access_denied).
                TriggerBus.fireForProgression(server, progressionId, TriggerEvent.of("recipe_locked", Map.of("machine", machine.toString())));
            }
            return changed;
        }
        maxProgress = recipe.time();
        if (!power.draw(MachineEnergyStorage.perTick(recipe.energy() * batch, maxProgress), batch)) {
            status = MachineStatus.NO_ENERGY;
            return false;
        }
        status = MachineStatus.RUNNING;
        progress++;
        if (progress >= maxProgress) {
            progress = 0;
            if (commit(items, recipe.times(batch)) && reportsTriggers) {
                TriggerBus.fireForProgression(server, progressionId,
                        TriggerEvent.of("machine_output", Map.of("machine", machine.toString())).withAmount(batch));
            }
        }
        return true;
    }

    @Nullable
    private RecipeHolder<MachineRecipe> find(ServerLevel level, IItemHandlerModifiable items, long progressionId) {
        List<ItemStack> inputs = inputs(items);
        if (inputs.stream().allMatch(ItemStack::isEmpty)) {
            status = MachineStatus.IDLE;
            return null;
        }
        List<RecipeHolder<MachineRecipe>> candidates = level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine))
                .filter(holder -> !isLockable || selected == null || holder.id().equals(selected))
                .sorted(Comparator.comparing((RecipeHolder<MachineRecipe> holder) -> -holder.value().ingredients().size())
                        .thenComparing(holder -> !(progress > 0 && isPreferred(holder)))
                        .thenComparing(MachineRecipe.SEARCH_ORDER))
                .toList();
        MachineStatus best = MachineStatus.IDLE;
        for (RecipeHolder<MachineRecipe> holder : candidates) {
            MachineRecipe recipe = holder.value();
            if ((!recipe.fluidIngredients().isEmpty() && fluidInput == null) || recipe.allocate(inputs).isEmpty()) {
                continue;
            }
            if (!fluidsPresent(recipe)) {
                if (best == MachineStatus.IDLE && Stages.isUnlocked(level.getServer(), progressionId, recipe.stage())) {
                    best = MachineStatus.NO_FLUID;
                    missingFluid = missingFluid(recipe);
                }
                continue;
            }
            if (!Stages.isUnlocked(level.getServer(), progressionId, recipe.stage())) {
                best = MachineStatus.LOCKED;
                continue;
            }
            int limit = maxBatch.applyAsInt(recipe);
            if (limit < 1) {
                best = best == MachineStatus.LOCKED ? best : MachineStatus.TOO_SMALL;
                continue;
            }
            if (!recipe.fluidResults().isEmpty() && fluidOutput == null) {
                best = best == MachineStatus.IDLE || best == MachineStatus.NO_FLUID || best == MachineStatus.OUTPUT_FULL ? MachineStatus.NO_FLUID_PORT : best;
                continue;
            }
            int fitting = largestBatch(items, inputs, recipe, limit, isPreferred(holder) && progress > 0 ? batch : 0);
            if (fitting == 0) {
                best = best == MachineStatus.IDLE || best == MachineStatus.NO_FLUID ? MachineStatus.OUTPUT_FULL : best;
                continue;
            }
            foundBatch = fitting;
            return holder;
        }
        status = best == MachineStatus.IDLE && holdsExtraItems(candidates, inputs) ? MachineStatus.EXTRA_ITEMS : best;
        return null;
    }

    /** Whether a locked machine holds something its recipe has no use for: it would keep a slot from a part for ever. */
    private boolean holdsExtraItems(List<RecipeHolder<MachineRecipe>> candidates, List<ItemStack> inputs) {
        return isLockable && selected != null && !candidates.isEmpty()
                && inputs.stream().anyMatch(stack -> !stack.isEmpty() && !candidates.getFirst().value().uses(stack));
    }

    /** The batch to run: {@code keep} first when it still fits, else the largest that fits; 0 when none does. */
    private int largestBatch(IItemHandlerModifiable items, List<ItemStack> inputs, MachineRecipe recipe, int limit, int keep) {
        if (keep >= 1 && keep <= limit && batchFits(items, inputs, recipe.times(keep))) {
            return keep;
        }
        for (int size = limit; size >= 1; size--) {
            if (batchFits(items, inputs, recipe.times(size))) {
                return size;
            }
        }
        return 0;
    }

    private boolean batchFits(IItemHandlerModifiable items, List<ItemStack> inputs, MachineRecipe scaled) {
        return scaled.allocate(inputs).isPresent() && fluidsPresent(scaled) && resultsFit(items, scaled);
    }

    private boolean fluidsPresent(MachineRecipe recipe) {
        return recipe.fluidIngredients().isEmpty() || fluidInput != null && missingIngredient(recipe) == null;
    }

    private Fluid missingFluid(MachineRecipe recipe) {
        SizedFluidIngredient missing = missingIngredient(recipe);
        FluidStack[] accepted = missing == null ? new FluidStack[0] : missing.getFluids();
        return accepted.length == 0 ? Fluids.EMPTY : accepted[0].getFluid();
    }

    /** The first fluid ingredient the fluid input lacks, or null; ingredients of the same fluid add up. */
    @Nullable
    private SizedFluidIngredient missingIngredient(MachineRecipe recipe) {
        int[] left = new int[fluidInput.getTanks()];
        for (int tank = 0; tank < left.length; tank++) {
            left[tank] = fluidInput.getFluidInTank(tank).getAmount();
        }
        for (SizedFluidIngredient ingredient : recipe.fluidIngredients()) {
            boolean found = false;
            for (int tank = 0; tank < left.length && !found; tank++) {
                FluidStack held = fluidInput.getFluidInTank(tank);
                if (!held.isEmpty() && left[tank] >= ingredient.amount() && ingredient.ingredient().test(held)) {
                    left[tank] -= ingredient.amount();
                    found = true;
                }
            }
            if (!found) {
                return ingredient;
            }
        }
        return null;
    }

    /** What to drain for {@code ingredient}: the matching fluid of the input at the ingredient's amount, or empty. */
    private FluidStack drainable(SizedFluidIngredient ingredient) {
        if (fluidInput == null) {
            return FluidStack.EMPTY;
        }
        for (int tank = 0; tank < fluidInput.getTanks(); tank++) {
            FluidStack held = fluidInput.getFluidInTank(tank);
            if (!held.isEmpty() && held.getAmount() >= ingredient.amount() && ingredient.ingredient().test(held)) {
                return held.copyWithAmount(ingredient.amount());
            }
        }
        return FluidStack.EMPTY;
    }

    private boolean isPreferred(RecipeHolder<MachineRecipe> holder) {
        ResourceLocation preferred = current != null ? current.id() : savedRecipeId;
        return holder.id().equals(preferred);
    }

    private List<ItemStack> inputs(IItemHandlerModifiable items) {
        List<ItemStack> stacks = new ArrayList<>(layout.inputs());
        for (int slot = 0; slot < layout.inputs(); slot++) {
            stacks.add(items.getStackInSlot(slot));
        }
        return stacks;
    }

    private boolean resultsFit(IItemHandlerModifiable items, MachineRecipe recipe) {
        if (recipe.results().size() > layout.outputs()) {
            return false;
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            int slot = layout.outputSlot(i);
            ItemStack result = recipe.results().get(i);
            if (!items.insertItem(slot, result.copy(), true).isEmpty()) {
                return false;
            }
        }
        return fluidsFit(recipe);
    }

    private boolean fluidsFit(MachineRecipe recipe) {
        if (recipe.fluidResults().isEmpty()) {
            return true;
        }
        if (fluidOutput == null) {
            return false;
        }
        for (FluidStack result : recipe.fluidResults()) {
            if (fluidOutput.fill(result.copy(), IFluidHandler.FluidAction.SIMULATE) < result.getAmount()) {
                return false;
            }
        }
        return true;
    }

    private boolean commit(IItemHandlerModifiable items, MachineRecipe recipe) {
        Optional<int[]> allocation = recipe.allocate(inputs(items));
        if (allocation.isEmpty() || !fluidsPresent(recipe) || !resultsFit(items, recipe)) {
            current = null;
            return false;
        }
        int[] taken = allocation.get();
        for (int slot = 0; slot < layout.inputs(); slot++) {
            if (taken[slot] > 0) {
                items.extractItem(slot, taken[slot], false);
            }
        }
        for (SizedFluidIngredient ingredient : recipe.fluidIngredients()) {
            fluidInput.drain(drainable(ingredient), IFluidHandler.FluidAction.EXECUTE);
        }
        for (int i = 0; i < recipe.results().size(); i++) {
            items.insertItem(layout.outputSlot(i), recipe.results().get(i).copy(), false);
        }
        if (fluidOutput != null) {
            recipe.fluidResults().forEach(result -> fluidOutput.fill(result.copy(), IFluidHandler.FluidAction.EXECUTE));
        }
        return true;
    }

    /** The recipe being made, or null when none is. */
    @Nullable
    public MachineRecipe recipe() {
        return current != null ? current.value() : null;
    }

    public int progress() {
        return progress;
    }

    public int maxProgress() {
        return maxProgress;
    }

    public MachineStatus status() {
        return status;
    }

    /** What {@link MachineStatus#NO_FLUID} waits for; the empty fluid under any other status. */
    public Fluid missingFluid() {
        return status == MachineStatus.NO_FLUID ? missingFluid : Fluids.EMPTY;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("progress", progress);
        tag.putInt("maxProgress", maxProgress);
        tag.putInt("batch", batch);
        ResourceLocation recipeId = current != null ? current.id() : savedRecipeId;
        if (recipeId != null) {
            tag.putString("recipe", recipeId.toString());
        }
        if (selected != null) {
            tag.putString("selected", selected.toString());
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        progress = Math.max(0, tag.getInt("progress"));
        maxProgress = Math.max(0, tag.getInt("maxProgress"));
        batch = Math.max(1, tag.getInt("batch"));
        savedRecipeId = tag.contains("recipe") ? ResourceLocation.tryParse(tag.getString("recipe")) : null;
        selected = tag.contains("selected") ? ResourceLocation.tryParse(tag.getString("selected")) : null;
        current = null;
        inventoryChanged = true;
    }
}
