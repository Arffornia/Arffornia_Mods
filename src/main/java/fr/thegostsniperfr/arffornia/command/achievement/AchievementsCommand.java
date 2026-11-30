package fr.thegostsniperfr.arffornia.command.achievement;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.achievement.AchievementDef;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.achievement.TriggerEvent;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.util.Permissions;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.Map;
import java.util.Optional;

/**
 * {@code /achievements} opens the Achievements screen; {@code /achievements admin status|grant|revoke|reload|test}
 * (spec 024 Admin tools, permission {@code arffornia.achievements.admin}).
 */
public final class AchievementsCommand {
    private AchievementsCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("achievements")
                .requires(source -> source.getPlayer() == null || PermissionAPI.getPermission(source.getPlayer(), Permissions.ACHIEVEMENTS_VIEW))
                .executes(ctx -> {
                    Achievements.openScreen(ctx.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("admin")
                        .requires(source -> source.hasPermission(2) || source.getPlayer() != null && PermissionAPI.getPermission(source.getPlayer(), Permissions.ACHIEVEMENTS_ADMIN))
                        .then(Commands.literal("status").then(Commands.argument("player", EntityArgument.player()).executes(AchievementsCommand::status)))
                        .then(Commands.literal("reload").executes(ctx -> {
                            Achievements.refreshCatalogue(ctx.getSource().getServer(), true);
                            ctx.getSource().sendSuccess(() -> Component.translatable("command.arffornia.achievements.reload"), true);
                            return 1;
                        }))
                        .then(Commands.literal("grant").then(playerAchievementLevelReason(true)))
                        .then(Commands.literal("revoke").then(playerAchievementLevelReason(false)))
                        .then(Commands.literal("test").then(Commands.argument("achievement", StringArgumentType.string()).suggests(AchievementsCommand::suggest)
                                .executes(AchievementsCommand::test)))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> playerAchievementLevelReason(boolean grant) {
        return Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("achievement", StringArgumentType.string()).suggests(AchievementsCommand::suggest)
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, 10))
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(ctx -> admin(ctx, grant)))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
            CommandContext<CommandSourceStack> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(Achievements.catalogue().achievements().stream().map(a -> "\"" + a.id() + "\""), builder);
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        AchievementState state = player.getData(ModAttachments.ACHIEVEMENTS);
        Map<String, Integer> status = Achievements.status(state);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.arffornia.achievements.status", player.getName(),
                status.get("levels"), status.get("score"), Achievements.catalogue().version()), false);
        return 1;
    }

    private static int admin(CommandContext<CommandSourceStack> ctx, boolean grant) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        String id = StringArgumentType.getString(ctx, "achievement");
        int level = IntegerArgumentType.getInteger(ctx, "level");
        String reason = StringArgumentType.getString(ctx, "reason");
        String actor = ctx.getSource().getTextName();
        CommandSourceStack source = ctx.getSource();
        Achievements.client().admin(grant, player.getUUID(), id, level, actor, reason).thenAcceptAsync(answer -> {
            if (answer.isEmpty()) {
                source.sendFailure(Component.translatable("command.arffornia.achievements.failed"));
                return;
            }
            source.sendSuccess(() -> Component.translatable(grant ? "command.arffornia.achievements.granted" : "command.arffornia.achievements.revoked",
                    answer.get(), player.getName()), true);
        }, source.getServer());
        return 1;
    }

    /** Fires the achievement's trigger for the admin, with its own arguments: a dry check of the engine in a test world. */
    private static int test(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<AchievementDef> def = Achievements.catalogue().find(StringArgumentType.getString(ctx, "achievement"));
        if (def.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("command.arffornia.achievements.unknown").withStyle(ChatFormatting.RED));
            return 0;
        }
        Map<String, Object> args = new java.util.HashMap<>();
        def.get().criteria().entrySet().forEach(e -> {
            if (e.getValue().isJsonPrimitive() && !e.getKey().equals("trigger") && !e.getKey().equals("count")) {
                var value = e.getValue().getAsJsonPrimitive();
                args.put(e.getKey().startsWith("min_") ? e.getKey().substring(4) : e.getKey(),
                        value.isBoolean() ? value.getAsBoolean() : value.isNumber() ? value.getAsNumber() : value.getAsString());
            }
        });
        long amount = def.get().levels().getFirst().target();
        args.putIfAbsent("value", amount);
        Achievements.fire(player, new TriggerEvent(def.get().trigger(), Map.copyOf(args), amount,
                Optional.of(Achievements.pos(player.blockPosition()))), true);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.arffornia.achievements.tested"), false);
        return 1;
    }
}
