package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A plan in 3D inside a screen: the finished machine at work, its blocks, or its blocks taken apart. It turns, zooms,
 * shows the lower layers only, picks the block under the mouse and tells where a point of the plan is drawn. Every
 * position is in GUI pixels from the view's top left corner, in the pose the view is drawn with.
 */
public final class PlanView {
    public enum Mode { MACHINE, BLOCKS, APART }

    private static final float MIN_PITCH = -10;
    private static final float MAX_PITCH = 80;
    private static final float MIN_ZOOM = 0.7F;
    private static final float MAX_ZOOM = 2.5F;
    private static final float SPREAD_SIDE = 0.28F;
    private static final float SPREAD_UP = 1.05F;
    private static final float SPREAD_SECONDS = 0.38F;
    /** The model of a finished machine rises above its blocks. */
    private static final float MODEL_RISE = 0.35F;
    private static final float DIMMED = 0.42F;
    private static final int FLOOR = 7;
    /** A side seen under a wider angle than this is turned towards the player, up to {@link #FACE_ANGLE}. */
    private static final float FACE_SEEN = 62;
    private static final float FACE_ANGLE = 38;
    private static final float TURNS_PER_SECOND = 7;
    /** Towards the player, clear of what the screen drew behind the view. */
    private static final float DEPTH = 500;
    /** {@link Lighting#setupLevel}'s two suns: a machine is lit as in the world, whichever way it is turned. */
    private static final Vector3f SUN_0 = new Vector3f(0.2F, 1, -0.7F).normalize();
    private static final Vector3f SUN_1 = new Vector3f(-0.2F, 1, 0.7F).normalize();

    private final MultiblockPlan plan;
    private final Vector3f size;
    private float yaw;
    private float pitch;
    @Nullable
    private Float aimedYaw;
    private float zoom = 1;
    private Mode mode = Mode.BLOCKS;
    private int layers;
    private List<BlockPlacement> shown = List.of();
    private PlanLevel together = new PlanLevel(List.of());
    /** Each block with nothing beside it, for a structure taken apart: every face of it shows. */
    private final Map<BlockPlacement, PlanLevel> alone = new HashMap<>();
    @Nullable
    private Block highlighted;
    private float side = 21;
    private float top = 21;
    private float spread;
    private long drawnAt;
    @Nullable
    private MultiblockMachineBlockEntity machine;
    private int width = 1;
    private int height = 1;

    public PlanView(MultiblockPlan plan, float yaw, float pitch) {
        this.plan = plan;
        this.yaw = yaw;
        this.pitch = pitch;
        size = new Vector3f(plan.span(Direction.Axis.X), plan.height(), plan.span(Direction.Axis.Z));
        showLayers(plan.height());
    }

    /** Another plan seen from the same place, taken apart as far as this one. */
    public PlanView of(MultiblockPlan other) {
        PlanView view = new PlanView(other, yaw, pitch);
        view.zoom = zoom;
        view.spread = spread;
        return view;
    }

    /** The room kept free beside and above the structure, for labels and buttons. */
    public void margins(float side, float top) {
        this.side = side;
        this.top = top;
    }

    public void show(Mode mode) {
        this.mode = mode;
    }

    /** Jumps to the end of the moves in progress. */
    public void settle() {
        spread = mode == Mode.APART ? 1 : 0;
        if (aimedYaw != null) {
            yaw = aimedYaw;
        }
    }

    public boolean isMoving() {
        return spread > 0 && spread < 1;
    }

    /** Shows only the {@code count} lowest layers, the last of them bright. */
    public void showLayers(int count) {
        int clamped = Math.clamp(count, 1, plan.height());
        if (clamped != layers) {
            layers = clamped;
            shown = plan.blocks().stream().filter(block -> block.pos().getY() < layers).toList();
            together = new PlanLevel(shown);
        }
    }

    public void highlight(@Nullable Block block) {
        highlighted = block;
    }

    /** Turns slowly until a face that looks to {@code direction} shows, if it does not already. */
    public void showFace(Direction direction) {
        if (direction.getAxis().isVertical()) {
            return;
        }
        float ahead = Mth.wrapDegrees(180 - direction.toYRot() - yaw);
        if (Math.abs(ahead) >= FACE_SEEN) {
            aimedYaw = yaw + ahead - Math.signum(ahead) * FACE_ANGLE;
        }
    }

    public void turn(float right, float up) {
        aimedYaw = null;
        yaw -= right;
        pitch = Mth.clamp(pitch + up, MIN_PITCH, MAX_PITCH);
    }

    public void zoom(float factor) {
        zoom = Mth.clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
    }

    private float eased() {
        return spread * spread * (3 - 2 * spread);
    }

    /** How far a block is moved out of its place, in blocks. */
    private Vec3 offset(BlockPos pos) {
        float apart = eased();
        return new Vec3((pos.getX() + 0.5 - size.x / 2) * SPREAD_SIDE * apart, pos.getY() * SPREAD_UP * apart, (pos.getZ() + 0.5 - size.z / 2) * SPREAD_SIDE * apart);
    }

