package fr.thegostsniperfr.arffornia.gift;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * Items a team receives once when it completes {@code milestone}, read from
 * {@code data/<ns>/arffornia/milestone_gift/<path>.json}. {@code text} says what they are for, in English and in French.
 */
public record MilestoneGift(ResourceLocation id, String milestone, List<ItemStack> items, Map<String, String> text) {

    record Json(String milestone, List<ItemStack> items, Map<String, String> text) {
        private static final Codec<Map<String, String>> TEXT_CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING).validate(text ->
                text.getOrDefault("en", "").isBlank() || text.getOrDefault("fr", "").isBlank()
                        ? DataResult.error(() -> "text needs both \"en\" and \"fr\"") : DataResult.success(text));

        static final Codec<Json> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("milestone").forGetter(Json::milestone),
                ExtraCodecs.nonEmptyList(ItemStack.STRICT_CODEC.listOf()).fieldOf("items").forGetter(Json::items),
                TEXT_CODEC.fieldOf("text").forGetter(Json::text)
        ).apply(instance, Json::new));

        MilestoneGift withId(ResourceLocation id) {
            return new MilestoneGift(id, milestone, List.copyOf(items), Map.copyOf(text));
        }
    }
}
