package fr.thegostsniperfr.arffornia.command.admin;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.config.ServerSecretsConfig;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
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
 * {@code /arffornia admin reset <player> [confirm]}: a player back to a first join, for testing onboarding on staging.
 * Resets tutorials, tips, tip switches, the welcome card and the website progression (milestones, deliveries, target,
 * stage). Never the inventory, vanilla advancements or the world. Off unless {@code admin.allowAccountReset} is true.
 */
public final class AccountResetCommand {
    private static final long CONFIRM_MILLIS = 30_000;

    /** Who asked (command source name) to the player they named and when the confirmation expires. Server thread only. */
    private static final Map<String, Map.Entry<UUID, Long>> PENDING = new HashMap<>();

    private AccountResetCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("admin")
                .requires(AccountResetCommand::allowed)
                .then(Commands.literal("reset")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(AccountResetCommand::ask)
                                .then(Commands.literal("confirm").executes(AccountResetCommand::confirm))));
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

    private static int ask(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!enabled(source)) {
            return 0;
        }
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        String name = target.getGameProfile().getName();
        PENDING.put(source.getTextName(), Map.entry(target.getUUID(), System.currentTimeMillis() + CONFIRM_MILLIS));
        source.sendSuccess(() -> ServerLang.translatable("command.arffornia.admin.reset.confirm_prompt", target.getName())
                .withStyle(ChatFormatting.YELLOW)
                .append(" ")
                .append(ServerLang.translatable("command.arffornia.admin.reset.confirm_button").withStyle(style -> style.withColor(ChatFormatting.RED)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/arffornia admin reset " + name + " confirm")))),
                false);
        return 1;
    }

    private static int confirm(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!enabled(source)) {
            return 0;
        }
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        Map.Entry<UUID, Long> pending = PENDING.remove(source.getTextName());
        if (pending == null || !pending.getKey().equals(target.getUUID()) || pending.getValue() < System.currentTimeMillis()) {
            source.sendFailure(ServerLang.translatable("command.arffornia.admin.reset.no_pending", target.getName()));
            return 0;
        }
        source.sendSuccess(() -> ServerLang.translatable("command.arffornia.admin.reset.started", target.getName()), true);
        reset(target).thenAccept(websiteReset -> source.sendSuccess(() -> websiteReset
                ? ServerLang.translatable("command.arffornia.admin.reset.done", target.getName()).withStyle(ChatFormatting.GREEN)
                : ServerLang.translatable("command.arffornia.admin.reset.failed", target.getName()).withStyle(ChatFormatting.RED), true));
        return 1;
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
        return ProgressionBackends.get().resetProgression(uuid).thenApplyAsync(websiteReset -> {
            if (!websiteReset) {
                ProgressionEventOutbox.get(server).restore(pending);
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
