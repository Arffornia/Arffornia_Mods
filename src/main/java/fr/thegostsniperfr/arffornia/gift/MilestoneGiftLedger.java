package fr.thegostsniperfr.arffornia.gift;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Every milestone gift ever granted to a progression, saved with the world: it waits until it has a recipient, then
 * stays as the proof that the team had it. Whether the recipient has the items is in their own file, next to the items.
 * Server thread only.
 */
public final class MilestoneGiftLedger extends SavedData {
    private static final String NAME = "arffornia_milestone_gifts";
    private static final String GRANTS = "grants";

    /** @param completedBy who completed the milestone, the first choice as recipient; empty when the game cannot tell */
    public record Grant(UUID id, long progressionId, ResourceLocation gift, Optional<UUID> completedBy, Optional<UUID> recipient) {
        static final Codec<Grant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Grant::id),
                Codec.LONG.fieldOf("progression").forGetter(Grant::progressionId),
                ResourceLocation.CODEC.fieldOf("gift").forGetter(Grant::gift),
                UUIDUtil.CODEC.optionalFieldOf("completed_by").forGetter(Grant::completedBy),
                UUIDUtil.CODEC.optionalFieldOf("recipient").forGetter(Grant::recipient)
        ).apply(instance, Grant::new));
        static final Codec<List<Grant>> LIST_CODEC = CODEC.listOf();
    }

    private final Map<UUID, Grant> grants = new LinkedHashMap<>();

    public static MilestoneGiftLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MilestoneGiftLedger::new, MilestoneGiftLedger::load, null), NAME);
    }

    /** Does nothing when the progression was already granted this gift. */
    public void grant(long progressionId, ResourceLocation gift, Optional<UUID> completedBy) {
        if (grants.values().stream().anyMatch(grant -> grant.progressionId() == progressionId && grant.gift().equals(gift))) {
            return;
        }
        put(new Grant(UUID.randomUUID(), progressionId, gift, completedBy, Optional.empty()));
    }

    public List<Grant> waiting() {
        return grants.values().stream().filter(grant -> grant.recipient().isEmpty()).toList();
    }

    public void assign(Grant grant, UUID recipient) {
        put(new Grant(grant.id(), grant.progressionId(), grant.gift(), grant.completedBy(), Optional.of(recipient)));
    }

    /** Grants assigned to this player that are not in {@code received}, from their file: a crash came in between. */
    public List<Grant> owed(UUID player, Set<UUID> received) {
        return grants.values().stream().filter(grant -> grant.recipient().filter(player::equals).isPresent() && !received.contains(grant.id())).toList();
    }

    /** The progression starts over: it can earn its gifts again. */
    public void forget(long progressionId) {
        if (grants.values().removeIf(grant -> grant.progressionId() == progressionId)) {
            setDirty();
        }
    }

    private void put(Grant grant) {
        grants.put(grant.id(), grant);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put(GRANTS, Grant.LIST_CODEC.encodeStart(NbtOps.INSTANCE, new ArrayList<>(grants.values())).getOrThrow());
        return tag;
    }

    public static MilestoneGiftLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        MilestoneGiftLedger ledger = new MilestoneGiftLedger();
        if (tag.contains(GRANTS)) {
            Grant.LIST_CODEC.parse(NbtOps.INSTANCE, tag.get(GRANTS))
                    .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read saved milestone gifts: {}", error))
                    .ifPresent(list -> list.forEach(grant -> ledger.grants.put(grant.id(), grant)));
        }
        return ledger;
    }
}
