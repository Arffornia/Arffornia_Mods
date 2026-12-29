package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A player whose client keeps its own copy of one block entity, from nothing but the packets the server sends and by the
 * rules of the game's client: the copy comes with the chunk or the block, goes with them, and an update for a block
 * entity it does not have is lost.
 */
final class MachineViewer {
    private static final int VIEW_DISTANCE = 3;

    private final BlockPos pos;
    private final EmbeddedChannel channel;
    private final ServerPlayer player;
    private final List<Integer> updateBytes = new ArrayList<>();
    @Nullable
    private BlockEntity copy;

    MachineViewer(GameTestHelper helper, BlockPos pos) {
        this.pos = pos;
        MinecraftServer server = helper.getLevel().getServer();
        ClientInformation client = new ClientInformation("en_us", VIEW_DISTANCE, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, true);
        CommonListenerCookie cookie = new CommonListenerCookie(new GameProfile(UUID.randomUUID(), "viewer" + GameTestIds.next()), 0, client, false, ConnectionType.NEOFORGE);
        player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.CREATIVE);
        goTo(pos.above(4));
    }

    void goTo(BlockPos where) {
        player.teleportTo(player.serverLevel(), where.getX() + 0.5, where.getY(), where.getZ() + 0.5, 0, 0);
    }

    void leave() {
        player.server.getPlayerList().remove(player);
    }

    /** What the client has now, after everything sent so far; null while it has nothing. */
    @Nullable
    BlockEntity look() {
        player.connection.chunkSender.onChunkBatchReceivedByClient(64);
        player.connection.getConnection().flushChannel();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            receive(message);
        }
        return copy;
    }

    /** The size of every update of the block entity so far, without those that came inside a chunk. */
    List<Integer> updateBytes() {
        return updateBytes;
    }

    private void receive(Object packet) {
        switch (packet) {
            case BundlePacket<?> bundle -> bundle.subPackets().forEach(this::receive);
            case ClientboundLevelChunkWithLightPacket chunk when new ChunkPos(chunk.getX(), chunk.getZ()).equals(new ChunkPos(pos)) -> {
                copy = null;
                chunk.getChunkData().getBlockEntitiesTagsConsumer(chunk.getX(), chunk.getZ()).accept((at, type, tag) -> {
                    if (at.equals(pos)) {
                        copy = type.create(pos, player.serverLevel().getBlockState(pos));
                        copy.setLevel(player.serverLevel());
                        if (tag != null) {
                            copy.handleUpdateTag(tag, registries());
                        }
                    }
                });
            }
            case ClientboundForgetLevelChunkPacket gone when gone.pos().equals(new ChunkPos(pos)) -> copy = null;
            case ClientboundBlockUpdatePacket update -> blockChanged(update.getPos(), update.getBlockState());
            case ClientboundSectionBlocksUpdatePacket updates -> updates.runUpdates((at, state) -> blockChanged(at.immutable(), state));
            case ClientboundBlockEntityDataPacket data when data.getPos().equals(pos) -> {
                ClientboundBlockEntityDataPacket received = sent(data);
                if (copy != null && copy.getType() == received.getType()) {
                    copy.onDataPacket(player.connection.getConnection(), received, registries());
                }
            }
            default -> {
            }
        }
    }

    private void blockChanged(BlockPos at, BlockState state) {
        if (!at.equals(pos)) {
            return;
        }
        if (copy != null && copy.getType().isValid(state)) {
            copy.setBlockState(state);
            return;
        }
        copy = state.getBlock() instanceof EntityBlock block ? block.newBlockEntity(pos, state) : null;
        if (copy != null) {
            copy.setLevel(player.serverLevel());
        }
    }

    private ClientboundBlockEntityDataPacket sent(ClientboundBlockEntityDataPacket packet) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries(), ConnectionType.NEOFORGE);
        try {
            ClientboundBlockEntityDataPacket.STREAM_CODEC.encode(buf, packet);
            updateBytes.add(buf.writerIndex());
            return ClientboundBlockEntityDataPacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    private RegistryAccess registries() {
        return player.serverLevel().registryAccess();
    }
}
