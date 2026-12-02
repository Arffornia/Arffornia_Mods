package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsJoin;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket.Card;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Join a friend (spec 023 work item 9): a player asks an online friend to join their FTB party team; once the friend
 * accepts, the player is in the team and is offered one teleport to them. Requests last two minutes. Server thread only.
 */
public final class TutorialFriends {
    static final long REQUEST_MILLIS = 120_000;

    /** Friend to (asking player to expiry). */
    private static final Map<UUID, Map<UUID, Long>> REQUESTS = new HashMap<>();
    /** Player to the friend they may teleport to once. */
    private static final Map<UUID, UUID> TELEPORTS = new HashMap<>();

    public enum Asked { SENT, NO_TEAMS, NOT_ONLINE, ALREADY_TOGETHER, IN_ANOTHER_PARTY }

    private TutorialFriends() {
    }

    private static boolean teamsLoaded() {
        return ModList.get().isLoaded("ftbteams");
    }

    private static Optional<ServerPlayer> online(ServerPlayer near, String uuid) {
        try {
            return Optional.ofNullable(near.server.getPlayerList().getPlayer(UUID.fromString(uuid)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** The asking player picked a friend on the welcome card or in the friend list. */
    public static Asked ask(ServerPlayer player, String friendId) {
        return ask(player, online(player, friendId));
    }

    public static Asked ask(ServerPlayer player, Optional<ServerPlayer> picked) {
        Optional<ServerPlayer> friend = picked.filter(f -> f != player);
        Asked asked;
        if (!teamsLoaded()) {
            asked = Asked.NO_TEAMS;
        } else if (friend.isEmpty()) {
            asked = Asked.NOT_ONLINE;
        } else if (FTBTeamsJoin.together(player, friend.get())) {
            asked = Asked.ALREADY_TOGETHER;
        } else if (FTBTeamsJoin.inParty(player)) {
            asked = Asked.IN_ANOTHER_PARTY;
        } else {
            asked = Asked.SENT;
        }
        switch (asked) {
            case SENT -> {
                REQUESTS.computeIfAbsent(friend.get().getUUID(), k -> new HashMap<>()).put(player.getUUID(), System.currentTimeMillis() + REQUEST_MILLIS);
                TutorialUi.sendTo(friend.get(), new ClientboundTutorialCardPacket(Card.FRIEND_REQUEST, player.getStringUUID(), player.getName(), 0,
                        (int) (REQUEST_MILLIS / 1000)));
                TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.sent", friend.get().getName()));
            }
            case NO_TEAMS, NOT_ONLINE -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.not_online"));
            case ALREADY_TOGETHER -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.already", friend.get().getName()));
            case IN_ANOTHER_PARTY -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.leave_first"));
        }
        return asked;
    }

    /** The friend answered; true when the asking player is now in their team. */
    public static boolean answer(ServerPlayer friend, String askerId, boolean accept) {
        return answer(friend, online(friend, askerId), accept);
    }

    public static boolean answer(ServerPlayer friend, Optional<ServerPlayer> asker, boolean accept) {
        Map<UUID, Long> pending = REQUESTS.get(friend.getUUID());
        Long expiry = pending == null || asker.isEmpty() ? null : pending.remove(asker.get().getUUID());
        if (expiry == null || expiry < System.currentTimeMillis()) {
            TutorialUi.notice(friend, ServerLang.translatable("gui.arffornia.tutorial.friend.expired"));
            return false;
        }
        if (!accept) {
            TutorialUi.notice(asker.get(), ServerLang.translatable("gui.arffornia.tutorial.friend.declined", friend.getName()));
            return false;
        }
        FTBTeamsJoin.Result result = FTBTeamsJoin.join(friend, asker.get());
        if (result != FTBTeamsJoin.Result.JOINED) {
            String key = result == FTBTeamsJoin.Result.IN_ANOTHER_PARTY ? "gui.arffornia.tutorial.friend.leave_first" : "gui.arffornia.tutorial.friend.failed";
            TutorialUi.notice(asker.get(), ServerLang.translatable(key));
            TutorialUi.notice(friend, ServerLang.translatable("gui.arffornia.tutorial.friend.failed"));
            return false;
        }
        TELEPORTS.put(asker.get().getUUID(), friend.getUUID());
        TutorialUi.notice(friend, ServerLang.translatable("gui.arffornia.tutorial.friend.joined", asker.get().getName()));
        TutorialUi.sendTo(asker.get(), new ClientboundTutorialCardPacket(Card.TELEPORT, friend.getStringUUID(), friend.getName(), 0, 0));
        return true;
    }

    /** The one teleport to the friend, offered after they accepted; false when it was used or the friend left. */
    public static boolean teleport(ServerPlayer player, String friendId) {
        return teleport(player, online(player, friendId));
    }

    public static boolean teleport(ServerPlayer player, Optional<ServerPlayer> friend) {
        if (friend.isEmpty() || !friend.get().getUUID().equals(TELEPORTS.get(player.getUUID()))) {
            return false;
        }
        TELEPORTS.remove(player.getUUID());
        ServerPlayer target = friend.get();
        if (TutorialDimension.isIn(target) || TutorialDimension.isIn(player)) {
            TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.in_tutorial", target.getName()));
            return false;
        }
        player.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(), player.getXRot());
        return true;
    }

    public static void forget(UUID player) {
        REQUESTS.remove(player);
        REQUESTS.values().forEach(asked -> asked.remove(player));
        TELEPORTS.remove(player);
    }
}
