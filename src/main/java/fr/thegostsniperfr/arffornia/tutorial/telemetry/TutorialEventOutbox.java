package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tutorial events the website has not acknowledged (spec 023 Telemetry, ADR 0012 outbox), saved with the world so an
 * outage or a restart loses none. Funnel data is worth less than gameplay data: the queue is bounded and old entries go.
 */
public final class TutorialEventOutbox extends SavedData {
    private static final String NAME = Arffornia.MODID + "_tutorial_events";
    static final int MAX_EVENTS = 5000;
    static final long MAX_AGE_MS = 14L * 24 * 3600 * 1000;

    private static final Codec<TutorialEvent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(TutorialEvent::id),
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(TutorialEvent::player),
            Codec.STRING.fieldOf("type").forGetter(TutorialEvent::type),
            Codec.LONG.fieldOf("at").forGetter(TutorialEvent::occurredAt),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("fields").forGetter(TutorialEvent::fields)
    ).apply(instance, TutorialEvent::new));

    private final List<TutorialEvent> events = new ArrayList<>();

    public static TutorialEventOutbox get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(TutorialEventOutbox::new, TutorialEventOutbox::load, null), NAME);
    }

    static TutorialEventOutbox load(CompoundTag tag, HolderLookup.Provider registries) {
        TutorialEventOutbox outbox = new TutorialEventOutbox();
        CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("events"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read pending tutorial events: {}", error))
                .ifPresent(outbox.events::addAll);
        return outbox;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("events", CODEC.listOf().encodeStart(NbtOps.INSTANCE, events).getOrThrow());
        return tag;
    }

    public void add(UUID player, String type, long at, Map<String, String> fields) {
        events.add(new TutorialEvent(UUID.randomUUID(), player, type, at, Map.copyOf(fields)));
        if (events.size() > MAX_EVENTS) {
            events.subList(0, events.size() - MAX_EVENTS).clear();
        }
        setDirty();
    }

    public List<TutorialEvent> oldest(int limit) {
        return events.stream().limit(limit).toList();
    }

    public int pending() {
        return events.size();
    }

    /** Drops the events the website settled, and the ones it has not taken for two weeks. */
    public void settle(Set<UUID> settled, long now) {
        events.removeIf(event -> settled.contains(event.id()) || now - event.occurredAt() > MAX_AGE_MS);
        setDirty();
    }
}
