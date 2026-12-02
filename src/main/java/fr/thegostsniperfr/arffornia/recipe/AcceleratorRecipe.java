package fr.thegostsniperfr.arffornia.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.List;
import java.util.Optional;

/**
 * A Particle Accelerator recipe (spec 022), {@code type: arffornia:accelerator}. One collision at one detector takes
 * the ingredients and the fluid once and gives the results once.
 *
 * @param stage       the progression stage key that unlocks it; empty means always available
 * @param ingredients beam material, taken from the Injector at each collision
 * @param fluid       beam medium, taken from the Injector's tank at each collision
 * @param detector    the detector block that turns collisions into these results, e.g. {@code arffornia:spectrometer}
 * @param energy      the beam energy the ring must reach before collisions start
 * @param focus       the focus pylons the ring needs
 * @param results     what one collision gives, into the detector's output
 */
public record AcceleratorRecipe(Optional<String> stage, List<SizedIngredient> ingredients, Optional<SizedFluidIngredient> fluid,
                                ResourceLocation detector, int energy, int focus, List<ItemStack> results)
        implements Recipe<MachineRecipeInput> {

    public static final MapCodec<AcceleratorRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ExtraCodecs.NON_EMPTY_STRING.optionalFieldOf("stage").forGetter(AcceleratorRecipe::stage),
            ExtraCodecs.nonEmptyList(SizedIngredient.NESTED_CODEC.listOf()).fieldOf("ingredients").forGetter(AcceleratorRecipe::ingredients),
            SizedFluidIngredient.NESTED_CODEC.optionalFieldOf("fluid").forGetter(AcceleratorRecipe::fluid),
            ResourceLocation.CODEC.fieldOf("detector").forGetter(AcceleratorRecipe::detector),
            ExtraCodecs.POSITIVE_INT.fieldOf("energy").forGetter(AcceleratorRecipe::energy),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("focus", 0).forGetter(AcceleratorRecipe::focus),
            ExtraCodecs.nonEmptyList(ItemStack.STRICT_CODEC.listOf()).fieldOf("results").forGetter(AcceleratorRecipe::results)
    ).apply(instance, AcceleratorRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, List<SizedIngredient>> INGREDIENTS = SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<SizedFluidIngredient>> FLUID = ByteBufCodecs.optional(SizedFluidIngredient.STREAM_CODEC);
    private static final StreamCodec<io.netty.buffer.ByteBuf, Optional<String>> STAGE = ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8);

    public static final StreamCodec<RegistryFriendlyByteBuf, AcceleratorRecipe> STREAM_CODEC = StreamCodec.of(
            (buf, recipe) -> {
                STAGE.encode(buf, recipe.stage);
                INGREDIENTS.encode(buf, recipe.ingredients);
                FLUID.encode(buf, recipe.fluid);
                ResourceLocation.STREAM_CODEC.encode(buf, recipe.detector);
                buf.writeVarInt(recipe.energy);
                buf.writeVarInt(recipe.focus);
                ItemStack.LIST_STREAM_CODEC.encode(buf, recipe.results);
            },
            buf -> new AcceleratorRecipe(STAGE.decode(buf), INGREDIENTS.decode(buf), FLUID.decode(buf), ResourceLocation.STREAM_CODEC.decode(buf),
                    buf.readVarInt(), buf.readVarInt(), ItemStack.LIST_STREAM_CODEC.decode(buf)));

    public AcceleratorRecipe {
        ingredients = List.copyOf(ingredients);
        results = results.stream().map(ItemStack::copy).toList();
    }

    /** The beam material check, through the same allocation as machine recipes. */
    public Optional<int[]> allocate(List<ItemStack> slots) {
        return new MachineRecipe(detector, stage, ingredients, results, 0, 1).allocate(slots);
    }

    @Override
    public boolean matches(MachineRecipeInput input, Level level) {
        return allocate(input.items()).isPresent();
    }

    @Override
    public ItemStack assemble(MachineRecipeInput input, HolderLookup.Provider registries) {
        return results.getFirst().copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return results.getFirst();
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
        return ModRecipes.ACCELERATOR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.ACCELERATOR_TYPE.get();
    }

    public static final class Serializer implements RecipeSerializer<AcceleratorRecipe> {
        @Override
        public MapCodec<AcceleratorRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AcceleratorRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
