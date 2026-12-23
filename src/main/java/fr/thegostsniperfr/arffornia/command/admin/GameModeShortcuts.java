package fr.thegostsniperfr.arffornia.command.admin;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.level.GameType;

/** {@code /gm0} to {@code /gm3 [players]}: short forms of {@code /gamemode}, open to whoever may use it. */
public final class GameModeShortcuts {
    private GameModeShortcuts() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNode<CommandSourceStack> gamemode = dispatcher.getRoot().getChild("gamemode");
        for (GameType type : GameType.values()) {
            String full = "gamemode " + type.getName();
            dispatcher.register(Commands.literal("gm" + type.getId())
                    .requires(gamemode::canUse)
                    .executes(ctx -> dispatcher.execute(full, ctx.getSource()))
                    .then(Commands.argument("target", EntityArgument.players())
                            .executes(ctx -> dispatcher.execute(full + ctx.getInput().substring(ctx.getNodes().get(1).getRange().getStart() - 1), ctx.getSource()))));
        }
    }
}
