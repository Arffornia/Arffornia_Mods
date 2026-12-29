package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/**
 * A client action of a tutorial step or tip ({@code toast}, {@code hud}, {@code highlight}, {@code hologram},
 * {@code scene}, {@code camera_path}, {@code power_on}), named by {@code action}, with its arguments as validated at load. {@code origin} is
 * the plot origin that relative positions start from; empty in the real world. {@link #STEP_DONE} clears what the
 * step drew.
 */
public record ClientboundTutorialActionPacket(String action, String args, Optional<BlockPos> origin) implements CustomPacketPayload {
    public static final Type<ClientboundTutorialActionPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_action"));
    public static final String STEP_DONE = "arffornia:step_done";
    /** Not a file action: {@code player} (a UUID) is in a cinematic for {@code seconds}, so viewers hide their body; 0 shows it again. */
    public static final String CINEMATIC_BODY = "arffornia:cinematic_body";

    /** Not a file action: this player launched the plot's rocket, so their view follows it. */
    public static final String WATCH_LAUNCH = "arffornia:watch_launch";

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTutorialActionPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ClientboundTutorialActionPacket::action,
            ByteBufCodecs.stringUtf8(65536), ClientboundTutorialActionPacket::args,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ClientboundTutorialActionPacket::origin,
            ClientboundTutorialActionPacket::new);

    public static void handle(ClientboundTutorialActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().action(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
