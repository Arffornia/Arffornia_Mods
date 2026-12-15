package fr.thegostsniperfr.arffornia.util;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

public class Permissions {

    public static final PermissionNode<Boolean> CLAIM_REWARD_OTHERS = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "command.claim_reward.others"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player.hasPermissions(2)
    );

    public static final PermissionNode<Boolean> MANAGE_PROGRESSION = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "command.progression.manage"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player.hasPermissions(2) // Default to op level 2
    );

    /** Opens the Achievements screen (spec 024). */
    public static final PermissionNode<Boolean> ACHIEVEMENTS_VIEW = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "achievements.view"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> true
    );

    /** {@code /achievements admin ...}: status, grant, revoke, reload, test. */
    public static final PermissionNode<Boolean> ACHIEVEMENTS_ADMIN = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "achievements.admin"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player.hasPermissions(2)
    );

    /** Spec 023: {@code /tutorial}, begin, leave, skip, tips, the gate. */
    public static final PermissionNode<Boolean> TUTORIAL_PLAY = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial.play"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> true
    );

    /** {@code /tutorial invite}: a friend into the plot. */
    public static final PermissionNode<Boolean> TUTORIAL_INVITE = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial.invite"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> true
    );

    /** {@code /tutorial admin start|reset|status|plots|gate}. */
    public static final PermissionNode<Boolean> TUTORIAL_ADMIN = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial.admin"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player.hasPermissions(2)
    );

    /** {@code /tutorial admin goto|template|test}: authoring a tutorial. */
    public static final PermissionNode<Boolean> TUTORIAL_AUTHOR = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial.author"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player.hasPermissions(2)
    );

    /** {@code /station} and the Station Compass: back to the station's spawn point. */
    public static final PermissionNode<Boolean> STATION_TELEPORT = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "station.teleport"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> true
    );

    /** Breaking, placing and explosions inside a placed zone (the station). */
    public static final PermissionNode<Boolean> STATION_BUILD = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "station.build"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player != null && player.hasPermissions(2)
    );

    /** {@code /arffornia admin reset}: a player back to a first join. Also needs {@code admin.allowAccountReset} in arffornia-server.toml. */
    public static final PermissionNode<Boolean> ACCOUNT_RESET = new PermissionNode<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "command.admin.account_reset"),
            PermissionTypes.BOOLEAN,
            (player, uuid, context) -> player != null && player.hasPermissions(3)
    );

    @SubscribeEvent
    public static void onGatherPermissions(PermissionGatherEvent.Nodes event) {
        event.addNodes(CLAIM_REWARD_OTHERS, MANAGE_PROGRESSION, ACHIEVEMENTS_VIEW, ACHIEVEMENTS_ADMIN, TUTORIAL_PLAY, TUTORIAL_INVITE, TUTORIAL_ADMIN,
                TUTORIAL_AUTHOR, STATION_TELEPORT, STATION_BUILD, ACCOUNT_RESET);
    }
}