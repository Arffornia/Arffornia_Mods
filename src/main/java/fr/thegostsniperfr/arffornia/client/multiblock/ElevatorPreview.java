package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * While the player holds the Space Elevator kit and aims at the ground, near or far, draws the finished Elevator there
 * as a ghost (machines plan v2 section 7.3): tinted green when the kit fits, red when it does not; blocks in the way
 * outlined in red through the ground, base cells over nothing in orange, hollows earth will fill in brown, the footprint
 * in the verdict's colour. The action bar says the same in words, with how many blocks are left to clear
 * or, when there are too many, to look elsewhere.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class ElevatorPreview {
    private static final int REFRESH_TICKS = 10;
    private static final int MAX_OUTLINES = 1024;
    /** From how far the ghost shows: a whole site is only seen from a distance. */
    private static final double SIGHT = 64;
    /** How long the server's answer to a click stays in the action bar. */
    private static final int ANSWER_TICKS = 60;
    /** Past this many blocks in the way (underground, in a forest) the player should walk to another place, not dig. */
    static final int MOST_TO_CLEAR = 200;

    private record Site(BlockPos controller, Direction facing) {
    }

    @Nullable
    private static Site cachedSite;
    private static long cachedAt = Long.MIN_VALUE;
    @Nullable
    private static ElevatorSite.Spot cachedSpot;
    private static long quietUntil;
    /** A site shown without the kit in hand, for the screenshot harness. */
    @Nullable
    private static Site pinned;

    private ElevatorPreview() {
    }

    public static void pin(@Nullable BlockPos controller, Direction facing) {
        pinned = controller == null ? null : new Site(controller, facing);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || SpaceElevatorItem.isTourPlot(level)) {
            return;
        }
        Site site = pinned != null ? pinned : aimedSite(minecraft, player);
        if (site == null) {
            return;
        }
        long now = level.getGameTime();
        if (!site.equals(cachedSite) || cachedSpot == null || now - cachedAt >= REFRESH_TICKS || now < cachedAt) {
            cachedSite = site;
            cachedAt = now;
            cachedSpot = ElevatorSite.spot(level, site.controller(), site.facing());
            if (pinned == null && (now >= quietUntil || now < quietUntil - ANSWER_TICKS)) {
                player.displayClientMessage(verdict(cachedSpot, minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK), true);
            }
        }
        RocketClient.ghost(event, cachedSpot.controller(), site.facing(), cachedSpot.check().fits());
        render(event.getPoseStack(), event.getCamera().getPosition(), minecraft, new Site(cachedSpot.controller(), site.facing()), cachedSpot.check());
    }

    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.isUseItem() && level != null) {
            quietUntil = level.getGameTime() + ANSWER_TICKS;
        }
    }

    /** Short: at GUI scale 3 the goal line takes the right third of the row the action bar is on. */
    static Component verdict(ElevatorSite.Spot spot, boolean isInReach) {
        ElevatorSite.Check check = spot.check();
        if (check.blocked().size() > MOST_TO_CLEAR) {
            return line("no_room").withStyle(ChatFormatting.RED);
        }
        if (!check.blocked().isEmpty()) {
            return (check.blocked().size() == 1 ? line("blocked_one") : line("blocked", check.blocked().size())).withStyle(ChatFormatting.RED);
        }
        if (!check.supported()) {
            return line("hollow").withStyle(ChatFormatting.GOLD);
        }
        return (isInReach ? line("place", Component.keybind("key.use")) : line("closer")).withStyle(ChatFormatting.GREEN);
    }

    private static MutableComponent line(String key, Object... args) {
        return Component.translatable("hud.arffornia.elevator_site." + key, args);
    }

    @Nullable
    private static Site aimedSite(Minecraft minecraft, LocalPlayer player) {
        InteractionHand hand = player.getMainHandItem().is(ModBlocks.SPACE_ELEVATOR.get().asItem()) ? InteractionHand.MAIN_HAND
                : player.getOffhandItem().is(ModBlocks.SPACE_ELEVATOR.get().asItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) {
            return null;
        }
        HitResult aimed = minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK ? minecraft.hitResult : player.pick(SIGHT, 1, false);
        if (!(aimed instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        ItemStack stack = player.getItemInHand(hand);
        BlockPlaceContext context = new BlockPlaceContext(player, hand, stack, hit);
        return new Site(context.getClickedPos(), SpaceElevatorItem.facingFor(context));
    }

    private static void render(PoseStack poseStack, Vec3 camera, Minecraft minecraft, Site site, ElevatorSite.Check check) {
        boolean fits = check.fits();
        float red = fits ? 0.4F : 1.0F;
        float green = fits ? 1.0F : 0.3F;
        float blue = fits ? 0.45F : 0.3F;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        AABB whole = AABB.of(ElevatorLayout.footprint(site.controller(), site.facing(), 0));
        AABB footprint = whole.setMaxY(whole.minY + 1).inflate(0.01);
        LevelRenderer.renderLineBox(poseStack, lines, footprint, red, green, blue, 1.0F);
        LevelRenderer.renderLineBox(poseStack, lines, whole, red, green, blue, 0.35F);
        for (BlockPos pos : check.fill()) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(pos).inflate(0.002), 0.72F, 0.5F, 0.3F, 0.6F);
        }
        if (!check.supported()) {
            for (BlockPos pos : check.unsupported()) {
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(pos).inflate(0.002), 1.0F, 0.6F, 0.1F, 1.0F);
            }
        }
        buffers.endBatch(RenderType.lines());
        VertexConsumer seeThrough = buffers.getBuffer(SeeThroughLines.TYPE);
        int outlines = 0;
        for (BlockPos pos : check.blocked()) {
            if (outlines++ >= MAX_OUTLINES) {
                break;
            }
            LevelRenderer.renderLineBox(poseStack, seeThrough, new AABB(pos).inflate(0.002), 1.0F, 0.2F, 0.2F, 0.9F);
        }
        buffers.endBatch(SeeThroughLines.TYPE);
        poseStack.popPose();
    }
}
