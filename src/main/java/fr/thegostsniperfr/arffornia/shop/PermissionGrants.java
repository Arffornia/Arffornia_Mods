package fr.thegostsniperfr.arffornia.shop;

import net.neoforged.fml.ModList;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Ranks and permissions given by rewards. Each future completes once the change is stored, exceptionally when it could
 * not be. Granting again what the player has changes nothing, so a replayed reward can grant again.
 */
public interface PermissionGrants {
    boolean isAvailable();

    boolean groupExists(String group);

    /** The group as players read it. */
    default String groupName(String group) {
        return group;
    }

    CompletableFuture<Void> setPermission(UUID player, String node, boolean value);

    CompletableFuture<Void> addGroup(UUID player, String group);

    static PermissionGrants installed() {
        return ModList.get().isLoaded("luckperms") ? new LuckPermsRewards() : new NotInstalled();
    }

    final class NotInstalled implements PermissionGrants {
        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public boolean groupExists(String group) {
            return false;
        }

        @Override
        public CompletableFuture<Void> setPermission(UUID player, String node, boolean value) {
            return CompletableFuture.failedFuture(new IllegalStateException("LuckPerms is not installed"));
        }

        @Override
        public CompletableFuture<Void> addGroup(UUID player, String group) {
            return CompletableFuture.failedFuture(new IllegalStateException("LuckPerms is not installed"));
        }
    }
}
