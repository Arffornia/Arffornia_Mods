package fr.thegostsniperfr.arffornia.compat.ftbteams;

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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The team departures the website has not confirmed, oldest first, saved with the world. The website decides from these
 * times who left a team last, so each one keeps the moment it happened, however late it is sent.
 */
public final class TeamDepartures extends SavedData {
    private static final String NAME = Arffornia.MODID + "_team_departures";

    public record Departure(UUID player, long at) {
        static final Codec<Departure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Departure::player),
                Codec.LONG.fieldOf("at").forGetter(Departure::at)
        ).apply(instance, Departure::new));
    }

    /** Longer than any outage: what is still refused then is a player the website no longer knows. */
    private static final long MAX_AGE_MS = 30L * 24 * 3600 * 1000;

    private final List<Departure> pending = new ArrayList<>();

    public static TeamDepartures get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(TeamDepartures::new, TeamDepartures::load, null), NAME);
    }

    public static TeamDepartures load(CompoundTag tag, HolderLookup.Provider registries) {
        TeamDepartures departures = new TeamDepartures();
        Departure.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("departures"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read pending team departures: {}", error))
                .ifPresent(departures.pending::addAll);
        return departures;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("departures", Departure.CODEC.listOf().encodeStart(NbtOps.INSTANCE, pending).getOrThrow());
        return tag;
    }

    public void add(Departure departure) {
        pending.add(departure);
        setDirty();
    }

    public void settle(Departure departure) {
        if (pending.remove(departure)) {
            setDirty();
        }
    }

    public Optional<Departure> oldestOf(UUID player) {
        return pending.stream().filter(departure -> departure.player().equals(player)).findFirst();
    }

    public void dropRefusedForGood(long now) {
        if (pending.removeIf(departure -> now - departure.at() > MAX_AGE_MS)) {
            Arffornia.LOGGER.error("Dropped team departures the website refused for a month.");
            setDirty();
        }
    }

    public Set<UUID> players() {
        Set<UUID> players = new LinkedHashSet<>();
        pending.forEach(departure -> players.add(departure.player()));
        return players;
    }
}
