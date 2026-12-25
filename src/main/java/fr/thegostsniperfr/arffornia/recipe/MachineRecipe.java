package fr.thegostsniperfr.arffornia.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A recipe processed by an Arffornia machine, loaded from {@code type: arffornia:machine} data files.
 *
 * @param machine     the machine that runs it, e.g. {@code arffornia:smelter}
 * @param stage       the progression stage key that unlocks it; empty means always available
 * @param ingredients      inputs, each with a count that may be spread over several slots
 * @param fluidIngredients fluid inputs, {@code {"fluid" or "tag", "amount"}}
 * @param results          outputs, the first one is the main result
 * @param fluidResults     fluid outputs, {@code {"fluid", "amount"}}, filled into the machine's fluid output
 * @param energy           total FE for one craft
 * @param time             ticks for one craft
 */
public record MachineRecipe(ResourceLocation machine, Optional<String> stage, List<SizedIngredient> ingredients,
                            List<SizedFluidIngredient> fluidIngredients, List<ItemStack> results, List<FluidStack> fluidResults,
                            int energy, int time) implements Recipe<MachineRecipeInput> {

    public static final int DEFAULT_TIME = 200;

    /** Which recipe a machine runs when its inputs suit several: more ingredients first, then more made. Screens use it to name that recipe. */
    public static final Comparator<RecipeHolder<MachineRecipe>> SEARCH_ORDER = Comparator
            .comparing((RecipeHolder<MachineRecipe> holder) -> -holder.value().ingredients().size())
            .thenComparing(holder -> -holder.value().mainResult().getCount())
            .thenComparing(holder -> holder.id().toString());
    private static final int MAX_FLUIDS = 8;

    /** Spec 028 writes a fluid result as {@code {"fluid", "amount"}}, the way a fluid ingredient names its fluid. */
    private static final Codec<FluidStack> FLUID_RESULT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FluidStack.FLUID_NON_EMPTY_CODEC.fieldOf("fluid").forGetter(FluidStack::getFluidHolder),
            ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(FluidStack::getAmount)
    ).apply(instance, FluidStack::new));

    public static final MapCodec<MachineRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("machine").forGetter(MachineRecipe::machine),
            ExtraCodecs.NON_EMPTY_STRING.optionalFieldOf("stage").forGetter(MachineRecipe::stage),
            ExtraCodecs.nonEmptyList(SizedIngredient.NESTED_CODEC.listOf()).fieldOf("ingredients").forGetter(MachineRecipe::ingredients),
            SizedFluidIngredient.FLAT_CODEC.listOf(0, MAX_FLUIDS).optionalFieldOf("fluid_ingredients", List.of()).forGetter(MachineRecipe::fluidIngredients),
            ExtraCodecs.nonEmptyList(ItemStack.STRICT_CODEC.listOf()).fieldOf("results").forGetter(MachineRecipe::results),
            FLUID_RESULT_CODEC.listOf(0, MAX_FLUIDS).optionalFieldOf("fluid_results", List.of()).forGetter(MachineRecipe::fluidResults),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("energy", 0).forGetter(MachineRecipe::energy),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("time", DEFAULT_TIME).forGetter(MachineRecipe::time)
    ).apply(instance, MachineRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<String>> STAGE_STREAM_CODEC = ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<SizedIngredient>> INGREDIENTS_STREAM_CODEC =
            SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<SizedFluidIngredient>> FLUID_INGREDIENTS_STREAM_CODEC =
            SizedFluidIngredient.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_FLUIDS));
    private static final StreamCodec<RegistryFriendlyByteBuf, List<FluidStack>> FLUID_RESULTS_STREAM_CODEC =
            FluidStack.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_FLUIDS));

    public static final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> STREAM_CODEC = StreamCodec.of(
            (buf, recipe) -> {
                ResourceLocation.STREAM_CODEC.encode(buf, recipe.machine());
                STAGE_STREAM_CODEC.encode(buf, recipe.stage());
                INGREDIENTS_STREAM_CODEC.encode(buf, recipe.ingredients());
                FLUID_INGREDIENTS_STREAM_CODEC.encode(buf, recipe.fluidIngredients());
                ItemStack.LIST_STREAM_CODEC.encode(buf, recipe.results());
                FLUID_RESULTS_STREAM_CODEC.encode(buf, recipe.fluidResults());
                ByteBufCodecs.VAR_INT.encode(buf, recipe.energy());
                ByteBufCodecs.VAR_INT.encode(buf, recipe.time());
            },
            buf -> new MachineRecipe(ResourceLocation.STREAM_CODEC.decode(buf), STAGE_STREAM_CODEC.decode(buf),
                    INGREDIENTS_STREAM_CODEC.decode(buf), FLUID_INGREDIENTS_STREAM_CODEC.decode(buf),
                    ItemStack.LIST_STREAM_CODEC.decode(buf), FLUID_RESULTS_STREAM_CODEC.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    public MachineRecipe {
        ingredients = List.copyOf(ingredients);
        fluidIngredients = List.copyOf(fluidIngredients);
        results = results.stream().map(ItemStack::copy).toList();
        fluidResults = fluidResults.stream().map(FluidStack::copy).toList();
    }

    /** A recipe with items only. */
    public MachineRecipe(ResourceLocation machine, Optional<String> stage, List<SizedIngredient> ingredients,
                         List<ItemStack> results, int energy, int time) {
        this(machine, stage, ingredients, List.of(), results, List.of(), energy, time);
    }

    /** The recipes of {@code machine} in an order the server and its clients share, so a menu can name one by its place. */
    public static List<RecipeHolder<MachineRecipe>> allOf(RecipeManager recipes, ResourceLocation machine) {
        return recipes.getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(machine))
                .sorted(Comparator.comparing(RecipeHolder::id))
                .toList();
    }

    public boolean uses(ItemStack stack) {
        return ingredients.stream().anyMatch(ingredient -> ingredient.ingredient().test(stack));
    }

    /**
     * Whether {@code stack} may go in {@code slot} without keeping a part of this recipe out: it is one of the parts, and
     * the other slots do not hold enough of it yet.
     */
    public boolean hasRoomFor(ItemStack stack, int slot, List<ItemStack> slots) {
        return ingredients.stream().filter(ingredient -> ingredient.ingredient().test(stack)).anyMatch(ingredient -> {
            int elsewhere = 0;
            for (int other = 0; other < slots.size(); other++) {
                elsewhere += other != slot && ingredient.ingredient().test(slots.get(other)) ? slots.get(other).getCount() : 0;
            }
            return elsewhere < ingredient.count();
        });
    }

    /** This recipe run {@code batch} times at once: every count and the energy multiplied, the time unchanged. */
    public MachineRecipe times(int batch) {
        if (batch == 1) {
            return this;
        }
        return new MachineRecipe(machine, stage,
                ingredients.stream().map(ingredient -> new SizedIngredient(ingredient.ingredient(), ingredient.count() * batch)).toList(),
                fluidIngredients.stream().map(fluid -> new SizedFluidIngredient(fluid.ingredient(), fluid.amount() * batch)).toList(),
                results.stream().map(result -> result.copyWithCount(result.getCount() * batch)).toList(),
                fluidResults.stream().map(fluid -> fluid.copyWithAmount(fluid.getAmount() * batch)).toList(),
                energy * batch, time);
    }

    /**
     * How many items to take from each slot to satisfy every ingredient, or empty when the slots fall short.
     * A slot's items are never counted twice. Ingredients matching the fewest slots are served first, so a tag
     * ingredient does not eat the items a specific ingredient needs.
     */
    public Optional<int[]> allocate(List<ItemStack> slots) {
        int[] available = new int[slots.size()];
        for (int i = 0; i < available.length; i++) {
            available[i] = slots.get(i).getCount();
        }
        List<SizedIngredient> mostSpecificFirst = ingredients.stream()
                .sorted(Comparator.comparingLong(ingredient -> slots.stream()
                        .filter(stack -> !stack.isEmpty() && ingredient.ingredient().test(stack)).count()))
                .toList();
        int[] taken = new int[slots.size()];
        for (SizedIngredient ingredient : mostSpecificFirst) {
            int needed = ingredient.count();
            for (int slot = 0; slot < available.length && needed > 0; slot++) {
                ItemStack stack = slots.get(slot);
                if (available[slot] == 0 || stack.isEmpty() || !ingredient.ingredient().test(stack)) {
                    continue;
                }
                int take = Math.min(needed, available[slot]);
                available[slot] -= take;
                taken[slot] += take;
                needed -= take;
            }
            if (needed > 0) {
                return Optional.empty();
            }
        }
        return Optional.of(taken);
    }


    public ItemStack mainResult() {
        return results.getFirst();
    }

    @Override
    public boolean matches(MachineRecipeInput input, Level level) {
        return allocate(input.items()).isPresent();
    }

    @Override
    public ItemStack assemble(MachineRecipeInput input, HolderLookup.Provider registries) {
        return mainResult().copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return mainResult();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        ingredients.forEach(sized -> list.add(sized.ingredient()));
        return list;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.MACHINE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.MACHINE_TYPE.get();
    }

    public static final class Serializer implements RecipeSerializer<MachineRecipe> {
        @Override
        public MapCodec<MachineRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
