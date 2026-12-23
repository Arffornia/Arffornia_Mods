package fr.thegostsniperfr.arffornia.gift;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the {@link MilestoneGift} files. One whose {@code neoforge:conditions} fail (its mod is not in the pack) is left
 * out; a broken one is logged and skipped.
 */
public final class MilestoneGiftLoader extends SimpleJsonResourceReloadListener {
    private static final Codec<Optional<MilestoneGift.Json>> CODEC = ConditionalOps.createConditionalCodec(MilestoneGift.Json.CODEC);

    public MilestoneGiftLoader() {
        super(new Gson(), "arffornia/milestone_gift");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        MilestoneGifts.setGifts(parse(files, makeConditionalOps()));
        Arffornia.LOGGER.info("Loaded {} milestone gifts", MilestoneGifts.gifts().size());
    }

    public static Map<ResourceLocation, MilestoneGift> parse(Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops) {
        Map<ResourceLocation, MilestoneGift> gifts = new HashMap<>();
        files.forEach((id, json) -> CODEC.parse(ops, json)
                .ifError(error -> Arffornia.LOGGER.error("Skipping milestone gift {}: {}", id, error.message()))
                .ifSuccess(parsed -> parsed.ifPresentOrElse(gift -> gifts.put(id, gift.withId(id)),
                        () -> Arffornia.LOGGER.info("Milestone gift {} is off: its conditions are not met", id))));
        return gifts;
    }
}
