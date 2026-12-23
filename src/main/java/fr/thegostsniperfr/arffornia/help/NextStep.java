package fr.thegostsniperfr.arffornia.help;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** One thing a player can do now: what, why, and where "Show me" leads ({@code arg} depends on {@link Show}). */
public record NextStep(ItemStack icon, Component title, Component why, Show show, String arg) {
    public enum Show {
        /** An item's recipe. */
        RECIPE,
        /** A page of the guide. */
        GUIDE,
        /** The team's goals; {@code arg} is a milestone key, or empty. */
        GOALS,
        TUTORIAL,
        PATHS,
        /** A block of the player's dimension, {@code x,y,z}. */
        PLACE,
        /** The world itself: the tracker already says what to do. */
        WORLD;

        static final StreamCodec<ByteBuf, Show> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Show::ordinal);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, NextStep> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, NextStep::icon,
            ComponentSerialization.STREAM_CODEC, NextStep::title,
            ComponentSerialization.STREAM_CODEC, NextStep::why,
            Show.STREAM_CODEC, NextStep::show,
            ByteBufCodecs.STRING_UTF8, NextStep::arg,
            NextStep::new);
}
