package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.FormsInPlace;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortMouth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What the port of a formed machine says when a player looks at it: the open sides are outlined, and a plate tells whether
 * a pipe holds on the side under the crosshair. The model of a machine shows the mouth, not the sides the Wrench opened.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PortSight {
    private static final int UNDER_CROSSHAIR = 14;
    private static final double EDGE = 0.06;

    @Nullable
    private static Seen laidFor;
    @Nullable
    private static BuildSign.LaidAim laid;

    /**
     * @param pos      where the port is
     * @param isBeside whether the player aims at a hopper, a pipe or a belt against {@code side}, not at the port
     * @param isFixed  whether the Wrench can do nothing to {@code side}
     */
    private record Seen(BlockPos pos, Block port, Direction side, Set<Direction> open, boolean isBeside, boolean isFixed, boolean hasWrench) {
        boolean isOpen() {
            return open.contains(side);
        }
    }

    private PortSight() {
    }

    @Nullable
    private static Seen seen(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        boolean hasWrench = minecraft.player.isHolding(ModItems.WRENCH.get());
        Optional<Direction> toPort = MultiblockPartBlockEntity.closedPortBeside(level, hit.getBlockPos());
        BlockPos pos = toPort.map(hit.getBlockPos()::relative).orElse(hit.getBlockPos());
        Direction side = toPort.map(Direction::getOpposite).orElse(hit.getDirection());
        BlockState state = level.getBlockState(pos);
        Set<Direction> open = EnumSet.noneOf(Direction.class);
        if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.port().isPresent()) {
            Direction.stream().filter(face -> part.side(face) != SideMode.NONE).forEach(open::add);
            return new Seen(pos, part.original().getBlock(), side, open, toPort.isPresent(), false, hasWrench);
        }
        if (state.getBlock() instanceof PortMouth port && level.getBlockEntity(pos) instanceof FormsInPlace part && part.structure() != null) {
            Direction mouth = port.mouth(state);
            open.add(mouth);
            if (state.getValue(PortMouth.EVERY_SIDE)) {
                open.add(mouth.getOpposite());
            }
            return new Seen(pos, state.getBlock(), side, open, false, side != mouth.getOpposite(), hasWrench);
        }
        return null;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.options.hideGui) {
            return;
        }
        Seen seen = seen(minecraft);
        if (seen == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        seen.open().forEach(side -> LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), face(seen.pos(), side), 0.37F, 0.88F, 0.82F, 1.0F));
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    /** A thin box just off one side of a block. */
    private static AABB face(BlockPos pos, Direction side) {
        Vec3 out = Vec3.atLowerCornerOf(side.getNormal());
        Vec3 across = new Vec3(1 - Math.abs(out.x), 1 - Math.abs(out.y), 1 - Math.abs(out.z)).scale(0.5 - EDGE);
        Vec3 centre = Vec3.atCenterOf(pos).add(out.scale(0.51));
        return new AABB(centre.subtract(across), centre.add(across));
    }

    /** A tutorial step says itself what to do; two plates at once would compete. */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean isGuided = TutorialClient.INSTANCE.step() != null && TutorialClient.INSTANCE.step().visible();
        if (isGuided || minecraft.options.hideGui || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen) || TutorialCamera.active()) {
            return;
        }
        Seen seen = seen(minecraft);
        if (seen == null) {
            return;
        }
        if (laid == null || !seen.equals(laidFor)) {
            laidFor = seen;
            laid = new BuildSign.LaidAim(new BuildSign.Aim(new ItemStack(seen.port()), seen.port().getName(),
                    Component.translatable(seen.isOpen() ? "gui.arffornia.port.open" : seen.isBeside() ? "gui.arffornia.port.closed_beside" : "gui.arffornia.port.closed"), !seen.isOpen(), more(seen)));
        }
        laid.draw(event.getGuiGraphics(), BuildSign.inside(event.getGuiGraphics().guiWidth() / 2F, laid.width, event.getGuiGraphics().guiWidth()),
                event.getGuiGraphics().guiHeight() / 2F + UNDER_CROSSHAIR);
    }

    private static List<Component> more(Seen seen) {
        List<Component> lines = new ArrayList<>();
        if (!seen.isOpen() && !seen.open().isEmpty()) {
            lines.add(Component.translatable("gui.arffornia.port.open_sides", ComponentUtils.formatList(List.copyOf(seen.open()),
                    side -> Component.translatable("gui.arffornia.machine.face." + side.getSerializedName()))));
        }
        if (!seen.isFixed() && (!seen.isOpen() || seen.hasWrench())) {
            lines.add(Component.translatable(seen.isOpen() ? "gui.arffornia.port.wrench_closes" : seen.isBeside() ? "gui.arffornia.port.wrench_opens_beside" : "gui.arffornia.port.wrench_opens"));
        }
        return lines;
    }
}
