package fr.thegostsniperfr.arffornia.station;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A player's station flags, saved in their player file: the first-join kit was given, the station's no-build rule was
 * told, they have left the station once.
 */
public record StationState(boolean kitGiven, boolean protectionTold, boolean leftOnce) {
    public static final StationState EMPTY = new StationState(false, false, false);
    public static final Codec<StationState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("kit_given", false).forGetter(StationState::kitGiven),
            Codec.BOOL.optionalFieldOf("protection_told", false).forGetter(StationState::protectionTold),
            Codec.BOOL.optionalFieldOf("left_once", false).forGetter(StationState::leftOnce)
    ).apply(instance, StationState::new));

    public StationState withKitGiven() {
        return new StationState(true, protectionTold, leftOnce);
    }

    public StationState withProtectionTold() {
        return new StationState(kitGiven, true, leftOnce);
    }

    public StationState withLeftOnce() {
        return new StationState(kitGiven, protectionTold, true);
    }
}
