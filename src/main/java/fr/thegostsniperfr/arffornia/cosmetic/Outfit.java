package fr.thegostsniperfr.arffornia.cosmetic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * What a player wears, by website key ({@code arffornia:hat/hard_hat}), which is also the path of its model under
 * {@code geo/cosmetic/}. Only cosmetics this mod has a model for are kept, whatever the website or the network says.
 */
public record Outfit(Optional<ResourceLocation> hat, Optional<ResourceLocation> pet) {
    public static final String HAT = "hat", PET = "pet";
    public static final ResourceLocation HARD_HAT = key("hat/hard_hat");
    public static final ResourceLocation ROBOT_FOX = key("pet/robot_fox");
    public static final List<ResourceLocation> MODELLED = List.of(HARD_HAT, ROBOT_FOX);
    public static final Outfit NONE = new Outfit(Optional.empty(), Optional.empty());

    public static final Codec<Outfit> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf(HAT).forGetter(Outfit::hat),
            ResourceLocation.CODEC.optionalFieldOf(PET).forGetter(Outfit::pet)
    ).apply(instance, Outfit::new));

    public static final StreamCodec<ByteBuf, Outfit> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), Outfit::hat,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), Outfit::pet,
            Outfit::new);

    public Outfit {
        hat = hat.filter(key -> fits(key, HAT));
        pet = pet.filter(key -> fits(key, PET));
    }

    private static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, path);
    }

    private static boolean fits(ResourceLocation key, String slot) {
        return MODELLED.contains(key) && slotOf(key).equals(slot);
    }

    public static String slotOf(ResourceLocation key) {
        return key.getPath().substring(0, Math.max(0, key.getPath().indexOf('/')));
    }

    public Outfit with(ResourceLocation key) {
        return slotOf(key).equals(HAT) ? new Outfit(Optional.of(key), pet) : new Outfit(hat, Optional.of(key));
    }

    /** From {@code GET /players/{uuid}/cosmetics}; empty when the answer does not say what is equipped. What is owned is never read. */
    public static Optional<Outfit> parse(@Nullable JsonObject answer) {
        if (answer == null || !answer.has("equipped") || !answer.get("equipped").isJsonObject()) {
            return Optional.empty();
        }
        JsonObject equipped = answer.getAsJsonObject("equipped");
        return Optional.of(new Outfit(read(equipped.get(HAT)), read(equipped.get(PET))));
    }

    private static Optional<ResourceLocation> read(@Nullable JsonElement key) {
        return key == null || !key.isJsonPrimitive() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(key.getAsString()));
    }
}
