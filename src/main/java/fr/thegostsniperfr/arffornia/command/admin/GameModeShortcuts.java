package fr.thegostsniperfr.arffornia.command.admin;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import fr.thegostsniperfr.arffornia.mixin.GameModeCommandInvoker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.level.GameType;

import java.util.List;

/** {@code /gm0} to {@code /gm3 [players]}: short forms of {@code /gamemode}, open to whoever may use it. */
public final class GameModeShortcuts {
    private GameModeShortcuts() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNode<CommandSourceStack> gamemode = dispatcher.getRoot().getChild("gamemode");
        for (GameType type : GameType.values()) {
            dispatcher.register(Commands.literal("gm" + type.getId())
                    .requires(gamemode::canUse)
                    .executes(ctx -> GameModeCommandInvoker.arffornia$setMode(ctx, List.of(ctx.getSource().getPlayerOrException()), type))
                    .then(Commands.argument("target", EntityArgument.players())
                            .executes(ctx -> GameModeCommandInvoker.arffornia$setMode(ctx, EntityArgument.getPlayers(ctx, "target"), type))));
        }
    }
}
