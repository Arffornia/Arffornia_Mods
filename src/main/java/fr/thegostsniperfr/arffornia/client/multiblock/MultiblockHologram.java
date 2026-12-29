package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.guide.PinnedList;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.BuildProgress;
import fr.thegostsniperfr.arffornia.multiblock.BuildStep;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.Formation;
import fr.thegostsniperfr.arffornia.multiblock.GuidedBuild;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PlanGrid;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PartChoice;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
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
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Draws the plan of one unformed structure in the world: the lowest unfinished layer as large ghosts, the layers above
 * as small faint ones, wrong blocks outlined in red, the next block to place in white, and a {@link BuildSign} over it all. It shows while the player holds the Wrench or a block of the plan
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
    /** Ghosts and outlines show up to here from the structure; farther away, up to {@link #SIGN_REACH}, only its sign. */
    private static final double GHOST_REACH = BuildSign.Reach.MIDDLE_BLOCKS;
    private static final double SIGN_REACH = 24;
    private static final double AIM_REACH = 6;
    private static final int FORMED_TICKS = 200;
    /** How far over the top of the blocks the sign's lower edge sits; a finished machine's model rises above its blocks. */
    private static final double SIGN_LIFT = 0.35;
    private static final double FORMED_SIGN_LIFT = 0.95;
    /** The key hint stands right over vanilla's hearts and item name. */
    private static final int HINT_BOTTOM = 60;
    private static final int AIM_GAP = 3;
    /** The outline of the next block where the machine hides it. */
    private static final float HIDDEN_ALPHA = 0.55F;
    /** Lifts the hint over an action bar message, for as long as vanilla shows one. */
    private static final int MESSAGE_H = 16;
    private static final int MESSAGE_TICKS = 60;
    /** A machine this far out of the window, in windows, loses its sign instead of leaving it at the edge. */
    private static final float OUT_OF_VIEW = 0.2F;
    private static final int LISTING_TICKS = 5;
    private static final List<String> DRIVES = List.of("firebox", "energy_input_port", "kinetic_input_port");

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
    private static AABB cachedBounds = new AABB(BlockPos.ZERO);
    private static List<BuildSign.Part> cachedParts = List.of();
    @Nullable
    private static BuildSign.Content cachedSign;
    @Nullable
    private static BlockPlacement cachedNext;
    private static ItemStack cachedHeld = ItemStack.EMPTY;
    @Nullable
    private static BuildSign.Laid laidSign;
    @Nullable
    private static BlockPlacement laidAimAt;
    @Nullable
    private static BuildSign.LaidAim laidAim;
    private static long messageUntil = Long.MIN_VALUE;
    private static long listedUntil = Long.MIN_VALUE;
    /** The last structure seen complete: when its controller turns into the machine, the sign says how to feed it. */
    @Nullable
    private static Complete complete;
    private static long formedUntil = Long.MIN_VALUE;
    /** What to draw over the world in this frame's HUD. */
    @Nullable
    private static Overlay overlay;
    /** Whether this frame drew an overlay: the HUD asks after {@link #overlay} is taken. */
    private static boolean isSignShown;
    private static Map<BlockPlacement, PartChoice> cachedChoices = Map.of();
    /** A trigger a tutorial step points at (spec 023 {@code hologram}): its ghosts show without the Wrench. */
    @Nullable
    private static BlockPos pinned;

    /** @param drive the id path of the block that powers it; empty when nothing does */
    private record Complete(BlockPos trigger, MultiblockDefinition definition, AABB bounds, Optional<String> drive) {
    }

    /** A sign and the window position (GUI pixels) its lower edge is centred on. */
    private record Overlay(BuildSign.Content sign, BuildSign.Reach reach, Vec2 at, @Nullable AimOverlay aim, @Nullable Hint hint) {
    }

    /** The tag of the aimed place goes over it, or under it when the sign is there. */
    private record AimOverlay(BuildSign.LaidAim aim, Vec2 over, Vec2 under) {
    }

    private record Hint(Component key, Component action) {
    }

    private MultiblockHologram() {
    }

    public static void pin(@Nullable BlockPos trigger) {
        pinned = trigger;
    }

    /** Whether a building plan is on screen, which says itself what to do. */
    public static boolean isGuiding() {
        return isSignShown;
    }

    /** Whether the plate of a machine close by tells the blocks left one by one, in sight or just out of it. */
    public static boolean isListingParts() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getGameTime() < listedUntil;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != targetLevel) {
            targetLevel = level;
            TARGET.clear();
            complete = null;
            formedUntil = Long.MIN_VALUE;
            messageUntil = Long.MIN_VALUE;
            listedUntil = Long.MIN_VALUE;
        }
        if (level == null) {
            return;
        }
        if (complete != null && level.isLoaded(complete.trigger()) && definition(level, complete.trigger()).isEmpty()) {
            boolean isMachine = level.getBlockEntity(complete.trigger()) instanceof MultiblockMachineBlockEntity;
            if (isMachine && formedUntil == Long.MIN_VALUE) {
                formedUntil = level.getGameTime() + FORMED_TICKS;
            } else if (!isMachine || formedUntil < level.getGameTime()) {
                complete = null;
                formedUntil = Long.MIN_VALUE;
            }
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
                && (!(event.getItemStack().getItem() instanceof BlockItem) || GuidedBuild.takesUse(level, event.getPos(), event.getEntity()))) {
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
        if (pinned != null && level.isLoaded(pinned) && (!missing(level, pinned).isEmpty() || isReady)) {
            render(event, minecraft, level, player, pinned);
            return;
        }
        if (!showTarget(event, minecraft, level, player) && complete != null && level.getGameTime() < formedUntil) {
            showFormed(event, minecraft, player, complete);
        }
    }

    private static boolean showTarget(RenderLevelStageEvent event, Minecraft minecraft, ClientLevel level, LocalPlayer player) {
        BlockPos trigger = TARGET.active();
        if (trigger == null || !level.isLoaded(trigger)) {
            return false;
        }
        Optional<MultiblockDefinition> definition = definition(level, trigger);
        if (definition.isEmpty()) {
            return false;
        }
        if (isTool(player.getMainHandItem(), definition.get()) || isTool(player.getOffhandItem(), definition.get())) {
            TARGET.hold(level.getGameTime());
        }
        missing(level, trigger);
        if (!TARGET.isShown(level.getGameTime()) || distance(player, cachedBounds) > SIGN_REACH) {
            return false;
        }
        render(event, minecraft, level, player, trigger);
        return true;
    }

    /** The sign says how far the plan is, so the same news over the hotbar would only cover its key hint; other messages lift the hint. */
    @SubscribeEvent
    public static void onMessage(ClientChatReceivedEvent.System event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (!event.isOverlay() || level == null) {
            return;
        }
        if (TARGET.isShown(level.getGameTime()) && Multiblocks.isProgress(event.getMessage())) {
            event.setCanceled(true);
        } else {
            messageUntil = level.getGameTime() + MESSAGE_TICKS;
        }
    }

    private static double distance(LocalPlayer player, AABB bounds) {
        return Math.sqrt(bounds.distanceToSqr(player.getEyePosition()));
    }

    /** Under the rest of the HUD: a sign floats in the world, it must not cover the hotbar or the tutorial. */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Pre event) {
        Overlay shown = overlay;
        isSignShown = shown != null;
        overlay = null;
        Minecraft minecraft = Minecraft.getInstance();
        if (shown == null || minecraft.options.hideGui || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen) || TutorialCamera.active()) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        if (laidSign == null || !laidSign.isFor(shown.sign(), shown.reach())) {
            laidSign = new BuildSign.Laid(shown.sign(), shown.reach());
        }
        BuildSign.Laid sign = laidSign;
        float hintBottom = hintBottom(graphics, minecraft, shown.hint());
        float x = BuildSign.inside(shown.at().x, sign.width, graphics.guiWidth());
        float y = BuildSign.inside(shown.at().y - sign.height / 2, sign.height, graphics.guiHeight());
        sign.draw(graphics, x, y);
        if (shown.aim() != null) {
            BuildSign.LaidAim aim = shown.aim().aim();
            float aimX = BuildSign.inside(shown.aim().over().x, aim.width, graphics.guiWidth());
            float aimY = BuildSign.inside(shown.aim().over().y - aim.height / 2, aim.height, graphics.guiHeight());
            boolean hitsSign = aimX < x + sign.width && x < aimX + aim.width && aimY < y + sign.height && y < aimY + aim.height;
            float free = shown.hint() == null ? graphics.guiHeight() : hintBottom - ArfPlate.HINT_H - AIM_GAP;
            aim.draw(graphics, aimX, Math.min(free - aim.height, hitsSign ? BuildSign.inside(shown.aim().under().y + aim.height / 2, aim.height, graphics.guiHeight()) : aimY));
        }
        if (shown.hint() != null) {
            ArfPlate.hint(graphics, shown.hint().key(), shown.hint().action(), hintBottom);
        }
    }

    /** Over the hotbar, a message of the action bar and, in a narrow window, the line of the current goal. */
    private static float hintBottom(GuiGraphics graphics, Minecraft minecraft, @Nullable Hint hint) {
        float bottom = graphics.guiHeight() - HINT_BOTTOM - (minecraft.level != null && minecraft.level.getGameTime() < messageUntil ? MESSAGE_H : 0);
        ToastClearance.Area goal = TutorialHud.targetLineArea();
        if (hint == null || goal == null) {
            return bottom;
        }
        float w = ArfPlate.hintWidth(hint.key(), hint.action());
        return goal.overlaps(new ToastClearance.Area((graphics.guiWidth() - w) / 2, bottom - ArfPlate.HINT_H, w, ArfPlate.HINT_H)) ? goal.y() - AIM_GAP : bottom;
    }

    /** Where a world point shows in the window, in GUI pixels; null when it is behind the player. */
    @Nullable
    private static Vec2 onScreen(RenderLevelStageEvent event, Minecraft minecraft, Vec3 point) {
        Vec3 seen = point.subtract(event.getCamera().getPosition());
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        Vector4f clip = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix())
                .transform(new Vector4f((float) seen.x, (float) seen.y, (float) seen.z, 1));
        if (clip.w > 0.05F) {
            float x = (clip.x / clip.w + 1) / 2, y = (1 - clip.y / clip.w) / 2;
            return x < -OUT_OF_VIEW || x > 1 + OUT_OF_VIEW || y > 1 + OUT_OF_VIEW ? null : new Vec2(x * width, y * height);
        }
        // A point over the head of a player who looks down is behind the camera: the sign waits at the top, on its side.
        double turn = Math.toRadians(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-seen.x, seen.z)) - event.getCamera().getYRot()));
        double x = (1 + Math.tan(turn) * event.getProjectionMatrix().m00()) / 2;
        return Math.abs(turn) > Math.PI / 3 || x < -OUT_OF_VIEW || x > 1 + OUT_OF_VIEW ? null : new Vec2((float) (width * x), 0);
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
            cachedParts = List.of();
            cachedNext = null;
            cachedSign = null;
            cachedChoices = Map.of();
            definition(level, trigger).ifPresent(definition -> refresh(level, trigger, definition));
        }
        return cachedMissing;
    }

    private static void refresh(ClientLevel level, BlockPos trigger, MultiblockDefinition definition) {
        BlockState controller = level.getBlockState(trigger);
        Direction front = Multiblocks.planFacing(controller);
        cachedMissing = definition.shape().missing(level, trigger, front);
        cachedProgress = BuildProgress.of(level, trigger, cachedMissing, plan(definition));
        cachedChoices = cachedMissing.stream().distinct().collect(Collectors.toMap(Function.identity(),
                placement -> definition.shape().choice(placement.state(), placement.pos().getY() - trigger.getY())));
        Optional<Formation> formation = definition.shape().match(level, trigger);
        isReady = formation.isPresent();
        List<BlockPos> positions = formation.map(Formation::positions).orElseGet(() -> Stream.concat(
                definition.shape().missing(new PlanGrid(List.of(new BlockPlacement(trigger, controller))), trigger, front).stream(),
                cachedMissing.stream()).map(BlockPlacement::pos).distinct().toList());
        cachedBounds = bounds(trigger, positions);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            cachedParts = cachedProgress.remaining().entrySet().stream()
                    .map(entry -> new BuildSign.Part(new ItemStack(entry.getKey()), entry.getValue(), carried(player, entry.getKey()))).toList();
            suggest(player, front);
        }
        cachedSign = sign(definition, level, cachedProgress);
        PinnedList.built(level, trigger, definition, isReady ? Map.of() : cachedProgress.remaining());
        formation.ifPresent(formed -> {
            complete = new Complete(trigger, definition, cachedBounds, DRIVES.stream().filter(drive -> formed.positions().stream()
                    .anyMatch(pos -> BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().equals(drive) && !isFedByHopper(level, pos))).findFirst());
            formedUntil = Long.MIN_VALUE;
        });
        if (formation.isEmpty() && complete != null && complete.trigger().equals(trigger)) {
            complete = null;
        }
    }

    /** What to place next with the block in hand. */
    private static void suggest(LocalPlayer player, Direction front) {
        cachedHeld = player.getMainHandItem().copy();
        cachedNext = cachedProgress.suggestion(front, List.of(placement -> fits(cachedHeld, placement), placement -> carried(player, placement) > 0)).orElse(null);
    }

    private static AABB bounds(BlockPos trigger, List<BlockPos> positions) {
        AABB bounds = new AABB(trigger);
        for (BlockPos pos : positions) {
            bounds = bounds.minmax(new AABB(pos));
        }
        return bounds;
    }

    /** How many of a planned block the player has on them, with what the structure takes in its place. */
    private static int carried(LocalPlayer player, Block block) {
        return carried(player, cachedMissing.stream().filter(placement -> placement.state().is(block)).flatMap(placement -> candidates(placement).stream()).distinct());
    }

    private static int carried(LocalPlayer player, BlockPlacement placement) {
        return carried(player, candidates(placement).stream());
    }

    private static int carried(LocalPlayer player, Stream<Block> blocks) {
        return blocks.mapToInt(block -> player.getInventory().countItem(block.asItem())).sum();
    }

    private static void render(RenderLevelStageEvent event, Minecraft minecraft, ClientLevel level, LocalPlayer player, BlockPos trigger) {
        Optional<MultiblockDefinition> definition = definition(level, trigger);
        if (definition.isEmpty()) {
            return;
        }
        BuildProgress progress = cachedProgress;
        if (!ItemStack.isSameItem(cachedHeld, player.getMainHandItem())) {
            suggest(player, Multiblocks.planFacing(level.getBlockState(trigger)));
        }
        BuildSign.Content sign = cachedSign;
        double distance = distance(player, cachedBounds);
        BlockPlacement aimed = null;
        BuildStep step = null;
        if (distance <= GHOST_REACH) {
            aimed = progress.buried() > 0 ? null : aimed(progress, player, minecraft.hitResult).orElse(null);
            step = BuildStep.of(progress, isReady, Optional.ofNullable(aimed), Optional.ofNullable(cachedNext), player.getInventory(), MultiblockHologram::candidates).orElse(null);
            PoseStack poseStack = event.getPoseStack();
            MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
            Vec3 origin = event.getCamera().getPosition();
            poseStack.pushPose();
            poseStack.translate(-origin.x, -origin.y, -origin.z);
            if (progress.buried() > 0) {
                raised(poseStack, minecraft, buffers, new BlockPlacement(trigger.above(progress.buried()), level.getBlockState(trigger)));
            } else {
                ghosts(poseStack, minecraft, buffers, progress.next(), NEXT_SCALE, NEXT_ALPHA);
                ghosts(poseStack, minecraft, buffers, progress.later(), LATER_SCALE, LATER_ALPHA);
                outlines(poseStack, buffers, progress, step == null ? Optional.empty() : step.place(), trigger);
            }
            poseStack.popPose();
        }
        if (sign == null) {
            return;
        }
        if (!sign.parts().isEmpty() && BuildSign.Reach.of(distance) != BuildSign.Reach.FAR) {
            listedUntil = level.getGameTime() + LISTING_TICKS;
        }
        Vec2 at = onScreen(event, minecraft, top(cachedBounds, SIGN_LIFT));
        if (at != null) {
            BuildSign.Reach reach = BuildSign.Reach.of(distance);
            overlay = new Overlay(sign, reach, at, aimed == null || isToldBySign(progress, aimed) ? null : aimOverlay(event, minecraft, player, aimed, progress.wrong().contains(aimed)),
                    step != null && reach == BuildSign.Reach.NEAR && !isTutorialGuiding() ? hint(minecraft, player, step, trigger) : null);
        }
    }

    /** The sign already shows the first wrong block and what goes there. */
    private static boolean isToldBySign(BuildProgress progress, BlockPlacement aimed) {
        return !progress.wrong().isEmpty() && aimed.equals(progress.wrong().getFirst());
    }

    private static Vec3 top(AABB bounds, double lift) {
        return new Vec3(bounds.getCenter().x, bounds.maxY + lift, bounds.getCenter().z);
    }

    private static boolean isFedByHopper(Level level, BlockPos drive) {
        return Direction.stream().anyMatch(side -> {
            BlockState hopper = level.getBlockState(drive.relative(side));
            return hopper.is(Blocks.HOPPER) && hopper.getValue(HopperBlock.FACING) == side.getOpposite();
        });
    }

    private static void showFormed(RenderLevelStageEvent event, Minecraft minecraft, LocalPlayer player, Complete formed) {
        double distance = distance(player, formed.bounds());
        Vec2 at = distance > SIGN_REACH ? null : onScreen(event, minecraft, top(formed.bounds(), FORMED_SIGN_LIFT));
        if (at == null) {
            return;
        }
        Component feed = formed.drive().map(drive -> Component.translatable("gui.arffornia.plan.formed." + drive))
                .orElseGet(() -> Component.translatable("gui.arffornia.plan.formed"));
        Component name = formed.definition().master().getName();
        BuildSign.Reach reach = BuildSign.Reach.of(distance);
        overlay = new Overlay(new BuildSign.Content(BuildSign.Tone.DONE, ItemStack.EMPTY, formed.definition(), name, feed, name, name, -1, List.of(), List.of()),
                reach, at, null, reach == BuildSign.Reach.NEAR && !isTutorialGuiding()
                ? new Hint(ArfPlate.keyName(minecraft.options.keyUse), Component.translatable("gui.arffornia.plan.do.open")) : null);
    }

    @Nullable
    private static AimOverlay aimOverlay(RenderLevelStageEvent event, Minecraft minecraft, LocalPlayer player, BlockPlacement aimed, boolean isWrong) {
        Vec3 centre = Vec3.atCenterOf(aimed.pos());
        Vec2 over = onScreen(event, minecraft, centre.add(0, 0.6, 0));
        Vec2 under = onScreen(event, minecraft, centre.add(0, -0.6, 0));
        if (over == null || under == null) {
            return null;
        }
        if (laidAim == null || aimed != laidAimAt) {
            laidAimAt = aimed;
            laidAim = new BuildSign.LaidAim(describe(aimed, isWrong, player));
        }
        return new AimOverlay(laidAim, over, under);
    }

    /** A tutorial step says itself what to press; two instructions at once would compete. */
    private static boolean isTutorialGuiding() {
        return TutorialClient.INSTANCE.step() != null && TutorialClient.INSTANCE.step().visible();
    }

    /** The key of a step; the help when the player carries no block for it, since it says how to get one. */
    private static Hint hint(Minecraft minecraft, LocalPlayer player, BuildStep step, BlockPos trigger) {
        boolean hasWrench = player.isHolding(ModItems.WRENCH.get());
        if (isAt(minecraft.hitResult, trigger) && (step.action() == BuildStep.Action.PLACE || step.action() == BuildStep.Action.TAKE)
                && (hasWrench || GuidedBuild.takesUse(player.level(), trigger, player))) {
            return new Hint(ArfPlate.keyName(minecraft.options.keyUse), Component.translatable("gui.arffornia.plan.do.build" + (hasWrench ? ".wrench" : "")));
        }
        KeyMapping key = switch (step.action()) {
            case USE_WRENCH, PLACE -> minecraft.options.keyUse;
            case BREAK_CONTROLLER, BREAK_WRONG -> minecraft.options.keyAttack;
            case TAKE -> step.slot() < Inventory.getSelectionSize() ? minecraft.options.keyHotbarSlots[step.slot()]
                    : step.slot() == Inventory.SLOT_OFFHAND ? minecraft.options.keySwapOffhand : minecraft.options.keyInventory;
            case GATHER -> TutorialKeys.HELP;
        };
        Component action = switch (step.action()) {
            case USE_WRENCH -> Component.translatable("gui.arffornia.plan.do.wrench");
            case BREAK_CONTROLLER -> Component.translatable("gui.arffornia.plan.do.break_controller");
            case BREAK_WRONG -> Component.translatable("gui.arffornia.plan.do.break");
            case PLACE -> Component.translatable("gui.arffornia.plan.do.place", held(player.getInventory().getItem(step.slot())));
            case TAKE -> Component.translatable("gui.arffornia.plan.do.take", held(player.getInventory().getItem(step.slot())));
            case GATHER -> Component.translatable("gui.arffornia.plan.do.help");
        };
        return new Hint(ArfPlate.keyName(key), action);
    }

    private static boolean isAt(@Nullable HitResult looked, BlockPos pos) {
        return looked instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    private static boolean fits(ItemStack stack, BlockPlacement placement) {
        return stack.getItem() instanceof BlockItem item && candidates(placement).contains(item.getBlock());
    }

    private static Component held(ItemStack stack) {
        return PartNames.of(((BlockItem) stack.getItem()).getBlock());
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

    /** Red: another block stands there. White: the place the key hint is about. Orange: the Wrench goes there. */
    private static void outlines(PoseStack poseStack, MultiBufferSource.BufferSource buffers, BuildProgress progress,
                                 Optional<BlockPlacement> toFill, BlockPos trigger) {
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPlacement placement : progress.wrong()) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(placement.pos()).inflate(0.002), 1.0F, 0.2F, 0.2F, 1.0F);
        }
        if (isReady) {
            PlanLines.accent(poseStack, lines, new AABB(trigger).inflate(0.01));
        }
        toFill.ifPresent(place -> LevelRenderer.renderLineBox(poseStack, lines, new AABB(place.pos()).deflate(0.06), 1.0F, 1.0F, 1.0F, 1.0F));
        buffers.endBatch(RenderType.lines());
        toFill.ifPresent(place -> {
            LevelRenderer.renderLineBox(poseStack, buffers.getBuffer(PlanLines.THROUGH), new AABB(place.pos()).deflate(0.06), 1.0F, 1.0F, 1.0F, HIDDEN_ALPHA);
            buffers.endBatch(PlanLines.THROUGH);
        });
    }

    private static PartChoice choice(BlockPlacement placement) {
        return cachedChoices.getOrDefault(placement, PartChoice.FIXED);
    }

    /** The tag, the count, the suggestion and the key hint all go by this one list. */
    private static List<Block> candidates(BlockPlacement placement) {
        return choice(placement).candidates(placement.state().getBlock());
    }

    /** Null when the structure breaks a rule that no block count tells: a right-click explains it in the chat. */
    @Nullable
    private static BuildSign.Content sign(MultiblockDefinition definition, ClientLevel level, BuildProgress progress) {
        Component machine = definition.master().getName();
        if (isReady) {
            Component title = Component.translatable("gui.arffornia.plan.ready");
            return new BuildSign.Content(BuildSign.Tone.DONE, new ItemStack(ModItems.WRENCH.get()), definition, title,
                    KeyText.expand(Component.translatable("gui.arffornia.plan.ready.wrench")), title, title, -1, List.of(), List.of());
        }
        if (progress.isComplete()) {
            return null;
        }
        if (progress.buried() > 0) {
            BuildSign.Swap fix = plan(definition).support().map(support -> new BuildSign.Swap(ItemStack.EMPTY, new ItemStack(support),
                    Component.translatable("gui.arffornia.plan.below", PartNames.of(support)))).orElseGet(() -> new BuildSign.Swap(ItemStack.EMPTY,
                    ItemStack.EMPTY, Component.translatable("gui.arffornia.plan.raise", progress.buried())));
            Component tooLow = Component.translatable("gui.arffornia.plan.buried");
            return new BuildSign.Content(BuildSign.Tone.WRONG, ItemStack.EMPTY, definition, machine, tooLow, tooLow, tooLow, -1, List.of(), List.of(fix));
        }
        int left = progress.remaining().values().stream().mapToInt(Integer::intValue).sum();
        if (!progress.wrong().isEmpty()) {
            int count = progress.wrong().size();
            Component wrong = count == 1 ? Component.translatable("gui.arffornia.plan.wrong_one") : Component.translatable("gui.arffornia.plan.wrong", count);
            BlockPlacement first = progress.wrong().getFirst();
            boolean mustBeFree = first.state().isAir();
            BuildSign.Swap swap = new BuildSign.Swap(new ItemStack(level.getBlockState(first.pos()).getBlock()),
                    mustBeFree ? ItemStack.EMPTY : new ItemStack(first.state().getBlock()),
                    mustBeFree ? Component.translatable("gui.arffornia.plan.nothing") : PartNames.of(first.state().getBlock()));
            return new BuildSign.Content(BuildSign.Tone.WRONG, ItemStack.EMPTY, definition, machine, wrong, wrong, wrong, -1, List.of(), List.of(swap));
        }
        int total = left + Math.max(1, standing(level, definition));
        Component count = left == 1 ? Component.translatable("gui.arffornia.plan.left_one") : Component.translatable("gui.arffornia.plan.left", left);
        Component far = left == 1 ? Component.translatable("gui.arffornia.plan.blocks_one") : Component.translatable("gui.arffornia.plan.blocks", left);
        return new BuildSign.Content(BuildSign.Tone.PLAIN, ItemStack.EMPTY, definition, machine,
                left == total - 1 ? Component.translatable("gui.arffornia.plan.to_place", left) : count, count, far, 1 - (float) left / total, cachedParts, List.of());
    }

    /** The blocks of the structure already in place, its controller included, whatever size the player gives it. */
    private static int standing(ClientLevel level, MultiblockDefinition definition) {
        plan(definition);
        AABB box = cachedBounds.deflate(0.5);
        return (int) BlockPos.betweenClosedStream(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))
                .filter(pos -> plannedBlocks.contains(level.getBlockState(pos).getBlock())).count();
    }

    private static BuildSign.Aim describe(BlockPlacement placement, boolean isWrong, LocalPlayer player) {
        if (placement.state().isAir()) {
            return new BuildSign.Aim(ItemStack.EMPTY, Component.translatable("gui.arffornia.plan.clear"), Component.translatable("gui.arffornia.plan.clear.why"),
                    true, List.of());
        }
        Block block = placement.state().getBlock();
        int carried = carried(player, placement);
        Component line = isWrong ? Component.translatable("gui.arffornia.plan.replace")
                : carried == 0 ? Component.translatable("gui.arffornia.plan.have_none") : Component.translatable("gui.arffornia.plan.have", carried);
        return new BuildSign.Aim(new ItemStack(block), PartNames.of(block), line, isWrong, choice(placement).offered().lines());
    }

    /** The ghost or wrong block under the crosshair, unless a real block hides it. */
    private static Optional<BlockPlacement> aimed(BuildProgress progress, LocalPlayer player, @Nullable HitResult hit) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1.0F).scale(AIM_REACH));
        double nearest = hit != null && hit.getType() != HitResult.Type.MISS ? hit.getLocation().distanceTo(from) + 0.01 : AIM_REACH;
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
}
