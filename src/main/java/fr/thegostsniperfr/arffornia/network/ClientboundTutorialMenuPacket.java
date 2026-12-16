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

import java.util.List;

/**
 * The tutorial menu of one player (spec 023 Coming back later), built by the server: the tutorials with their status,
 * the tips log (newest first) and the tip categories. {@code tab} is the tab to open on. {@code leader} names the member
 * who leads the player's plot when that is someone else: only they may go back a step or restart, so the menu greys
 * those buttons out; it is empty when the player may.
 */
public record ClientboundTutorialMenuPacket(List<Row> tutorials, List<Tip> tips, List<Category> categories, String current, boolean inPlot,
                                            String tab, String leader) implements CustomPacketPayload {
    public static final Type<ClientboundTutorialMenuPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_menu"));

    /** @param status a {@code TutorialStatus} serialized name; {@code step} and {@code steps} count from 1 */
    public record Row(String id, Component title, ItemStack icon, float minutes, String status, int step, int steps, boolean isNew, boolean world,
                      boolean preview) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            buf.writeUtf(r.id);
            ComponentSerialization.STREAM_CODEC.encode(buf, r.title);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, r.icon);
            buf.writeFloat(r.minutes);
            buf.writeUtf(r.status);
            buf.writeVarInt(r.step);
            buf.writeVarInt(r.steps);
            buf.writeBoolean(r.isNew);
            buf.writeBoolean(r.world);
            buf.writeBoolean(r.preview);
        }, buf -> new Row(buf.readUtf(), ComponentSerialization.STREAM_CODEC.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readFloat(),
                buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));
    }

    public record Tip(ItemStack icon, Component text, Component hint, String category) {
        static final StreamCodec<RegistryFriendlyByteBuf, Tip> STREAM_CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_STREAM_CODEC, Tip::icon,
                ComponentSerialization.STREAM_CODEC, Tip::text,
                ComponentSerialization.STREAM_CODEC, Tip::hint,
                ByteBufCodecs.STRING_UTF8, Tip::category,
                Tip::new);
    }

    public record Category(String id, boolean on) {
        static final StreamCodec<RegistryFriendlyByteBuf, Category> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Category::id,
                ByteBufCodecs.BOOL, Category::on,
                Category::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundTutorialMenuPacket> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        Row.STREAM_CODEC.apply(ByteBufCodecs.list(256)).encode(buf, p.tutorials);
        Tip.STREAM_CODEC.apply(ByteBufCodecs.list(64)).encode(buf, p.tips);
        Category.STREAM_CODEC.apply(ByteBufCodecs.list(64)).encode(buf, p.categories);
        buf.writeUtf(p.current);
        buf.writeBoolean(p.inPlot);
        buf.writeUtf(p.tab);
        buf.writeUtf(p.leader);
    }, buf -> new ClientboundTutorialMenuPacket(Row.STREAM_CODEC.apply(ByteBufCodecs.list(256)).decode(buf),
            Tip.STREAM_CODEC.apply(ByteBufCodecs.list(64)).decode(buf), Category.STREAM_CODEC.apply(ByteBufCodecs.list(64)).decode(buf),
            buf.readUtf(), buf.readBoolean(), buf.readUtf(), buf.readUtf()));

    public static void handle(ClientboundTutorialMenuPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TutorialClientHooks.sink().menu(packet));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
