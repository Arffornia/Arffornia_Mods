package fr.thegostsniperfr.arffornia.crate;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.item.CrateKeyItem;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.UUID;

/**
 * A team that completes a stage (the website opens the next one) earns one Stage Crate key per current member: the
 * online players of the progression and everyone in their FTB party. Offline members get theirs at their next login;
 * someone who joins the team later gets nothing for stages already completed.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StageKeys {
    public static final ResourceLocation CRATE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "stage");

    private StageKeys() {
    }

    /** Stages {@code fromOpen} up to {@code toOpen - 1} were completed by the progression. Server thread only. */
    public static void stagesCompleted(MinecraftServer server, long progressionId, int fromOpen, int toOpen) {
        if (TutorialSandbox.isSandboxId(progressionId) || progressionId == ModAttachments.NO_PROGRESSION) {
            return;
        }
        StageKeyLedger ledger = StageKeyLedger.get(server);
        Set<UUID> members = members(server, progressionId);
        for (int stage = fromOpen; stage < toOpen; stage++) {
            if (members.isEmpty()) {
                ledger.defer(progressionId, stage);
            } else {
                grant(ledger, members, stage);
            }
        }
        if (members.isEmpty()) {
            Arffornia.LOGGER.info("Stage keys of progression {} wait for one of its players to log in", progressionId);
            return;
        }
        deliverOnline(server, members);
    }

    /** Hands over what waits for this player, after granting the stages their progression completed while nobody was on. */
    public static void deliver(ServerPlayer player) {
        StageKeyLedger ledger = StageKeyLedger.get(player.server);
        long progressionId = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        SortedSet<Integer> deferred = ledger.takeDeferred(progressionId);
        if (!deferred.isEmpty()) {
            Set<UUID> members = members(player.server, progressionId);
            deferred.forEach(stage -> grant(ledger, members, stage));
            deliverOnline(player.server, members);
            return;
        }
        SortedSet<Integer> stages = ledger.takePending(player.getUUID());
        if (stages.isEmpty()) {
            return;
        }
        List<ItemStack> keys = CrateKeyItem.stacks(CRATE, player, stages.size());
        for (int stage : stages) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.stage_key.granted", stage).withStyle(ChatFormatting.GREEN));
        }
        if (inTutorialPlot(player)) {
            LootStash.get(player.server).add(player.getUUID(), keys, false);
            player.sendSystemMessage(Component.translatable("chat.arffornia.stage_key.after_tutorial",
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
            return;
        }
        List<ItemStack> leftovers = InventoryRoom.give(player.getInventory(), keys);
        if (!leftovers.isEmpty()) {
            LootStash.get(player.server).add(player.getUUID(), leftovers, false);
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.stashed", InventoryRoom.slotsFor(leftovers),
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
        }
        Arffornia.LOGGER.info("Gave {} Stage Crate key(s) to {} for stage(s) {}", stages.size(), player.getName().getString(), stages);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }

    /** A plot swaps the inventory out and puts it back on exit, so nothing given there may stay there. */
    private static boolean inTutorialPlot(ServerPlayer player) {
        return TutorialDimension.isIn(player) || player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent();
    }

    private static void grant(StageKeyLedger ledger, Set<UUID> members, int stage) {
        for (UUID member : members) {
            ledger.grant(member, stage);
        }
    }

    private static void deliverOnline(MinecraftServer server, Set<UUID> members) {
        for (UUID member : members) {
            ServerPlayer online = server.getPlayerList().getPlayer(member);
            if (online != null) {
                deliver(online);
            }
        }
    }

    /** The attachment, not {@code Progressions.activeProgressionOf}: a player inside a tutorial plot is still on the team. */
    static Set<UUID> members(MinecraftServer server, long progressionId) {
        Set<UUID> members = new HashSet<>();
        boolean teams = ModList.get().isLoaded("ftbteams");
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getData(ModAttachments.ACTIVE_PROGRESSION) == progressionId) {
                members.add(player.getUUID());
                if (teams) {
                    FTBTeamsParty.of(player.getUUID()).ifPresent(party -> members.addAll(party.members()));
                }
            }
        }
        return members;
    }
}
