package fr.thegostsniperfr.arffornia.scene;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Pair;
import fr.thegostsniperfr.arffornia.config.CosmeticsConfig;
import fr.thegostsniperfr.arffornia.cosmetic.Cosmetics;
import fr.thegostsniperfr.arffornia.cosmetic.Outfit;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** The hat and the pet on other players in every pose, on the player who looks, then twenty players at once for the frame times. */
public final class CosmeticsScene {
    public static final String SCENE = "cosmetics", FPS_SCENE = "cosmetics_fps";
    /** The player's own body, from in front. */
    public static final String SELF = "cosmetics_self";
    /** With the client setting that hides the others' cosmetics. */
    public static final String OTHERS_HIDDEN = "cosmetics_others_hidden";
    static final Outfit BOTH = Outfit.NONE.with(Outfit.HARD_HAT).with(Outfit.ROBOT_FOX);
    private static final int CROWD = 20;

    private CosmeticsScene() {
    }

    private static ServerPlayer actor(ServerLevel level, String name, Vec3 feet, float yaw) {
        MinecraftServer server = level.getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name), false);
        ServerPlayer actor = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, actor, cookie);
        stand(actor, feet, yaw);
        return actor;
    }

    private static void stand(ServerPlayer actor, Vec3 feet, float yaw) {
        if (actor.isSleeping()) {
            actor.stopSleepInBed(true, true);
        }
        actor.stopFallFlying();
        actor.setInvisible(false);
        actor.setPose(Pose.STANDING);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            actor.setItemSlot(slot, ItemStack.EMPTY);
        }
        actor.teleportTo(actor.serverLevel(), feet.x, feet.y, feet.z, yaw, 0);
        actor.setYHeadRot(yaw);
        actor.setYBodyRot(yaw);
    }

    static List<Shot> build(ServerLevel level, ServerPlayer viewer, BlockPos origin) {
        CosmeticsConfig.ENABLED.set(true);
        Vec3 one = Vec3.atBottomCenterOf(origin), two = one.add(1.8, 0, 0.6);
        // from behind, so the pet stops there and not between the player and the camera
        ServerPlayer first = actor(level, "Mila", one.add(-5, 0, -7), 0), second = actor(level, "Basile", one.add(60, 0, 0), 0);
        Cosmetics.tryOn(first, BOTH);
        Cosmetics.tryOn(second, BOTH);
        Cosmetics.tryOn(viewer, BOTH);
        List<Shot> shots = new ArrayList<>();
        Vec3 head = one.add(0, 1.3, 0);
        shots.add(shot("cosmetics_front", one.add(0.6, 1.9, 3), head, actor -> { }, first, one));
        shots.add(shot("cosmetics_side", one.add(3.2, 1.7, -0.4), one.add(0, 1.1, -0.6), actor -> { }, first, one));
        shots.add(shot("cosmetics_back", one.add(1.6, 2.2, -4), one.add(0, 0.9, 0), actor -> { }, first, one));
        shots.add(shot("cosmetics_hat_close", one.add(0.9, 2.2, 1.3), one.add(0, 1.75, 0), actor -> { }, first, one));
        shots.add(shot("cosmetics_pet_close", one.add(-3, 1.1, 0.6), one.add(-0.8, 0.4, -1.1), actor -> { }, first, one));
        shots.add(shot("cosmetics_sneaking", one.add(3, 1.6, 0.8), one.add(0, 1, -0.5), actor -> actor.setPose(Pose.CROUCHING), first, one));
        shots.add(shot("cosmetics_helmet_no_hat", one.add(-1.2, 1.9, 2.8), head, actor -> {
            Cosmetics.tryOn(actor, Outfit.NONE);
            wear(actor, EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
            wear(actor, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
        }, first, one));
        shots.add(shot("cosmetics_helmet", one.add(-1.2, 1.9, 2.8), head, actor -> {
            wear(actor, EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
            wear(actor, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
        }, first, one));
        shots.add(shot("cosmetics_pumpkin", one.add(-1.2, 1.9, 2.8), head, actor -> wear(actor, EquipmentSlot.HEAD, Items.CARVED_PUMPKIN), first, one));
        // Mekanism draws it with a model of its own
        shots.add(shot("cosmetics_modelled_helmet", one.add(-1.2, 1.9, 2.8), head,
                actor -> wear(actor, EquipmentSlot.HEAD, BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:scuba_mask"))), first, one));
        shots.add(shot("cosmetics_swimming", one.add(3, 1.6, 1.6), one.add(0, 0.4, 0), actor -> actor.setPose(Pose.SWIMMING), first, one));
        shots.add(shot("cosmetics_gliding", one.add(3, 2.6, 2.4), one.add(0, 1.4, 0), actor -> {
            wear(actor, EquipmentSlot.CHEST, Items.ELYTRA);
            actor.teleportTo(level, one.x, one.y + 1, one.z, 0, 0);
            actor.startFallFlying();
            actor.setPose(Pose.FALL_FLYING);
        }, first, one));
        BlockPos bed = origin.offset(0, 0, 0);
        shots.add(shot("cosmetics_sleeping", one.add(2.2, 2.2, 1.2), one.add(0, 0.6, -0.4), actor -> {
            level.setBlockAndUpdate(bed, Blocks.ORANGE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
            level.setBlock(bed.north(), Blocks.ORANGE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT), 2);
            actor.startSleeping(bed);
        }, first, one));
        shots.add(shot("cosmetics_invisible", one.add(0.6, 1.9, 3), head, actor -> {
            level.setBlock(bed, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(bed.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            wear(actor, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
            actor.setInvisible(true);
        }, first, one));
        shots.add(shot("cosmetics_two_players", one.add(1.1, 1.9, 4.2), one.add(0.9, 1, 0), actor -> {
            stand(second, two, -20);
            showEquipment(second);
        }, first, one));
        shots.add(shot(OTHERS_HIDDEN, one.add(1.1, 1.9, 4.2), one.add(0.9, 1, 0), actor -> {
            wear(second, EquipmentSlot.HEAD, Items.IRON_HELMET);
            showEquipment(second);
        }, first, one));
        Vec3 own = one.add(0, 0, 40);
        shots.add(shot(SELF + "_third_person", own.add(0, 1.62, 0), own.add(0, 1.4, 8), actor -> {
            viewer.getAbilities().flying = false;
            viewer.onUpdateAbilities();
        }, first, one));
        shots.add(shot("cosmetics_first_person", own.add(0, 1.62, 0), own.add(0, 1, 8), actor -> { }, first, one));
        shots.add(shot("cosmetics_switched_off", one.add(1.1, 1.9, 4.2), one.add(0.9, 1, 0), actor -> {
            stand(second, one.add(300, 0, 0), 0);
            CosmeticsConfig.ENABLED.set(false);
        }, first, one));
        // the client saw this one dressed, and no packet undressed them: they were out of sight
        shots.add(shot("cosmetics_back_after_switch_off", one.add(1.1, 1.9, 4.2), one.add(0.9, 1, 0), actor -> stand(second, two, -20), first, one));
        return shots;
    }

    /** The same twenty players bare, then with a hat and a pet each. */
    static List<Shot> crowd(ServerLevel level, BlockPos origin) {
        CosmeticsConfig.ENABLED.set(true);
        Vec3 corner = Vec3.atBottomCenterOf(origin);
        List<ServerPlayer> crowd = new ArrayList<>();
        for (int i = 0; i < CROWD; i++) {
            crowd.add(actor(level, "Player" + i, corner.add(i % 5 * 2.5, 0, -(i / 5) * 3), 0));
        }
        Vec3 eye = corner.add(5, 4.5, 8), target = corner.add(5, 0.8, -4);
        List<Shot> shots = new ArrayList<>();
        // twice each, in turn: a drift of the machine would show as a gap between two shots of the same outfit
        for (int round = 1; round <= 2; round++) {
            shots.add(crowdShot("cosmetics_20_bare_" + round, eye, target, crowd, Outfit.NONE));
            shots.add(crowdShot("cosmetics_20_hats_" + round, eye, target, crowd, Outfit.NONE.with(Outfit.HARD_HAT)));
            shots.add(crowdShot("cosmetics_20_both_" + round, eye, target, crowd, BOTH));
        }
        return shots;
    }

    private static Shot crowdShot(String name, Vec3 eye, Vec3 target, List<ServerPlayer> crowd, Outfit outfit) {
        return new Shot(name + Shot.FPS_SUFFIX, eye, target, Optional.empty(), server -> true, server -> crowd.forEach(actor -> Cosmetics.tryOn(actor, outfit)), false);
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, Consumer<ServerPlayer> pose, ServerPlayer actor, Vec3 feet) {
        return new Shot(name, eye, target, Optional.empty(), server -> true, server -> {
            stand(actor, feet, 0);
            Cosmetics.tryOn(actor, BOTH);
            pose.accept(actor);
            showEquipment(actor);
        }, false);
    }

    /** No connection ticks these players, so the server never sends what they put on. */
    private static void showEquipment(ServerPlayer actor) {
        actor.serverLevel().getChunkSource().broadcast(actor, new ClientboundSetEquipmentPacket(actor.getId(),
                Arrays.stream(EquipmentSlot.values()).filter(actor::canUseSlot).map(slot -> Pair.of(slot, actor.getItemBySlot(slot).copy())).toList()));
    }

    private static void wear(ServerPlayer actor, EquipmentSlot slot, Item item) {
        actor.setItemSlot(slot, new ItemStack(item));
    }
}
