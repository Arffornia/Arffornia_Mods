package fr.thegostsniperfr.arffornia.command.admin;

import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.Quests;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackend.ResetScope;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.config.ServerSecretsConfig;
import fr.thegostsniperfr.arffornia.gift.MilestoneGiftLedger;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.NoyauDeliveries;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.util.Permissions;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /arffornia admin reset <player> [all|paths] [confirm]}: a player back to a first join, for testing on staging.
 * {@code all} (the default) resets tutorials, tips, tip switches, the welcome card, the website progression (milestones,
 * deliveries, target, stage, milestone gifts to earn again) and the paths; {@code paths} only the paths (chosen path, path XP, quests, level and tour
 * kits), so quests can be replayed without touching the team. Never the inventory, vanilla advancements, the world,
 * Arffs, cosmetics, purchases or achievements. Off unless {@code admin.allowAccountReset} is true.
 */
public final class AccountResetCommand {
    private static final long CONFIRM_MILLIS = 30_000;

    /** Who asked (command source name) to what they asked for. Server thread only. */
    private static final Map<String, Request> PENDING = new HashMap<>();

    private record Request(UUID player, ResetScope scope, long expiresAt) {
    }

    private AccountResetCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("admin")
                .requires(AccountResetCommand::allowed)
                .then(Commands.literal("reset")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> ask(ctx, ResetScope.ALL))
                                .then(Commands.literal("confirm").executes(ctx -> confirm(ctx, ResetScope.ALL)))
                                .then(scoped(ResetScope.ALL))
                                .then(scoped(ResetScope.PATHS))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> scoped(ResetScope scope) {
        return Commands.literal(scope.wireName())
                .executes(ctx -> ask(ctx, scope))
                .then(Commands.literal("confirm").executes(ctx -> confirm(ctx, scope)));
    }

    private static String key(ResetScope scope, String suffix) {
        return "command.arffornia.admin.reset." + suffix + (scope == ResetScope.PATHS ? "_paths" : "");
    }

    private static boolean allowed(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player == null ? source.hasPermission(3) : PermissionAPI.getPermission(player, Permissions.ACCOUNT_RESET);
    }

    private static boolean enabled(CommandSourceStack source) {
        if (ServerSecretsConfig.allowAccountReset()) {
            return true;
        }
        source.sendFailure(ServerLang.translatable("command.arffornia.admin.reset.disabled"));
        return false;
    }

    private static int ask(CommandContext<CommandSourceStack> ctx, ResetScope scope) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!enabled(source)) {
            return 0;
        }
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        String name = target.getGameProfile().getName();
        PENDING.put(source.getTextName(), new Request(target.getUUID(), scope, System.currentTimeMillis() + CONFIRM_MILLIS));
        source.sendSuccess(() -> ServerLang.translatable(key(scope, "confirm_prompt"), target.getName())
                .withStyle(ChatFormatting.YELLOW)
                .append(" ")
                .append(ServerLang.translatable("command.arffornia.admin.reset.confirm_button").withStyle(style -> style.withColor(ChatFormatting.RED)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/arffornia admin reset " + name + " " + scope.wireName() + " confirm")))),
                false);
        return 1;
    }

    private static int confirm(CommandContext<CommandSourceStack> ctx, ResetScope scope) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!enabled(source)) {
            return 0;
        }
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        Request pending = PENDING.get(source.getTextName());
        boolean waiting = pending != null && pending.player().equals(target.getUUID()) && pending.expiresAt() >= System.currentTimeMillis();
        if (waiting && pending.scope() != scope) {
            source.sendFailure(ServerLang.translatable("command.arffornia.admin.reset.other_scope", target.getName(), pending.scope().wireName()));
            return 0;
        }
        PENDING.remove(source.getTextName());
        if (!waiting) {
            source.sendFailure(ServerLang.translatable(key(scope, "no_pending"), target.getName()));
            return 0;
        }
        source.sendSuccess(() -> ServerLang.translatable(key(scope, "started"), target.getName()), true);
        CompletableFuture<Boolean> outcome = scope == ResetScope.PATHS ? resetPaths(target) : reset(target);
        outcome.thenAccept(websiteReset -> source.sendSuccess(() -> websiteReset
                ? ServerLang.translatable(key(scope, "done"), target.getName()).withStyle(ChatFormatting.GREEN)
                : ServerLang.translatable(key(scope, "failed"), target.getName()).withStyle(ChatFormatting.RED), true));
        return 1;
    }

    /** The paths only: the website's record, then the game's copy of it with the quests counted so far. */
    public static CompletableFuture<Boolean> resetPaths(ServerPlayer target) {
        MinecraftServer server = target.server;
        UUID uuid = target.getUUID();
        Arffornia.LOGGER.info("Paths reset of {} ({}) to a first join.", target.getGameProfile().getName(), uuid);
        return ProgressionBackends.get().resetProgression(uuid, ResetScope.PATHS).thenApplyAsync(websiteReset -> {
            PathMeeting.forget(uuid);
            if (websiteReset) {
                Quests.forget(server, uuid);
            }
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (websiteReset && online != null) {
                online.sendSystemMessage(ServerLang.translatable("chat.arffornia.admin.reset.notice_paths").withStyle(ChatFormatting.GOLD));
            }
            return websiteReset;
        }, server);
    }

    /**
     * Resets the game side now and asks the website to reset the progression; completes on the server thread with
     * whether the website did. A tutorial in progress is left first, so a plot gives the inventory back as usual.
     */
    public static CompletableFuture<Boolean> reset(ServerPlayer target) {
        MinecraftServer server = target.server;
        UUID uuid = target.getUUID();
        // REPLACED, not LEAVE: leaving the tour with LEAVE starts or resumes first_steps, and a first join runs no tutorial.
        Tutorials.sessionOf(uuid).ifPresent(session -> Tutorials.leave(target, TutorialHooks.LeaveReason.REPLACED));
        PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(uuid));
        target.setData(ModAttachments.TUTORIALS, target.getData(ModAttachments.TUTORIALS).firstJoin());
        long progressionId = target.getData(ModAttachments.ACTIVE_PROGRESSION);
        // Taken out before the call so the sender cannot complete a milestone again behind the reset; back if it fails.
        List<ProgressionEventOutbox.Pending> pending = ProgressionEventOutbox.get(server).takeProgression(progressionId);
        Arffornia.LOGGER.info("Account reset of {} ({}) to a first join, progression {}.", target.getGameProfile().getName(), uuid, progressionId);
        return ProgressionBackends.get().resetProgression(uuid, ResetScope.ALL).thenApplyAsync(websiteReset -> {
            PathMeeting.forget(uuid);
            if (!websiteReset) {
                ProgressionEventOutbox.get(server).restore(pending);
            } else {
                Quests.forget(server, uuid);
                NoyauDeliveries.forget(server, progressionId);
                MilestoneGiftLedger.get(server).forget(progressionId);
            }
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (online != null) {
                Progressions.refreshPlayer(online);
                online.sendSystemMessage(ServerLang.translatable("chat.arffornia.admin.reset.notice").withStyle(ChatFormatting.GOLD));
            }
            return websiteReset;
        }, server);
    }
}
