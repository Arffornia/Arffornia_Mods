package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.compat.ftbchunks.SiteClaims;
import fr.thegostsniperfr.arffornia.crate.StageKeys;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.station.StationGuards;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Whose land a launch site may stand on. Its blocks are placed without a player, so no other protection sees them. */
public final class SiteLand {
    private SiteLand() {
    }

    /** Why the site of {@code progressionId} may not fill {@code cells}, or empty when it may; {@code asker} is null when it grows by itself. */
    public static Optional<Component> problem(ServerLevel level, long progressionId, @Nullable ServerPlayer asker, Collection<BlockPos> cells) {
        if (asker == null || !StationGuards.mayBuild(asker)) {
            Optional<BlockPos> inZone = cells.stream().filter(cell -> PlacedZones.protects(level, cell)).findFirst();
            if (inZone.isPresent()) {
                return inZone.map(at -> at("chat.arffornia.space_elevator.land_protected", at));
            }
        }
        Set<UUID> builders = new HashSet<>(StageKeys.membersOf(level.getServer(), progressionId));
        level.getServer().getPlayerList().getPlayers().stream().filter(player -> Progressions.activeProgressionOf(player) == progressionId)
                .forEach(mate -> builders.add(mate.getUUID()));
        if (asker != null) {
            builders.add(asker.getUUID());
        }
        return SiteClaims.foreign(level, builders, cells).map(at -> at("chat.arffornia.space_elevator.land_claimed", at));
    }

    private static Component at(String key, BlockPos pos) {
        return Component.translatable(key, pos.getX(), pos.getY(), pos.getZ());
    }
}
