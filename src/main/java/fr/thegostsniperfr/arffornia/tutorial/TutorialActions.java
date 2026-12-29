package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.network.chat.Component;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** Runs a step's actions: the server ones here, the client ones through {@link TutorialHooks#clientAction}. */
final class TutorialActions {
    static final String TITLE_FONT = "display/o16";
    static final String SUBTITLE_FONT = "body/o8";

    /** Actions that change the plot itself: run once for the party, not once per member. */
    private static final Set<String> ONCE = Set.of("set_block", "launch_tower", "stock");

    private TutorialActions() {
    }

    static void run(List<TutorialAction> actions, @Nullable TutorialSession session, List<ServerPlayer> players) {
        run(actions, session, players, null);
    }

    /** Runs only the actions whose type is in {@code only}, or all of them when it is null. */
    static void run(List<TutorialAction> actions, @Nullable TutorialSession session, List<ServerPlayer> players, @Nullable Set<String> only) {
        for (TutorialAction action : actions) {
            if (only != null && !only.contains(action.type())) {
                continue;
            }
            if (session != null && TutorialRoute.isStop(action)) {
                continue;
            }
            TutorialFormat.Action spec = TutorialFormat.ACTIONS.get(action.type());
            try {
                if (spec.client()) {
                    players.forEach(player -> Tutorials.hooks().forEach(h -> h.clientAction(player, session, action)));
                } else if (ONCE.contains(action.type())) {
                    if (session != null && session.plot() != null) {
                        runOnce(action, session, session.plot(), players.size());
                    }
                } else {
                    players.forEach(player -> runFor(action, session, player));
                }
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Tutorial action {} failed: {}", action, e.toString());
            }
        }
    }

    private static void runOnce(TutorialAction action, TutorialSession session, TutorialSpaces.Plot plot, int members) {
        if ("launch_tower".equals(action.type())) {
            boolean leaves = plot.tower().map(tower -> PlotLandmark.launch(plot.level(), tower)).orElse(false);
            if (leaves && session.launcher != null) {
                TutorialUi.watchLaunch(session.launcher);
            }
            return;
        }
        if ("stock".equals(action.type())) {
            session.stock.put(plot.level(), at(plot.origin(), action.args().getAsJsonArray("pos")), BuiltInRegistries.ITEM.get(ResourceLocation.parse(action.string("item"))),
                    action.integer("count", 1), members);
            return;
        }
        if ("set_block".equals(action.type())) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(action.string("block")));
            plot.level().setBlockAndUpdate(at(plot.origin(), action.args().getAsJsonArray("pos")), block == null ? Blocks.AIR.defaultBlockState() : block.defaultBlockState());
        }
    }

    private static void closeScreen(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
    }

    private static void runFor(TutorialAction action, @Nullable TutorialSession session, ServerPlayer player) {
        String language = player.clientInformation().language();
        switch (action.type()) {
            case "message" -> player.sendSystemMessage(text(action.args().get("text")).render(language));
            case "close_screen" -> closeScreen(player);
            case "title" -> {
                // A title is drawn behind the open screen, so a machine left open would hide it.
                closeScreen(player);
                player.connection.send(new ClientboundSetTitleTextPacket(inOurFont(text(action.args().get("text")).render(language), TITLE_FONT)));
                if (action.args().has("subtitle")) {
                    player.connection.send(new ClientboundSetSubtitleTextPacket(inOurFont(text(action.args().get("subtitle")).render(language), SUBTITLE_FONT)));
                }
            }
            case "sound" -> {
                Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(ResourceLocation.parse(action.string("id"))));
                float volume = action.args().has("volume") ? action.args().get("volume").getAsFloat() : 1f;
                float pitch = action.args().has("pitch") ? action.args().get("pitch").getAsFloat() : 1f;
                player.connection.send(new ClientboundSoundPacket(sound, SoundSource.MASTER, player.getX(), player.getY(), player.getZ(), volume, pitch,
                        player.getRandom().nextLong()));
            }
            case "particles" -> {
                ParticleOptions particle = action.args().has("item") ? new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(action.string("item")))))
                        : BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.parse(action.string("id"))) instanceof SimpleParticleType simple ? simple : null;
                if (particle != null) {
                    BlockPos origin = session == null ? null : session.origin();
                    double x = player.getX();
                    double y = player.getY() + 1;
                    double z = player.getZ();
                    if (action.args().has("pos") && origin != null) {
                        BlockPos pos = at(origin, action.args().getAsJsonArray("pos"));
                        x = pos.getX() + 0.5;
                        y = pos.getY() + 0.5;
                        z = pos.getZ() + 0.5;
                    }
                    ((ServerLevel) player.level()).sendParticles(player, particle, true, x, y, z, action.integer("count", 20), 0.4, 0.4, 0.4, 0.02);
                }
            }
            case "give" -> {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(action.string("item")));
                int count = action.integer("count", 1);
                while (count > 0) {
                    int size = Math.min(count, item.getDefaultMaxStackSize());
                    player.getInventory().placeItemBackInInventory(new ItemStack(item, size));
                    count -= size;
                }
            }
            case "clear" -> {
                if (action.args().has("item")) {
                    Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(action.string("item")));
                    player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), -1, player.inventoryMenu.getCraftSlots());
                } else {
                    player.getInventory().clearContent();
                }
            }
            case "teleport" -> {
                if (session != null && session.plot() != null) {
                    BlockPos pos = at(session.plot().origin(), action.args().getAsJsonArray("pos"));
                    float yaw = action.args().has("yaw") ? action.args().get("yaw").getAsFloat() : player.getYRot();
                    float pitch = action.args().has("pitch") ? action.args().get("pitch").getAsFloat() : player.getXRot();
                    player.teleportTo(session.plot().level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, pitch);
                }
            }
            default -> Arffornia.LOGGER.warn("Tutorial action {} has no server side", action.type());
        }
    }

    static BlockPos at(BlockPos origin, JsonArray pos) {
        return origin.offset(pos.get(0).getAsInt(), pos.get(1).getAsInt(), pos.get(2).getAsInt());
    }

    static TutorialText text(JsonElement element) {
        try {
            return TutorialParser.text(element, "text");
        } catch (TutorialFormatException e) {
            throw new IllegalStateException("validated at load: " + e.getMessage(), e);
        }
    }

    private static Component inOurFont(Component text, String font) {
        return Component.empty().withStyle(style -> style.withFont(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, font))).append(text);
    }
}
