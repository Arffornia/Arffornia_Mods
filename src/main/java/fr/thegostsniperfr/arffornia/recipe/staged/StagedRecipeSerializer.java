package fr.thegostsniperfr.arffornia.recipe.staged;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.HashMap;
import java.util.Map;

public final class StagedRecipeSerializer implements RecipeSerializer<StagedCraftingRecipe> {
    private static final Codec<String> GATE = Codec.STRING.validate(gate -> Stages.requirement(gate).isPresent()
            ? DataResult.success(gate) : DataResult.error(() -> "Unknown gate " + gate + ": expected arffornia:milestone/<key>, arffornia:stage/<n> or arffornia:tutorial/<name>"));
    private static final Codec<CraftingRecipe> INNER = Recipe.CODEC.comapFlatMap(recipe -> recipe instanceof CraftingRecipe crafting && !(recipe instanceof StagedCraftingRecipe)
            ? DataResult.success(crafting) : DataResult.error(() -> "A staged recipe wraps one crafting recipe that is not staged itself, got " + recipe.getType()), inner -> inner);

    public static final MapCodec<StagedCraftingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            GATE.fieldOf("gate").forGetter(StagedCraftingRecipe::gate),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("title", Map.of()).forGetter(StagedCraftingRecipe::title),
            INNER.fieldOf("recipe").forGetter(StagedCraftingRecipe::inner)
    ).apply(instance, StagedCraftingRecipe::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, StagedCraftingRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, StagedCraftingRecipe::gate,
            ByteBufCodecs.<RegistryFriendlyByteBuf, String, String, Map<String, String>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8),
            StagedCraftingRecipe::title,
            Recipe.STREAM_CODEC.map(recipe -> (CraftingRecipe) recipe, inner -> inner), StagedCraftingRecipe::inner,
            StagedCraftingRecipe::of);

    @Override
    public MapCodec<StagedCraftingRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, StagedCraftingRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
