package fr.thegostsniperfr.arffornia.station;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** {@code /arffornia station launch [text]} (op 2): a capsule up the tether without a milestone, to test the show. */
public final class TetherCommand {
    public static final int PERMISSION = 2;

    private TetherCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("station")
                .requires(source -> source.hasPermission(PERMISSION))
                .then(Commands.literal("launch")
                        .executes(context -> launch(context, null))
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(context -> launch(context, StringArgumentType.getString(context, "text")))));
    }

    private static int launch(CommandContext<CommandSourceStack> context, String text) {
        CommandSourceStack source = context.getSource();
        if (TetherLaunches.line(source.getServer()).isEmpty()) {
            source.sendFailure(Component.translatable("commands.arffornia.station.launch.no_station", StationConfig.zone().toString()));
            return 0;
        }
        Component label = text == null ? Component.translatable("station.arffornia.capsule.test") : TetherLaunches.raw(text);
        if (!TetherLaunches.offer(new TetherLaunches.Launch("command", language -> label, 0))) {
            source.sendFailure(Component.translatable("commands.arffornia.station.launch.full", TetherLaunches.CAPACITY));
            return 0;
        }
        int waiting = TetherLaunches.waiting().size();
        source.sendSuccess(() -> Component.translatable("commands.arffornia.station.launch.queued", waiting), true);
        return 1;
    }
}
