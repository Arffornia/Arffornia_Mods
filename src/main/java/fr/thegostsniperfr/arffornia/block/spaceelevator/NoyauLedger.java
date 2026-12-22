package fr.thegostsniperfr.arffornia.block.spaceelevator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox.Delivery;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What a Space Elevator's Noyau port took and the website has not counted yet, saved in the Elevator's own chunk like
 * the items of a chest. A batch keeps its event id until the website answers, so sending it again after a crash or a
 * restart counts it once.
 */
public final class NoyauLedger {
    public record Batch(String id, Delivery delivery, long occurredAt, Optional<String> actor) {
        static final Codec<Batch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Batch::id),
                Delivery.CODEC.fieldOf("delivery").forGetter(Batch::delivery),
                Codec.LONG.fieldOf("occurred_at").forGetter(Batch::occurredAt),
                Codec.STRING.optionalFieldOf("actor").forGetter(Batch::actor)
        ).apply(instance, Batch::new));

        private Batch plus(int count) {
            return new Batch(id, new Delivery(delivery.stage(), delivery.item(), delivery.count() + count), occurredAt, actor);
        }
    }

    public static final Codec<List<Batch>> CODEC = Batch.CODEC.listOf();

    private final List<Batch> batches = new ArrayList<>();
    /** Ids whose count may already be on the disk or on its way: they never grow again. */
    private final Set<String> closed = new HashSet<>();

    public void add(int stage, String item, int count, @Nullable UUID player) {
        Optional<String> actor = Optional.ofNullable(player).map(id -> id.toString().replace("-", ""));
        for (int i = 0; i < batches.size(); i++) {
            Batch batch = batches.get(i);
            if (!closed.contains(batch.id()) && batch.delivery().stage() == stage && batch.delivery().item().equals(item) && batch.actor().equals(actor)) {
                batches.set(i, batch.plus(count));
                return;
            }
        }
        batches.add(new Batch(UUID.randomUUID().toString().replace("-", ""), new Delivery(stage, item, count), System.currentTimeMillis(), actor));
    }

    public List<Batch> all() {
        return List.copyOf(batches);
    }

    public boolean isEmpty() {
        return batches.isEmpty();
    }

    /** Closes every batch and returns them all. */
    public List<Batch> close() {
        batches.forEach(batch -> closed.add(batch.id()));
        return all();
    }

    public int count(int stage, String item) {
        return batches.stream().map(Batch::delivery).filter(d -> d.stage() == stage && d.item().equals(item)).mapToInt(Delivery::count).sum();
    }

    public boolean holds(String id) {
        return batches.stream().anyMatch(batch -> batch.id().equals(id));
    }

    public boolean remove(Predicate<Batch> settled) {
        boolean removed = batches.removeIf(settled);
        closed.retainAll(batches.stream().map(Batch::id).toList());
        return removed;
    }

    /** Batches read back were saved with their count, and may have been sent: they are closed. */
    public void load(List<Batch> saved) {
        batches.clear();
        closed.clear();
        batches.addAll(saved);
        close();
    }
}
