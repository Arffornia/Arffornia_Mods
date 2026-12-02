package fr.thegostsniperfr.arffornia.trigger;

import net.minecraft.core.BlockPos;

import java.util.Map;
import java.util.Optional;

/**
 * Something a player did, published on the {@link TriggerBus} (spec 023 and 024 triggers). {@code args} are the event's
 * fields (ids as strings, numbers, booleans); {@code amount} is what a {@code count: true} counter adds;
 * {@code position} identifies a block for {@code distinct_positions} counters.
 */
public record TriggerEvent(String trigger, Map<String, Object> args, long amount, Optional<String> position) {
    public static TriggerEvent of(String trigger, Map<String, Object> args) {
        return new TriggerEvent(trigger, Map.copyOf(args), 1, Optional.empty());
    }

    public static TriggerEvent of(String trigger) {
        return of(trigger, Map.of());
    }

    public TriggerEvent withAmount(long amount) {
        return new TriggerEvent(trigger, args, amount, position);
    }

    public TriggerEvent at(String position) {
        return new TriggerEvent(trigger, args, amount, Optional.of(position));
    }

    public TriggerEvent at(BlockPos pos) {
        return at(pos.getX() + "," + pos.getY() + "," + pos.getZ());
    }
}
