package fr.thegostsniperfr.arffornia;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;

import java.nio.file.Path;
import java.util.function.Consumer;

/** World data across a restart, through the game's own storage and a real file: a change not marked for saving is lost. */
public final class WorldRestart {
    private static final String NAME = "restart";

    private WorldRestart() {
    }

    /** Applies {@code change} in a session of its own on the world in {@code folder}; returns what the next session reads. */
    public static <T extends SavedData> T after(Path folder, SavedData.Factory<T> factory, Consumer<T> change) {
        SharedConstants.tryDetectVersion();
        DimensionDataStorage session = open(folder);
        change.accept(session.computeIfAbsent(factory, NAME));
        session.save();
        IOUtilities.waitUntilIOWorkerComplete();
        return open(folder).computeIfAbsent(factory, NAME);
    }

    private static DimensionDataStorage open(Path folder) {
        return new DimensionDataStorage(folder.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
    }
}
