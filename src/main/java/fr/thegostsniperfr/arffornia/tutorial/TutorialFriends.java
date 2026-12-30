package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsJoin;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket.Card;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.util.Optional;
import java.util.UUID;

/**
 * Join a friend (spec 023 work item 9): a player asks an online friend to join their FTB party team; once the friend
 * accepts, the player is in the team and is offered one teleport to them. Requests and the offer last two minutes.
 * Server thread only.
 */
public final class TutorialFriends {
    private static final FriendRequests REQUESTS = new FriendRequests();

    public enum Asked { SENT, NO_TEAMS, NOT_ONLINE, ALREADY_TOGETHER, IN_ANOTHER_PARTY, FRIEND_NOT_OFFICER, TOO_SOON }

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
        } else if (!FTBTeamsJoin.mayInvite(friend.get())) {
            asked = Asked.FRIEND_NOT_OFFICER;
        } else if (!REQUESTS.ask(player.getUUID(), friend.get().getUUID(), System.currentTimeMillis())) {
            asked = Asked.TOO_SOON;
        } else {
            asked = Asked.SENT;
        }
        switch (asked) {
            case SENT -> {
                TutorialUi.sendTo(friend.get(), new ClientboundTutorialCardPacket(Card.FRIEND_REQUEST, player.getStringUUID(), player.getName(), 0,
                        (int) (FriendRequests.REQUEST_MILLIS / 1000)));
                TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.sent", friend.get().getName()));
            }
            case NO_TEAMS, NOT_ONLINE -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.not_online"));
            case ALREADY_TOGETHER -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.already", friend.get().getName()));
            case IN_ANOTHER_PARTY -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.leave_first"));
            case FRIEND_NOT_OFFICER -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.not_officer", friend.get().getName()));
            case TOO_SOON -> TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.too_soon", friend.get().getName()));
        }
        return asked;
    }

    /** The friend answered; true when the asking player is now in their team. */
    public static boolean answer(ServerPlayer friend, String askerId, boolean accept) {
        return answer(friend, online(friend, askerId), accept);
    }

    public static boolean answer(ServerPlayer friend, Optional<ServerPlayer> asker, boolean accept) {
        if (asker.isEmpty() || !REQUESTS.answer(asker.get().getUUID(), friend.getUUID(), accept, System.currentTimeMillis())) {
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
        TutorialUi.notice(friend, ServerLang.translatable("gui.arffornia.tutorial.friend.joined", asker.get().getName()));
        offerTeleport(asker.get(), friend);
        return true;
    }

    /** Now, or when both are out of their tutorials: a room takes no visitor. */
    private static void offerTeleport(ServerPlayer asker, ServerPlayer friend) {
        if (TutorialDimension.isIn(friend) || TutorialDimension.isIn(asker)) {
            REQUESTS.offerTeleportLater(asker.getUUID(), friend.getUUID());
            TutorialUi.notice(asker, ServerLang.translatable("gui.arffornia.tutorial.friend.in_tutorial", friend.getName()));
            return;
        }
        REQUESTS.offerTeleport(asker.getUUID(), friend.getUUID(), System.currentTimeMillis());
        TutorialUi.sendTo(asker, new ClientboundTutorialCardPacket(Card.TELEPORT, friend.getStringUUID(), friend.getName(), 0,
                (int) (FriendRequests.TELEPORT_MILLIS / 1000)));
    }

    /** {@code player} is home from a tutorial: the teleports that waited for it are offered. */
    static void cameHome(ServerPlayer player) {
        REQUESTS.waitingFor(player.getUUID()).forEach((askerId, friendId) -> {
            ServerPlayer asker = askerId.equals(player.getUUID()) ? player : player.server.getPlayerList().getPlayer(askerId);
            ServerPlayer friend = friendId.equals(player.getUUID()) ? player : player.server.getPlayerList().getPlayer(friendId);
            if (asker == null || friend == null || !FTBTeamsJoin.together(asker, friend)) {
                REQUESTS.forgetWaiting(askerId);
            } else if (!TutorialDimension.isIn(asker) && !TutorialDimension.isIn(friend)) {
                offerTeleport(asker, friend);
            }
        });
    }

    /** The one teleport to the friend, offered after they accepted; false when it was used or too old, or the two are no longer a team. */
    public static boolean teleport(ServerPlayer player, String friendId) {
        return teleport(player, online(player, friendId));
    }

    public static boolean teleport(ServerPlayer player, Optional<ServerPlayer> friend) {
        if (friend.isEmpty() || !REQUESTS.useTeleport(player.getUUID(), friend.get().getUUID(), System.currentTimeMillis())
                || !FTBTeamsJoin.together(player, friend.get())) {
            TutorialUi.notice(player, ServerLang.translatable("gui.arffornia.tutorial.friend.teleport_over"));
            return false;
        }
        ServerPlayer target = friend.get();
        if (TutorialDimension.isIn(target) || TutorialDimension.isIn(player)) {
            offerTeleport(player, target);
            return false;
        }
        player.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(), player.getXRot());
        return true;
    }

    public static void forget(UUID player) {
        REQUESTS.forget(player);
    }
}
