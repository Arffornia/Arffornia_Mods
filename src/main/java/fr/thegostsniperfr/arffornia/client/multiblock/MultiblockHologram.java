package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.BuildProgress;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PartChoice;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Draws the plan of one unformed structure in the world: the lowest unfinished layer as large ghosts, the layers above
 * as small faint ones, wrong blocks outlined in red. It shows while the player holds the Wrench or a block of the plan
 * near the last controller looked at, for a few seconds after, and for a while after a right-click on a controller. A controller set too low shows
 * only where it must go.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MultiblockHologram {
    private static final float NEXT_ALPHA = 0.6F;
    private static final float NEXT_SCALE = 0.8F;
    private static final float LATER_ALPHA = 0.3F;
    private static final float LATER_SCALE = 0.35F;
    private static final int REFRESH_TICKS = 10;
    private static final double NEAR = 8;
    private static final double LABEL_REACH = 6;
    /** Where a label has its natural size. Nearer or farther it is scaled to look the same: a player clicks from three blocks. */
    private static final double LABEL_DISTANCE = 5.5;
    private static final float TEXT_SCALE = 0.02F;
    private static final int TEXT_BACKGROUND = 0xB0101010;
    private static final int TEXT_COLOUR = 0xFFFFFFFF;
    private static final int FAINT_TEXT = 0x10FFFFFF;

    private static final HologramTarget TARGET = new HologramTarget();
    @Nullable
    private static ClientLevel targetLevel;
    @Nullable
    private static MultiblockPlan planned;
    private static Set<Block> plannedBlocks = Set.of();

    private static BlockPos cachedTrigger;
    private static long cachedAt = Long.MIN_VALUE;
    private static List<BlockPlacement> cachedMissing = List.of();
    private static BuildProgress cachedProgress = BuildProgress.COMPLETE;
    private static boolean isReady;
    private static List<Component> cachedSummary = List.of();
    private static Map<BlockPlacement, PartChoice> cachedChoices = Map.of();
    /** A trigger a tutorial step points at (spec 023 {@code hologram}): its ghosts show without the Wrench. */
    @Nullable
    private static BlockPos pinned;

    private MultiblockHologram() {
    }

    public static void pin(@Nullable BlockPos trigger) {
        pinned = trigger;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != targetLevel) {
            targetLevel = level;
            TARGET.clear();
        }
        if (level == null) {
            return;
        }
        if (TARGET.active() != null && level.isLoaded(TARGET.active()) && definition(level, TARGET.active()).isEmpty()) {
            TARGET.clear();
        }
        BlockPos looked = minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && definition(level, hit.getBlockPos()).isPresent() ? Multiblocks.planTrigger(level, hit.getBlockPos()) : null;
        boolean isActiveNear = minecraft.player != null && TARGET.active() != null && level.isLoaded(TARGET.active())
                && isNear(minecraft.player, TARGET.active(), missing(level, TARGET.active()));
        TARGET.look(looked, isActiveNear, level.getGameTime());
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ClientLevel level && definition(level, event.getPos()).isPresent()
                && !(event.getItemStack().getItem() instanceof BlockItem)) {
            TARGET.click(Multiblocks.planTrigger(level, event.getPos()), level.getGameTime());
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        if (pinned != null && level.isLoaded(pinned) && !missing(level, pinned).isEmpty()) {
            render(event.getPoseStack(), event.getCamera(), minecraft, level, player, pinned);
            return;
        }
        BlockPos trigger = TARGET.active();
        if (trigger == null || !level.isLoaded(trigger)) {
            return;
        }
        Optional<MultiblockDefinition> definition = definition(level, trigger);
        if (definition.isEmpty()) {
            return;
        }
        if (isTool(player.getMainHandItem(), definition.get()) || isTool(player.getOffhandItem(), definition.get())) {
            TARGET.hold(level.getGameTime());
        }
        if (TARGET.isShown(level.getGameTime()) && isNear(player, trigger, missing(level, trigger))) {
            render(event.getPoseStack(), event.getCamera(), minecraft, level, player, trigger);
        }
    }

    private static Optional<MultiblockDefinition> definition(ClientLevel level, BlockPos pos) {
        return MultiblockDefinitions.forTrigger(level, level.getBlockState(pos).getBlock());
    }

    private static boolean isTool(ItemStack stack, MultiblockDefinition definition) {
        if (stack.is(ModItems.WRENCH.get())) {
            return true;
        }
        plan(definition);
        return stack.getItem() instanceof BlockItem item && plannedBlocks.contains(item.getBlock());
    }

    private static MultiblockPlan plan(MultiblockDefinition definition) {
        if (planned == null || planned.definition() != definition) {
            planned = MultiblockPlan.of(definition);
            plannedBlocks = planned.accepted();
        }
        return planned;
    }

    private static boolean isNear(LocalPlayer player, BlockPos trigger, List<BlockPlacement> missing) {
        Vec3 eye = player.getEyePosition();
        return trigger.closerToCenterThan(eye, NEAR) || missing.stream().anyMatch(placement -> placement.pos().closerToCenterThan(eye, NEAR));
    }

    private static List<BlockPlacement> missing(ClientLevel level, BlockPos trigger) {
        long now = level.getGameTime();
        if (!trigger.equals(cachedTrigger) || now - cachedAt >= REFRESH_TICKS || now < cachedAt) {
            cachedTrigger = trigger;
            cachedAt = now;
            cachedMissing = List.of();
            cachedProgress = BuildProgress.COMPLETE;
            isReady = false;
            cachedSummary = List.of();
            cachedChoices = Map.of();
            definition(level, trigger).ifPresent(definition -> {
                cachedMissing = definition.shape().missing(level, trigger, Multiblocks.planFacing(level.getBlockState(trigger)));
                cachedProgress = BuildProgress.of(level, trigger, cachedMissing, plan(definition));
                isReady = definition.shape().match(level, trigger).isPresent();
                cachedSummary = summary(definition, cachedProgress);
                cachedChoices = Stream.concat(cachedProgress.next().stream(), cachedProgress.wrong().stream()).distinct().collect(Collectors.toMap(
                        Function.identity(), placement -> definition.shape().choice(placement.state(), placement.pos().getY() - trigger.getY())));
            });
        }
        return cachedMissing;
    }

    private static void render(PoseStack poseStack, Camera camera, Minecraft minecraft, ClientLevel level, LocalPlayer player, BlockPos trigger) {
        Optional<MultiblockDefinition> definition = definition(level, trigger);
        if (definition.isEmpty()) {
            return;
        }
        BuildProgress progress = cachedProgress;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Vec3 origin = camera.getPosition();
        poseStack.pushPose();
        poseStack.translate(-origin.x, -origin.y, -origin.z);
        if (progress.buried() > 0) {
            raised(poseStack, minecraft, buffers, new BlockPlacement(trigger.above(progress.buried()), level.getBlockState(trigger)));
            label(poseStack, camera, minecraft.font, buffers, Vec3.atCenterOf(trigger), cachedSummary);
        } else {
            Optional<BlockPlacement> aimed = aimed(progress, player, minecraft.hitResult);
            ghosts(poseStack, minecraft, buffers, progress.next(), NEXT_SCALE, NEXT_ALPHA);
            ghosts(poseStack, minecraft, buffers, progress.later(), LATER_SCALE, LATER_ALPHA);
            outlines(poseStack, buffers, progress, aimed.orElse(null), player);
            label(poseStack, camera, minecraft.font, buffers, Vec3.atCenterOf(trigger).add(0, 1.1, 0), cachedSummary);
            aimed.ifPresent(placement -> label(poseStack, camera, minecraft.font, buffers, Vec3.atCenterOf(placement.pos()).add(0, 0.35, 0),
                    describe(placement, progress.wrong().contains(placement))));
        }
        poseStack.popPose();
    }

    private static void raised(PoseStack poseStack, Minecraft minecraft, MultiBufferSource.BufferSource buffers, BlockPlacement controller) {
        ghosts(poseStack, minecraft, buffers, List.of(controller), NEXT_SCALE, NEXT_ALPHA);
        LevelRenderer.renderLineBox(poseStack, buffers.getBuffer(RenderType.lines()), new AABB(controller.pos()).deflate(0.06), 1.0F, 1.0F, 1.0F, 1.0F);
        buffers.endBatch(RenderType.lines());
    }

    private static void ghosts(PoseStack poseStack, Minecraft minecraft, MultiBufferSource.BufferSource buffers, List<BlockPlacement> placements,
                               float scale, float alpha) {
        BlockRenderDispatcher dispatcher = minecraft.getBlockRenderer();
        VertexConsumer ghosts = new GhostVertexConsumer(buffers.getBuffer(Sheets.translucentCullBlockSheet()), alpha);
        RandomSource random = RandomSource.create();
        for (BlockPlacement placement : placements) {
            BlockPos pos = placement.pos();
            poseStack.pushPose();
            poseStack.translate(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-0.5, -0.5, -0.5);
            BakedModel model = dispatcher.getBlockModel(placement.state());
            for (RenderType renderType : model.getRenderTypes(placement.state(), random, ModelData.EMPTY)) {
                dispatcher.getModelRenderer().renderModel(poseStack.last(), ghosts, placement.state(), model, 1.0F, 1.0F, 1.0F,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, renderType);
            }
            poseStack.popPose();
        }
        buffers.endBatch(Sheets.translucentCullBlockSheet());
    }

    /** Red: another block stands there. White: the block in hand goes there. Blue: the part under the crosshair can move or be swapped. */
    private static void outlines(PoseStack poseStack, MultiBufferSource.BufferSource buffers, BuildProgress progress,
                                 @Nullable BlockPlacement aimed, LocalPlayer player) {
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPlacement placement : progress.wrong()) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(placement.pos()).inflate(0.002), 1.0F, 0.2F, 0.2F, 1.0F);
        }
        Block held = player.getMainHandItem().getItem() instanceof BlockItem item ? item.getBlock() : Blocks.AIR;
        for (BlockPlacement placement : progress.next()) {
            PartChoice choice = choice(placement);
            AABB box = new AABB(placement.pos()).deflate(0.06);
            if (placement.state().is(held) || choice.accepts(held)) {
                LevelRenderer.renderLineBox(poseStack, lines, box, 1.0F, 1.0F, 1.0F, 1.0F);
            } else if (placement == aimed && !choice.isFixed()) {
                LevelRenderer.renderLineBox(poseStack, lines, box, 0.35F, 0.65F, 1.0F, 1.0F);
            }
        }
        buffers.endBatch(RenderType.lines());
    }

    private static PartChoice choice(BlockPlacement placement) {
        return cachedChoices.getOrDefault(placement, PartChoice.FIXED);
    }

    private static List<Component> summary(MultiblockDefinition definition, BuildProgress progress) {
        if (isReady) {
            return List.of(Component.translatable("gui.arffornia.plan.ready", definition.trigger().getName()).withStyle(ChatFormatting.GREEN));
        }
        if (progress.isComplete()) {
            return List.of();
        }
        if (progress.buried() > 0) {
            Component tooLow = Component.translatable("gui.arffornia.plan.buried").withStyle(ChatFormatting.GOLD);
            return List.of(tooLow, plan(definition).support().<Component>map(support -> Component.translatable("gui.arffornia.plan.below", support.getName()))
                    .orElseGet(() -> Component.translatable("gui.arffornia.plan.raise", progress.buried())));
        }
        List<Component> lines = new ArrayList<>();
        int toReplace = (int) progress.wrong().stream().filter(placement -> !placement.state().isAir()).count();
        if (!progress.next().isEmpty()) {
            lines.add(Component.translatable("gui.arffornia.plan.left", progress.next().size(), progress.toPlace() + toReplace));
        }
        if (!progress.wrong().isEmpty()) {
            lines.add((progress.wrong().size() == 1 && toReplace == 1
                    ? Component.translatable("gui.arffornia.plan.wrong_one", progress.wrong().getFirst().state().getBlock().getName())
                    : Component.translatable("gui.arffornia.plan.wrong", progress.wrong().size())).withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    private static List<Component> describe(BlockPlacement placement, boolean isWrong) {
        if (placement.state().isAir()) {
            return List.of(Component.translatable("gui.arffornia.plan.clear").withStyle(ChatFormatting.RED));
        }
        Component name = placement.state().getBlock().getName();
        List<Component> lines = new ArrayList<>();
        lines.add(isWrong ? Component.translatable("gui.arffornia.plan.replace", name).withStyle(ChatFormatting.RED) : name);
        lines.addAll(choice(placement).lines());
        return lines;
    }

    /** The ghost or wrong block under the crosshair, unless a real block hides it. */
    private static Optional<BlockPlacement> aimed(BuildProgress progress, LocalPlayer player, @Nullable HitResult hit) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1.0F).scale(LABEL_REACH));
        double nearest = hit != null && hit.getType() != HitResult.Type.MISS ? hit.getLocation().distanceTo(from) + 0.01 : LABEL_REACH;
        BlockPlacement aimed = null;
        for (List<BlockPlacement> placements : List.of(progress.next(), progress.wrong())) {
            for (BlockPlacement placement : placements) {
                Optional<Vec3> entry = new AABB(placement.pos()).clip(from, to);
                if (entry.isPresent() && entry.get().distanceTo(from) <= nearest) {
                    nearest = entry.get().distanceTo(from);
                    aimed = placement;
                }
            }
        }
        return Optional.ofNullable(aimed);
    }

    private static void label(PoseStack poseStack, Camera camera, Font font, MultiBufferSource.BufferSource buffers, Vec3 at, List<Component> lines) {
        if (lines.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(at.x, at.y, at.z);
        poseStack.mulPose(camera.rotation());
        float scale = (float) (TEXT_SCALE * at.distanceTo(camera.getPosition()) / LABEL_DISTANCE);
        poseStack.scale(scale, -scale, scale);
        int y = -lines.size() * (font.lineHeight + 1);
        // The font draws a line's background after its letters, so the letters come again on top.
        for (int[] pass : new int[][]{{FAINT_TEXT, TEXT_BACKGROUND}, {TEXT_COLOUR, 0}}) {
            int lineY = y;
            for (Component line : lines) {
                font.drawInBatch(line, -font.width(line) / 2.0F, lineY, pass[0], false, poseStack.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH,
                        pass[1], LightTexture.FULL_BRIGHT);
                lineY += font.lineHeight + 1;
            }
            buffers.endBatch();
        }
        poseStack.popPose();
    }
}
