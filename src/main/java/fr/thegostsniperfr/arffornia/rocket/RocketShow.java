package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * One flight: its size, the level the site had when the lever was pulled, and that world tick, which may still be to
 * come while the crane loads. {@code holding} stops the clock at {@code held}, for tests and pictures.
 */
public record RocketShow(Size size, int level, long leverTick, boolean holding, float held) {
    /** Serialised names of {@link RocketMotion.Grade}, from the smallest to the biggest. */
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
            Size.CODEC.fieldOf("size").forGetter(RocketShow::size),
            Codec.intRange(0, RocketSite.LAST_LEVEL).fieldOf("level").forGetter(RocketShow::level),
            Codec.LONG.fieldOf("lever_tick").forGetter(RocketShow::leverTick),
            Codec.BOOL.optionalFieldOf("holding", false).forGetter(RocketShow::holding),
            Codec.FLOAT.optionalFieldOf("held", 0F).forGetter(RocketShow::held)
    ).apply(instance, RocketShow::new));

    public static RocketShow at(Size size, int level, long leverTick) {
        return new RocketShow(size, level, leverTick, false, 0);
    }

    public static RocketShow held(Size size, int level, double seconds) {
        return new RocketShow(size, level, 0, true, (float) seconds);
    }

    public RocketMotion.Timing timing() {
        return size.grade().at(level);
    }

    /** Seconds since the lever at a world tick, negative while the crane loads. */
    public double seconds(double tick) {
        return holding ? held : (tick - leverTick) / 20;
    }

    public boolean isOver(double tick) {
        return seconds(tick) >= timing().end;
    }

    public long endTick() {
        return leverTick + Math.round(timing().end * 20);
    }

    /** When the tower has set the rocket down on its pad again. */
    public long seatedTick() {
        return leverTick + (long) Math.ceil(timing().seated() * 20);
    }

    public RocketShow jump(double seconds, long tick) {
        return holding ? held(size, level, seconds) : at(size, level, tick - Math.round(seconds * 20));
    }

    public RocketShow hold(long tick) {
        return held(size, level, seconds(tick));
    }

    public RocketShow resume(long tick) {
        return at(size, level, tick - Math.round(held * 20.0));
    }
}
