package fr.thegostsniperfr.arffornia.station;

import com.mojang.brigadier.CommandDispatcher;
import fr.thegostsniperfr.arffornia.util.Permissions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;

/**
 * {@code /station}: back to the station (ux-rulebook HUB-08). Not {@code /spawn}, which FTB Essentials registers in
 * the pack and which goes to the world spawn without a warm-up.
 */
public final class StationCommand {
    private StationCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("station")
                .requires(source -> source.getPlayer() != null && PermissionAPI.getPermission(source.getPlayer(), Permissions.STATION_TELEPORT))
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return StationTeleport.start(player) == StationTeleport.Start.STARTED ? 1 : 0;
                }));
    }
}
