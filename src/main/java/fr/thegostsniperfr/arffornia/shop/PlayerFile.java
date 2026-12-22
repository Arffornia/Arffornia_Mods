package fr.thegostsniperfr.arffornia.shop;

import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.EventHooks;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Saves one player now. On return the file is on the disk; a crash before that leaves the previous file whole. */
@FunctionalInterface
public interface PlayerFile {
    void save(ServerPlayer player) throws IOException;

    /**
     * Writes the file {@code PlayerDataStorage} reads. Its own {@code save} is not used because it only logs a failed
     * write, and a claim must not be sent when it could not be recorded.
     */
    static PlayerFile of(MinecraftServer server) {
        return player -> {
            Path directory = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            Path written = Files.createTempFile(directory, player.getStringUUID() + "-", ".dat");
            try {
                NbtIo.writeCompressed(player.saveWithoutId(new CompoundTag()), written);
                Files.move(written, directory.resolve(player.getStringUUID() + ".dat"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(written);
            }
            // The rename itself survives a power cut only once the directory is flushed. Windows cannot open a directory.
            if (Util.getPlatform() != Util.OS.WINDOWS) {
                try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
                    channel.force(true);
                }
            }
            EventHooks.firePlayerSavingEvent(player, directory.toFile(), player.getStringUUID());
        };
    }
}
