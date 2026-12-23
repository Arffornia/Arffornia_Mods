package fr.thegostsniperfr.arffornia.star;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Spike: {@code /arffornia star set <pieces> [teams]} and {@code /arffornia star lift} (one evening). */
public final class StarCommand {
    private StarCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("star").requires(source -> source.hasPermission(2))
                .then(Commands.literal("lift").executes(context -> set(context, StarState.get(context.getSource().getServer()).pieces() + 1, -1)))
                .then(Commands.literal("set").then(Commands.argument("pieces", IntegerArgumentType.integer(0, StarState.TOTAL))
                        .executes(context -> set(context, IntegerArgumentType.getInteger(context, "pieces"), -1))
                        .then(Commands.argument("teams", IntegerArgumentType.integer(0, StarState.MAX_TEAMS))
                                .executes(context -> set(context, IntegerArgumentType.getInteger(context, "pieces"),
                                        IntegerArgumentType.getInteger(context, "teams"))))));
    }

    private static int set(CommandContext<CommandSourceStack> context, int pieces, int teams) {
        StarState state = StarState.get(context.getSource().getServer());
        state.set(context.getSource().getServer(), pieces, teams < 0 ? state.teams() : teams);
        context.getSource().sendSuccess(() -> Component.translatable("commands.arffornia.star.progress", state.pieces(), StarState.TOTAL), true);
        return 1;
    }
}
