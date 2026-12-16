package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/**
 * The HUD tracker of spec 023: the tutorial and its current step. An empty {@code tutorial} hides the tracker and
 * clears every highlight. {@code waitsOn} is the step's trigger, so the client knows when to report a screen, offer
 * {@code Continue} or end a cinematic.
 */
public record ClientboundTutorialStepPacket(String tutorial, Component title, int step, int total, Component objective,
                                            Optional<Component> hint, ItemStack icon, String waitsOn, boolean inPlot, String leader)
        implements CustomPacketPayload {
    public static final Type<ClientboundTutorialStepPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_step"));

    public static final ClientboundTutorialStepPacket HIDDEN = new ClientboundTutorialStepPacket("", Component.empty(), 0, 0, Component.empty(),
            Optional.empty(), ItemStack.EMPTY, "", false, "");

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTutorialStepPacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.tutorial);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.title);
                buf.writeVarInt(p.step);
                buf.writeVarInt(p.total);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.objective);
                ComponentSerialization.OPTIONAL_STREAM_CODEC.encode(buf, p.hint);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.icon);
                buf.writeUtf(p.waitsOn);
                buf.writeBoolean(p.inPlot);
                buf.writeUtf(p.leader);
            },
            buf -> new ClientboundTutorialStepPacket(buf.readUtf(), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt(),
                    ComponentSerialization.STREAM_CODEC.decode(buf), ComponentSerialization.OPTIONAL_STREAM_CODEC.decode(buf),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readUtf(), buf.readBoolean(), buf.readUtf()));

    public boolean visible() {
        return !tutorial.isEmpty();
    }

    public static void handle(ClientboundTutorialStepPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().step(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
