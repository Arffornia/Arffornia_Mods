package fr.thegostsniperfr.arffornia.achievement;

import com.mojang.serialization.Codec;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Who got a {@code first_on_server} achievement first, by achievement and event key (a stage): a team id or a player id. */
public final class AchievementFirsts extends SavedData {
    private static final String NAME = Arffornia.MODID + "_achievement_firsts";
    private final Map<String, String> owners = new HashMap<>();

    public static AchievementFirsts get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(AchievementFirsts::new, AchievementFirsts::load, null), NAME);
    }

    private static AchievementFirsts load(CompoundTag tag, HolderLookup.Provider registries) {
        AchievementFirsts firsts = new AchievementFirsts();
        Codec.unboundedMap(Codec.STRING, Codec.STRING).parse(NbtOps.INSTANCE, tag.get("owners")).result().ifPresent(firsts.owners::putAll);
        return firsts;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("owners", Codec.unboundedMap(Codec.STRING, Codec.STRING).encodeStart(NbtOps.INSTANCE, owners).getOrThrow());
        return tag;
    }

    /** True when nobody, or this same owner, holds the key. */
    public boolean isFree(String key, String owner) {
        String holder = owners.get(key);
        return holder == null || holder.equals(owner);
    }

    public void claim(String key, String owner) {
        if (owners.putIfAbsent(key, owner) == null) {
            setDirty();
        }
    }
}
