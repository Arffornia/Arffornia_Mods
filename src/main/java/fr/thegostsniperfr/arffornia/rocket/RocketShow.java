package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * All the server knows of a flight: where the tower stands (the middle of its foot), which flight, and the world tick
 * the lever was pulled. {@code held} stops the clock at a moment, for tests and pictures.
 */
public record RocketShow(BlockPos base, Size size, long leverTick, float fill, boolean holding, float held) {
    /** Serialised names of {@link RocketMotion.Grade}. */
    public enum Size implements StringRepresentable {
        ORDINARY, GOAL, STAGE;

        public static final Codec<Size> CODEC = StringRepresentable.fromEnum(Size::values);

        public RocketMotion.Grade grade() {
            return RocketMotion.Grade.valueOf(name());
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final Codec<RocketShow> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("base").forGetter(RocketShow::base),
            Size.CODEC.fieldOf("size").forGetter(RocketShow::size),
            Codec.LONG.fieldOf("lever_tick").forGetter(RocketShow::leverTick),
            Codec.FLOAT.fieldOf("fill").forGetter(RocketShow::fill),
            Codec.BOOL.fieldOf("holding").forGetter(RocketShow::holding),
            Codec.FLOAT.fieldOf("held").forGetter(RocketShow::held)
    ).apply(instance, RocketShow::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, RocketShow> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RocketShow::base,
            ByteBufCodecs.VAR_INT.map(i -> Size.values()[Math.floorMod(i, Size.values().length)], Size::ordinal), RocketShow::size,
            ByteBufCodecs.VAR_LONG, RocketShow::leverTick,
            ByteBufCodecs.FLOAT, RocketShow::fill,
            ByteBufCodecs.BOOL, RocketShow::holding,
            ByteBufCodecs.FLOAT, RocketShow::held,
            RocketShow::new);

    /** Loaded and waiting for the lever. */
    public static RocketShow placed(BlockPos base) {
        return new RocketShow(base, Size.GOAL, 0, 0, true, -0.001F);
    }

    /** Seconds since the lever at a world tick; negative while the crane loads. */
    public double seconds(double tick) {
        return holding ? held : (tick - leverTick) / 20;
    }

    public RocketShow launch(Size flight, long tick) {
        return new RocketShow(base, flight, tick, fill, false, 0);
    }

    public RocketShow jump(double seconds, long tick) {
        return holding ? new RocketShow(base, size, leverTick, fill, true, (float) seconds)
                : new RocketShow(base, size, tick - Math.round(seconds * 20), fill, false, 0);
    }

    public RocketShow hold(long tick) {
        return new RocketShow(base, size, leverTick, fill, true, (float) seconds(tick));
    }

    public RocketShow resume(long tick) {
        return new RocketShow(base, size, tick - Math.round(held * 20.0), fill, false, 0);
    }
}
