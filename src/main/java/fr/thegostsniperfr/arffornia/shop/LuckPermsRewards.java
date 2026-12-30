package fr.thegostsniperfr.arffornia.shop;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Touches LuckPerms classes; only created when the luckperms mod is loaded. */
final class LuckPermsRewards implements PermissionGrants {
    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean groupExists(String group) {
        return LuckPermsProvider.get().getGroupManager().getGroup(group) != null;
    }

    @Override
    public String groupName(String group) {
        Group known = LuckPermsProvider.get().getGroupManager().getGroup(group);
        return known == null || known.getDisplayName() == null ? group : known.getDisplayName();
    }

    @Override
    public CompletableFuture<Void> setPermission(UUID player, String node, boolean value) {
        return LuckPermsProvider.get().getUserManager()
                .modifyUser(player, user -> user.data().add(Node.builder(node).value(value).build()));
    }

    @Override
    public CompletableFuture<Void> addGroup(UUID player, String group) {
        return LuckPermsProvider.get().getUserManager()
                .modifyUser(player, user -> user.data().add(InheritanceNode.builder(group).build()));
    }
}
