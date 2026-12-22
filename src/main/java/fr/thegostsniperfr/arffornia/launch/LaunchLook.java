package fr.thegostsniperfr.arffornia.launch;

import com.mojang.serialization.Codec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

import java.util.Locale;

/** How a launch is drawn in the sky. */
public enum LaunchLook implements StringRepresentable {
    /** A solid capsule climbing on a column of vapour. No light. */
    CAPSULE,
    /** A cable let down from orbit that lifts a train of containers. No light. */
    CABLE,
    /** A thin line of fire that drops its boosters. */
    STREAK;

    public static final Codec<LaunchLook> CODEC = StringRepresentable.fromEnum(LaunchLook::values);
    public static final StreamCodec<FriendlyByteBuf, LaunchLook> STREAM_CODEC = NeoForgeStreamCodecs.enumCodec(LaunchLook.class);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