    /** From blocks of the plan to GUI pixels; the front of a plan is its north, which faces the player at yaw 0. */
    private void place(PoseStack pose) {
        float apart = eased();
        float wide = 1 + SPREAD_SIDE * apart;
        float tall = mode == Mode.MACHINE ? size.y + MODEL_RISE : size.y + (size.y - 1) * SPREAD_UP * apart;
        float around = Mth.sqrt(size.x * size.x + size.z * size.z) / 2 * wide;
        float tilt = pitch * Mth.DEG_TO_RAD;
        float high = tall / 2 * Mth.cos(tilt) + around * Mth.sin(Math.abs(tilt)) * 0.86F;
        float scale = Math.min(Math.max(20, width / 2F - side) / around, Math.max(20, height / 2F - top) / high) * zoom;
        pose.translate(width / 2F, height / 2F - 5, DEPTH);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        pose.translate(-size.x / 2, -tall / 2, -size.z / 2);
    }

    private Matrix4f matrix() {
        PoseStack pose = new PoseStack();
        place(pose);
        return pose.last().pose();
    }

    public void draw(GuiGraphics graphics, int width, int height, float partialTick) {
        this.width = width;
        this.height = height;
        long now = Util.getMillis();
        float seconds = drawnAt == 0 ? 0 : Math.min(0.1F, (now - drawnAt) / 1000F);
        float step = seconds / SPREAD_SECONDS;
        drawnAt = now;
        if (aimedYaw != null) {
            yaw += (aimedYaw - yaw) * Math.min(1, seconds * TURNS_PER_SECOND);
        }
        spread = Mth.clamp(spread + (mode == Mode.APART ? step : -step), 0, 1);

        graphics.flush();
        ArfKit.scissor(graphics, 0, 0, width, height);
        RenderSystem.enableDepthTest();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        place(pose);
        floor(pose, buffers);
        if (mode == Mode.MACHINE && spread == 0) {
            machine(pose, buffers, partialTick);
        } else {
            blocks(pose, buffers);
        }
        buffers.endBatch();
        pose.popPose();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        graphics.disableScissor();
        Lighting.setupFor3DItems();
    }

