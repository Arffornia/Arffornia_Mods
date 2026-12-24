package fr.thegostsniperfr.arffornia.crate;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.item.CrateKeyItem;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.InventoryRoom;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A team that completes a stage (the website opens the next one) earns one Stage Crate key per current member: its FTB
 * party as it is at that moment, or its players when it has no party. Offline members get theirs at their next login;
 * someone who joins the team later gets nothing for stages already completed.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StageKeys {
    public static final ResourceLocation CRATE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "stage");

    private StageKeys() {
    }

    /** Records who plays the progression from its online players, for a stage that opens while they are all away. */
    public static void rememberRoster(MinecraftServer server, long progressionId) {
        if (isReal(progressionId)) {
            onlineRoster(server, progressionId).ifPresent(roster -> StageKeyLedger.get(server).remember(progressionId, roster));
        }
    }

    /** Stages {@code fromOpen} up to {@code toOpen - 1} were completed by the progression. Server thread only. */
    public static void stagesCompleted(MinecraftServer server, long progressionId, int fromOpen, int toOpen) {
        if (!isReal(progressionId)) {
            return;
        }
        rememberRoster(server, progressionId);
        StageKeyLedger ledger = StageKeyLedger.get(server);
        Set<UUID> members = membersOf(server, progressionId);
        if (members.isEmpty()) {
            Arffornia.LOGGER.warn("Progression {} completed stage(s) {}..{} but none of its players is known: no Stage Crate key", progressionId, fromOpen, toOpen - 1);
            return;
        }
        for (int stage = fromOpen; stage < toOpen; stage++) {
            for (UUID member : members) {
                ledger.grant(progressionId, stage, member);
            }
        }
        for (UUID member : members) {
            ServerPlayer online = server.getPlayerList().getPlayer(member);
            if (online != null) {
                deliver(online);
            }
        }
    }

    /** Hands over the keys that wait for this player; a dead player gets them when they respawn. */
    public static void deliver(ServerPlayer player) {
        if (!player.isAlive()) {
            return;
        }
        Set<String> received = player.getData(ModAttachments.STAGE_KEYS_RECEIVED);
        List<StageKeyLedger.Owed> owed = StageKeyLedger.get(player.server).owed(player.getUUID(), received);
        if (owed.isEmpty()) {
            return;
        }
        player.setData(ModAttachments.STAGE_KEYS_RECEIVED,
                Stream.concat(received.stream(), owed.stream().map(StageKeyLedger.Owed::id)).collect(Collectors.toUnmodifiableSet()));
        List<Integer> stages = owed.stream().map(StageKeyLedger.Owed::stage).toList();
        List<ItemStack> keys = CrateKeyItem.stacks(CRATE, player, stages.size());
        for (int stage : stages) {
            PacketDistributor.sendToPlayer(player, new ClientboundTeamNewsPacket(keys.getFirst().copy(), Component.translatable("toast.arffornia.stage_key.title", stage),
                    List.of(Component.translatable("toast.arffornia.stage_key"))));
        }
        if (TutorialDimension.hasPlotInventory(player)) {
            LootStash.add(player, keys);
            player.sendSystemMessage(Component.translatable("chat.arffornia.stage_key.after_tutorial",
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
            return;
        }
        List<ItemStack> leftovers = InventoryRoom.give(player.getInventory(), keys);
        if (!leftovers.isEmpty()) {
            LootStash.add(player, leftovers);
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.stashed", InventoryRoom.slotsFor(leftovers),
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
        }
        Arffornia.LOGGER.info("Gave {} Stage Crate key(s) to {} for stage(s) {}", stages.size(), player.getName().getString(), stages);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }

    private static boolean isReal(long progressionId) {
        return progressionId != ModAttachments.NO_PROGRESSION && !TutorialSandbox.isSandboxId(progressionId);
    }

    /**
     * The attachment, not {@code Progressions.activeProgressionOf}: a player inside a tutorial plot is still on the team.
     * The party most of them share wins, so one player whose attachment is stale after a team change cannot bring theirs.
     */
    private static Optional<StageKeyLedger.Roster> onlineRoster(MinecraftServer server, long progressionId) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
                .filter(player -> player.getData(ModAttachments.ACTIVE_PROGRESSION) == progressionId).toList();
        if (players.isEmpty()) {
            return Optional.empty();
        }
        Set<UUID> uuids = players.stream().map(ServerPlayer::getUUID).collect(Collectors.toUnmodifiableSet());
        if (!ModList.get().isLoaded("ftbteams")) {
            return Optional.of(new StageKeyLedger.Roster(Optional.empty(), uuids));
        }
        Map<UUID, Integer> votes = new HashMap<>();
        for (ServerPlayer player : players) {
            FTBTeamsParty.of(player.getUUID()).ifPresent(party -> votes.merge(UUID.fromString(party.id()), 1, Integer::sum));
        }
        Optional<UUID> party = votes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey);
        return Optional.of(new StageKeyLedger.Roster(party, uuids));
    }

    /** The team's players as last seen, online or not; empty for one nobody was seen in. */
    public static Set<UUID> membersOf(MinecraftServer server, long progressionId) {
        return StageKeyLedger.get(server).roster(progressionId).map(StageKeys::currentMembers).orElse(Set.of());
    }

    private static Set<UUID> currentMembers(StageKeyLedger.Roster roster) {
        if (roster.partyId().isPresent() && ModList.get().isLoaded("ftbteams")) {
            return FTBTeamsParty.members(roster.partyId().get()).orElse(roster.players());
        }
        return roster.players();
    }
}
