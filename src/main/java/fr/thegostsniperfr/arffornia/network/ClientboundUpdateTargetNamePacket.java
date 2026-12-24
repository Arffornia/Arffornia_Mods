package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The HUD's goal line. A milestone name is a {@link Component} so the server can send either a literal name (website
 * data) or a translation key for a fallback; the client renders it in its own language.
 *
 * @param hasSite the team has a launch site somewhere, also where this client has no chunk of it
 */
public record ClientboundUpdateTargetNamePacket(Kind kind, Component targetName, boolean hasSite) implements CustomPacketPayload {
    public enum Kind {
        MILESTONE,
        /** The team has no open target: the line asks to choose one and shows the graph's key. */
        CHOOSE,
        /** In a tutorial plot between two targets: its own panel says what to do. */
        TOUR,
        /** The lesson the next goals need, before the goal itself: the line says how to open it and how to put it off. */
        LESSON,
        /** The stage has its milestones and only waits for its Noyau module: that comes before one more milestone. */
        MODULE
    }

    public static final Type<ClientboundUpdateTargetNamePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "update_target_name")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundUpdateTargetNamePacket> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Kind.class), ClientboundUpdateTargetNamePacket::kind,
            ComponentSerialization.STREAM_CODEC, ClientboundUpdateTargetNamePacket::targetName,
            ByteBufCodecs.BOOL, ClientboundUpdateTargetNamePacket::hasSite,
            ClientboundUpdateTargetNamePacket::new
    );

    public static ClientboundUpdateTargetNamePacket milestone(Component name) {
        return new ClientboundUpdateTargetNamePacket(Kind.MILESTONE, name, false);
    }

    public static ClientboundUpdateTargetNamePacket choose() {
        return new ClientboundUpdateTargetNamePacket(Kind.CHOOSE, Component.translatable("hud.arffornia.target.choose"), false);
    }

    public static ClientboundUpdateTargetNamePacket module() {
        return new ClientboundUpdateTargetNamePacket(Kind.MODULE, Component.translatable("hud.arffornia.target.module"), false);
    }

    public static ClientboundUpdateTargetNamePacket tour() {
        return plot(Component.translatable("hud.arffornia.target.tour"));
    }

    public static ClientboundUpdateTargetNamePacket plot(Component tutorial) {
        return new ClientboundUpdateTargetNamePacket(Kind.TOUR, tutorial, false);
    }

    public static ClientboundUpdateTargetNamePacket lesson(Component title) {
        return new ClientboundUpdateTargetNamePacket(Kind.LESSON, title, false);
    }

    public ClientboundUpdateTargetNamePacket withSite(boolean hasSite) {
        return new ClientboundUpdateTargetNamePacket(kind, targetName, hasSite);
    }

    public static void handle(final ClientboundUpdateTargetNamePacket packet, final IPayloadContext context) {
        context.enqueueWork(() -> SyncedProgressionState.setGoal(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