    /** A workshop floor that fades out before the edge of the view. */
    private void floor(PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.text(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite mud = sprite(Blocks.PACKED_MUD.defaultBlockState());
        TextureAtlasSprite tile = sprite(Blocks.DEEPSLATE_TILES.defaultBlockState());
        Matrix4f matrix = pose.last().pose();
        for (int x = -FLOOR; x < FLOOR; x++) {
            for (int z = -FLOOR; z < FLOOR; z++) {
                TextureAtlasSprite sprite = Math.floorMod(x, 5) == 3 && Math.floorMod(z, 5) == 3 ? tile : mud;
                floorCorner(consumer, matrix, x, z, sprite.getU0(), sprite.getV0());
                floorCorner(consumer, matrix, x, z + 1, sprite.getU0(), sprite.getV1());
                floorCorner(consumer, matrix, x + 1, z + 1, sprite.getU1(), sprite.getV1());
                floorCorner(consumer, matrix, x + 1, z, sprite.getU1(), sprite.getV0());
            }
        }
    }

    private void floorCorner(VertexConsumer consumer, Matrix4f matrix, int x, int z, float u, float v) {
        float away = Mth.sqrt(x * x + z * z) / FLOOR;
        consumer.addVertex(matrix, x + size.x / 2, -0.01F, z + size.z / 2).setColor(0.66F, 0.56F, 0.51F, Math.max(0, 1 - away * away)).setUv(u, v)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static TextureAtlasSprite sprite(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
    }

    private void blocks(PoseStack pose, MultiBufferSource buffers) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        boolean isTogether = spread == 0;
        boolean isAnyLit = shown.stream().anyMatch(block -> block.state().is(highlighted));
        for (BlockPlacement block : shown) {
            BlockState state = block.state();
            BlockPos pos = block.pos();
            PlanLevel level = isTogether ? together : alone.computeIfAbsent(block, only -> new PlanLevel(List.of(only)));
            boolean isBright = isAnyLit ? state.is(highlighted) : layers == plan.height() || pos.getY() == layers - 1;
            Vec3 offset = offset(pos);
            BakedModel model = dispatcher.getBlockModel(state);
            ModelData data = model.getModelData(level, pos, state, ModelData.EMPTY);
            random.setSeed(state.getSeed(pos));
            pose.pushPose();
            pose.translate(pos.getX() + offset.x, pos.getY() + offset.y, pos.getZ() + offset.z);
            for (RenderType type : model.getRenderTypes(state, random, data)) {
                VertexConsumer consumer = buffers.getBuffer(type);
                dispatcher.renderBatched(state, pos, level, pose, isBright ? consumer : new GhostVertexConsumer(consumer, 1, DIMMED, DIMMED, DIMMED),
                        isTogether, random, data, type);
            }
            pose.popPose();
        }
        if (isAnyLit) {
            VertexConsumer lines = buffers.getBuffer(Outline.LINES);
            shown.stream().filter(block -> block.state().is(highlighted))
                    .forEach(block -> LevelRenderer.renderLineBox(pose, lines, box(block).inflate(0.01), 1, 0.54F, 0.14F, 1));
        }
    }

    private AABB box(BlockPlacement block) {
        return new AABB(block.pos()).move(offset(block.pos()));
    }

    /** The machine as the world draws it once formed, with the drive of the plan and its fire lit. */
    private void machine(PoseStack pose, MultiBufferSource buffers, float partialTick) {
        MultiblockMachineBlockEntity shown = formed();
        BlockEntityRenderer<MultiblockMachineBlockEntity> renderer = shown == null ? null : Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(shown);
        if (renderer == null) {
            blocks(pose, buffers);
            return;
        }
        RenderSystem.setShaderLights(lit(pose, SUN_0), lit(pose, SUN_1));
        pose.pushPose();
        pose.translate(plan.trigger().getX(), plan.trigger().getY(), plan.trigger().getZ());
        renderer.render(shown, partialTick, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        plan.blocks().stream().filter(block -> isDrawnBesideTheModel(block.state())).forEach(block -> {
            pose.pushPose();
            pose.translate(block.pos().getX(), block.pos().getY(), block.pos().getZ());
            BlockState state = block.state().hasProperty(PortBlock.WORKING) ? block.state().setValue(PortBlock.WORKING, true) : block.state();
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        });
    }

    /** The model has a hole for these two drives: its renderer and Create's fill it from the world, where this machine is not. */
    private static boolean isDrawnBesideTheModel(BlockState state) {
        return state.is(ModBlocks.ENERGY_INPUT_PORT.get()) || state.hasProperty(BlockStateProperties.AXIS);
    }

    private static Vector3f lit(PoseStack pose, Vector3f sun) {
        return pose.last().transformNormal(sun, new Vector3f()).normalize();
    }

    @Nullable
    private MultiblockMachineBlockEntity formed() {
        Minecraft minecraft = Minecraft.getInstance();
        if (machine != null && machine.getLevel() == minecraft.level || minecraft.level == null) {
            return machine;
        }
        MultiblockMasterBlock master = plan.definition().master();
        BlockState state = master.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        if (!(master.newBlockEntity(plan.trigger(), state) instanceof MultiblockMachineBlockEntity built)) {
            return null;
        }
        built.setLevel(minecraft.level);
        CompoundTag tag = built.getUpdateTag(minecraft.level.registryAccess());
        ListTag parts = new ListTag();
        plan.blocks().stream().filter(block -> !block.pos().equals(plan.trigger())).forEach(block -> parts.add(NbtUtils.writeBlockPos(block.pos())));
        tag.put("parts", parts);
        tag.putInt("fireboxes", (int) plan.blocks().stream().filter(block -> block.state().is(ModBlocks.FIREBOX.get())).count());
        tag.putBoolean("working", true);
        tag.putBoolean("burning", true);
        built.handleUpdateTag(tag, minecraft.level.registryAccess());
        machine = built;
        return built;
    }

    /** Where a point given in blocks of the plan is drawn, together with how far its block is moved. */
    public Vec2 project(BlockPos block, Vec3 point) {
        Vec3 offset = mode == Mode.MACHINE ? Vec3.ZERO : offset(block);
        Vector3f at = matrix().transformPosition(new Vector3f((float) (point.x + offset.x), (float) (point.y + offset.y), (float) (point.z + offset.z)));
        return new Vec2(at.x, at.y);
    }

    /** Whether a face that looks to {@code direction} is turned towards the player. */
    public boolean faces(Direction direction) {
        Quaternionf turn = Axis.XP.rotationDegrees(pitch).mul(Axis.YP.rotationDegrees(180 - yaw));
        return turn.transform(new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ())).z > 0.05F;
    }

    public Optional<BlockPlacement> pick(double mouseX, double mouseY) {
        if (mode == Mode.MACHINE || mouseX < 0 || mouseY < 0 || mouseX >= width || mouseY >= height) {
            return Optional.empty();
        }
        Matrix4f back = matrix().invert();
        Vec3 from = new Vec3(back.transformPosition(new Vector3f((float) mouseX, (float) mouseY, DEPTH + 2000)));
        Vec3 to = new Vec3(back.transformPosition(new Vector3f((float) mouseX, (float) mouseY, DEPTH - 2000)));
        return shown.stream().filter(block -> box(block).clip(from, to).isPresent())
                .min(Comparator.comparingDouble(block -> box(block).clip(from, to).orElseThrow().distanceToSqr(from)));
    }

    /** Vanilla's lines, drawn to the screen's own target: with "Fabulous!" graphics theirs is one no screen shows. */
    private static final class Outline extends RenderType {
        private static final RenderType LINES = create("arffornia_plan_lines", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, CompositeState.builder()
                .setShaderState(RENDERTYPE_LINES_SHADER).setLineState(new LineStateShard(OptionalDouble.empty())).setLayeringState(VIEW_OFFSET_Z_LAYERING)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).createCompositeState(false));

        private Outline(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
        }
    }
}
