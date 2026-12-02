package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.progression.Stages;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;

import java.util.Locale;
import java.util.Optional;

/**
 * What a pylon does in its ring (spec 022), chosen on the pylon screen. Each role opens at a stage of the progression
 * the pylon belongs to.
 */
public enum PylonRole {
    GUIDE(8), BOOSTER(8), FOCUS(9), COOLER(10);

    public static final StreamCodec<ByteBuf, PylonRole> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(PylonRole::byOrdinal, PylonRole::ordinal);

    private final int stage;

    PylonRole(int stage) {
        this.stage = stage;
    }

    public int stage() {
        return stage;
    }

    public boolean isUnlocked(MinecraftServer server, long progressionId) {
        return Stages.isUnlocked(server, progressionId, Optional.of(Stages.stage(stage)));
    }

    public String translationKey() {
        return "gui.arffornia.pylon.role." + name().toLowerCase(Locale.ROOT);
    }

    public static PylonRole byOrdinal(int ordinal) {
        PylonRole[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : GUIDE;
    }
}
