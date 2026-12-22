package fr.thegostsniperfr.arffornia.launch;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongPredicate;

/**
 * The launches still to play and every one already played, saved with the world. A countdown is not saved: after a
 * restart its launches wait again. Times are the overworld's game time, which is saved too. Server thread only.
 */
public final class LaunchLedger extends SavedData {
    public static final String NAME = Arffornia.MODID + "_live_launches";
    private static final long NEVER = -1;

    /**
     * Progress to show: {@code key} is what was completed, unique within the progression; {@code milestone} its key,
     * empty for a stage; {@code openedStage} the stage it opened, or 0; {@code team} the party's name when it was
     * queued, empty for a solo player.
     */
    public record Launch(long progression, String key, Optional<String> milestone, int openedStage, Optional<String> team) {
        static final Codec<Launch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("progression").forGetter(Launch::progression),
                Codec.STRING.fieldOf("key").forGetter(Launch::key),
                Codec.STRING.optionalFieldOf("milestone").forGetter(Launch::milestone),
                Codec.INT.optionalFieldOf("opened_stage", 0).forGetter(Launch::openedStage),
                Codec.STRING.optionalFieldOf("team").forGetter(Launch::team)
        ).apply(instance, Launch::new));

        private String id() {
            return progression + "|" + key;
        }
    }

    public enum Event { NONE, ANNOUNCE, LAUNCH }

    public record Step(Event event, List<Launch> launches) {
        private static final Step NONE = new Step(Event.NONE, List.of());
    }

    private final List<Launch> waiting = new ArrayList<>();
    private final Set<String> played = new HashSet<>();
    private long lastLaunch = NEVER;
    private long dueAt = NEVER;

    public static LaunchLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(LaunchLedger::new, LaunchLedger::load, null), NAME);
    }

    /** @return false when this progress already waits or was already shown */
    public boolean offer(Launch launch) {
        if (played.contains(launch.id()) || waiting.stream().anyMatch(other -> other.id().equals(launch.id()))) {
            return false;
        }
        waiting.add(launch);
        setDirty();
        return true;
    }

    /** Forgets progress that was taken back before its launch. */
    public void cancel(long progression, String key) {
        if (waiting.removeIf(launch -> launch.progression() == progression && launch.key().equals(key))) {
            setDirty();
        }
    }

    /** The progression starts over: what it completes again is new. */
    public void forget(long progression) {
        boolean changed = waiting.removeIf(launch -> launch.progression() == progression);
        if (played.removeIf(id -> id.startsWith(progression + "|")) || changed) {
            setDirty();
        }
    }

    public List<Launch> waiting() {
        return List.copyOf(waiting);
    }

    /**
     * Moves the clock: {@code ANNOUNCE} starts a countdown for the teams present, {@code LAUNCH} hands over, once, all
     * that waits for the teams present at its end. A countdown whose teams all left ends without a launch.
     */
    public Step tick(long now, int countdown, int spacing, LongPredicate isPresent) {
        if (waiting.isEmpty()) {
            dueAt = NEVER;
            return Step.NONE;
        }
        if (dueAt == NEVER) {
            if (lastLaunch != NEVER && now + countdown < lastLaunch + spacing) {
                return Step.NONE;
            }
            List<Launch> ready = ready(isPresent);
            if (ready.isEmpty()) {
                return Step.NONE;
            }
            dueAt = now + countdown;
            return new Step(Event.ANNOUNCE, ready);
        }
        if (now < dueAt) {
            return Step.NONE;
        }
        dueAt = NEVER;
        List<Launch> ready = ready(isPresent);
        if (ready.isEmpty()) {
            return Step.NONE;
        }
        waiting.removeAll(ready);
        ready.forEach(launch -> played.add(launch.id()));
        lastLaunch = now;
        setDirty();
        return new Step(Event.LAUNCH, ready);
    }

    private List<Launch> ready(LongPredicate isPresent) {
        return waiting.stream().filter(launch -> isPresent.test(launch.progression())).toList();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("waiting", Launch.CODEC.listOf().encodeStart(NbtOps.INSTANCE, waiting).getOrThrow());
        ListTag playedList = new ListTag();
        played.stream().sorted().forEach(id -> playedList.add(StringTag.valueOf(id)));
        tag.put("played", playedList);
        tag.putLong("last_launch", lastLaunch);
        return tag;
    }

    public static LaunchLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        LaunchLedger ledger = new LaunchLedger();
        Launch.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("waiting"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read waiting launches: {}", error))
                .ifPresent(ledger.waiting::addAll);
        tag.getList("played", Tag.TAG_STRING).forEach(id -> ledger.played.add(id.getAsString()));
        ledger.lastLaunch = tag.getLong("last_launch");
        return ledger;
    }
}
