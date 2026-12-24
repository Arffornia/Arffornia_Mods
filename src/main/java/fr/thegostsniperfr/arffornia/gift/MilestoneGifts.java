package fr.thegostsniperfr.arffornia.gift;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementDef;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.shop.InventoryRoom;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Gives each {@link MilestoneGift} once per progression, to one player: the one who completed the milestone, else any
 * online member, else the first member to come back. A dead player, one in a tutorial plot or one whose team the website
 * has not confirmed yet is passed over; what does not fit in the inventory waits in the {@link LootStash}. Server thread only.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class MilestoneGifts {
    private static final int TICKS_BETWEEN_DELIVERIES = 20;

    private static volatile Map<ResourceLocation, MilestoneGift> gifts = Map.of();

    private MilestoneGifts() {
    }

    static void setGifts(Map<ResourceLocation, MilestoneGift> loaded) {
        gifts = Map.copyOf(loaded);
    }

    public static Collection<MilestoneGift> gifts() {
        return gifts.values();
    }

    /** The progression just completed these milestones: their gifts wait for {@link #deliverWaiting}. */
    public static void milestonesCompleted(MinecraftServer server, long progressionId, Set<String> milestoneKeys, Optional<UUID> completedBy) {
        if (progressionId == ModAttachments.NO_PROGRESSION || TutorialSandbox.isSandboxId(progressionId)) {
            return;
        }
        gifts.values().stream().filter(gift -> milestoneKeys.contains(gift.milestone()))
                .forEach(gift -> MilestoneGiftLedger.get(server).grant(progressionId, gift.id(), completedBy));
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new MilestoneGiftLoader());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % TICKS_BETWEEN_DELIVERIES == 0) {
            deliverWaiting(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliverOwed(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliverOwed(player);
        }
    }

    public static void deliverWaiting(MinecraftServer server) {
        MilestoneGiftLedger ledger = MilestoneGiftLedger.get(server);
        for (MilestoneGiftLedger.Grant grant : ledger.waiting()) {
            MilestoneGift gift = gifts.get(grant.gift());
            if (gift == null) {
                continue;
            }
            recipientOf(server, grant).ifPresent(recipient -> {
                ledger.assign(grant, recipient.getUUID());
                // On disk before the items exist: after a crash the gift is still this player's, never a teammate's too.
                server.overworld().getDataStorage().save();
                IOUtilities.waitUntilIOWorkerComplete();
                give(recipient, grant, gift);
            });
        }
    }

    /** Gives what was assigned to this player and is missing from their file, lost in a crash. */
    public static void deliverOwed(ServerPlayer player) {
        if (!LootStash.keepsWhatTheyAreGiven(player)) {
            return;
        }
        for (MilestoneGiftLedger.Grant grant : MilestoneGiftLedger.get(player.server).owed(player.getUUID(), player.getData(ModAttachments.MILESTONE_GIFTS_RECEIVED))) {
            MilestoneGift gift = gifts.get(grant.gift());
            if (gift != null) {
                give(player, grant, gift);
            }
        }
    }

    private static Optional<ServerPlayer> recipientOf(MinecraftServer server, MilestoneGiftLedger.Grant grant) {
        List<ServerPlayer> members = onlineMembers(server, grant.progressionId()).stream()
                .filter(member -> PlayerRefreshRetries.isConfirmed(member) && LootStash.keepsWhatTheyAreGiven(member)).toList();
        return members.stream().filter(member -> grant.completedBy().filter(member.getUUID()::equals).isPresent()).findFirst()
                .or(() -> members.stream().findFirst());
    }

    /** The attachment, not {@code Progressions.activeProgressionOf}: a player inside a tutorial plot is still on the team. */
    private static List<ServerPlayer> onlineMembers(MinecraftServer server, long progressionId) {
        return server.getPlayerList().getPlayers().stream()
                .filter(player -> player.getData(ModAttachments.ACTIVE_PROGRESSION) == progressionId).toList();
    }

    private static void give(ServerPlayer player, MilestoneGiftLedger.Grant grant, MilestoneGift gift) {
        Set<UUID> received = new HashSet<>(player.getData(ModAttachments.MILESTONE_GIFTS_RECEIVED));
        received.add(grant.id());
        player.setData(ModAttachments.MILESTONE_GIFTS_RECEIVED, Set.copyOf(received));
        List<ItemStack> leftovers = InventoryRoom.give(player.getInventory(), gift.items());

        Component items = ComponentUtils.formatList(gift.items(), MilestoneGifts::nameOf);
        tell(player, items, gift);
        if (!leftovers.isEmpty()) {
            LootStash.add(player, leftovers);
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.rewards.stashed", InventoryRoom.slotsFor(leftovers),
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
        }
        onlineMembers(player.server, grant.progressionId()).stream().filter(member -> member != player)
                .forEach(member -> tell(member, ServerLang.translatable("toast.arffornia.gift.received_by", player.getDisplayName(), items), gift));
        Arffornia.LOGGER.info("Gave milestone gift {} of progression {} to {}, waiting for room: {}", gift.id(), grant.progressionId(),
                player.getName().getString(), leftovers);
    }

    private static void tell(ServerPlayer player, Component line, MilestoneGift gift) {
        PacketDistributor.sendToPlayer(player, new ClientboundTeamNewsPacket(gift.items().getFirst().copy(), ServerLang.translatable("toast.arffornia.gift.title"),
                List.of(line, WebsiteText.of(AchievementDef.text(gift.text(), player.clientInformation().language())))));
    }

    private static Component nameOf(ItemStack stack) {
        return stack.getCount() == 1 ? stack.getDisplayName()
                : ServerLang.translatable("chat.arffornia.gift.count", stack.getCount(), stack.getDisplayName());
    }
}
