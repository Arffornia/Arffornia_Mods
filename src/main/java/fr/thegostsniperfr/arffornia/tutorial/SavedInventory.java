package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * What a player had before entering a plot (spec 023 Items): inventory with armour and offhand, XP, and where they
 * stood. Kept in the {@code arffornia:tutorials} attachment, which is saved in the same player file as the
 * inventory, so a crash can never keep one without the other. It is written before the inventory is swapped and
 * applied whenever it is present.
 */
public record SavedInventory(CompoundTag tag) {
    private static final String ITEMS = "inventory";

    public static SavedInventory capture(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.put(ITEMS, player.getInventory().save(new ListTag()));
        tag.putInt("xp_level", player.experienceLevel);
        tag.putFloat("xp_progress", player.experienceProgress);
        tag.putInt("xp_total", player.totalExperience);
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());
        return new SavedInventory(tag);
    }

    /** False once the items were given back and only the way home is left (a disconnect from a plot). */
    public boolean hasItems() {
        return tag.contains(ITEMS, Tag.TAG_LIST);
    }

    public int itemStacks() {
        return hasItems() ? tag.getList(ITEMS, Tag.TAG_COMPOUND).size() : 0;
    }

    /** Replaces the player's inventory and XP with the saved ones, and returns what is left: the way home. */
    public SavedInventory giveBack(ServerPlayer player) {
        if (!hasItems()) {
            return this;
        }
        player.getInventory().clearContent();
        player.getInventory().load(tag.getList(ITEMS, Tag.TAG_COMPOUND));
        player.experienceLevel = tag.getInt("xp_level");
        player.experienceProgress = tag.getFloat("xp_progress");
        player.totalExperience = tag.getInt("xp_total");
        player.inventoryMenu.broadcastChanges();
        CompoundTag rest = tag.copy();
        rest.remove(ITEMS);
        return new SavedInventory(rest);
    }

    public ResourceKey<Level> dimension() {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dimension")));
    }

    public double x() {
        return tag.getDouble("x");
    }

    public double y() {
        return tag.getDouble("y");
    }

    public double z() {
        return tag.getDouble("z");
    }

    public float yaw() {
        return tag.getFloat("yaw");
    }

    public float pitch() {
        return tag.getFloat("pitch");
    }
}
