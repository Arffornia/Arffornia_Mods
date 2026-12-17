package fr.thegostsniperfr.arffornia.client.screen.cutaway;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * SPIKE (not for merge): the Smelter's menu drawn as the machine itself, opened in a cut at a fixed camera. The
 * vanilla slots keep their places in the left panel (Slot.x/y are final in 1.21.1); the right viewport shows the real
 * GeckoLib model with its running animation, the front pressed onto a cut plane that slides in over 300 ms, the
 * front coils bone hidden for the GUI frame only, and the menu's real stacks drawn at bone positions.
 */
public class CutawayScreen extends AbstractContainerScreen<MachineMenu> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter");
    private static final int PANEL_W = 176;
    private static final int GAP = 6;
    private static final int OPEN_MS = 300;
    private static final float CUT_DEPTH = 0.0F;
    private static final float COILS_FRONT = 16.8F / 16.0F;
    private static final String HIDDEN_BONE = "coils";

    /** Set by the scene harness to shoot the opening frame by frame; null in play. */
    public static Float forcedOpenMillis;
    /** Cleared by the scene harness to show what leaks into the world render when the hidden bone is not restored. */
    public static boolean restoreBones = true;

    private static CutawayRenderer renderer;
    private static final Map<String, Matrix4f> BONE_POSES = new HashMap<>();

    private final Vector3f projected = new Vector3f();
    private long openedAt;
    private int viewport;

    public CutawayScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    private static CutawayRenderer renderer() {
        if (renderer == null) {
            BONE_POSES.put("body", new Matrix4f());
            BONE_POSES.put("fire", new Matrix4f());
            BONE_POSES.put("ingot_hot", new Matrix4f());
            renderer = new CutawayRenderer(MODEL, BONE_POSES);
        }
        return renderer;
    }

    @Override
    protected void init() {
        viewport = Math.max(96, Math.min(260, Math.min(height - 12, width - PANEL_W - GAP - 8)));
        imageWidth = PANEL_W + GAP + viewport;
        super.init();
        openedAt = Util.getMillis();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(graphics, leftPos, topPos, PANEL_W, imageHeight);
        ArfKit.slots(graphics, leftPos, topPos, menu.slots);
        ArfKit.progress(graphics, leftPos + 98, topPos + MachineMenu.SLOTS_Y + 4, 14, 8,
                menu.data().get(MachineData.PROGRESS) / (float) MachineData.PROGRESS_SCALE);
        int vx = leftPos + PANEL_W + GAP;
        int vy = Math.max(4, topPos + imageHeight / 2 - viewport / 2);
        ArfKit.framed(graphics, vx, vy, viewport, viewport, ArfKit.CUT, ArfKit.CUT, ArfKit.CUT, ArfKit.CUT, ArfTokens.BORDER, ArfTokens.PLUM_950);
        if (minecraft.level != null && minecraft.level.getBlockEntity(menu.pos()) instanceof MultiblockMachineBlockEntity machine
                && !machine.parts().isEmpty()) {
            renderMachine(graphics, machine, partialTick, vx, vy);
        }
        MachineStatus status = MachineData.status(menu.data());
        ArfKit.text(graphics, Component.translatable(status.translationKey()), ArfKit.Font.LABEL, ArfKit.CAPTION, vx + 8, vy + 6,
                status == MachineStatus.RUNNING ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);
    }

    private float opening() {
        float elapsed = forcedOpenMillis != null ? forcedOpenMillis : Util.getMillis() - openedAt;
        float t = Math.min(1.0F, Math.max(0.0F, elapsed / OPEN_MS));
        float rest = 1.0F - t;
        return 1.0F - rest * rest * rest;
    }

    private void renderMachine(GuiGraphics graphics, MultiblockMachineBlockEntity machine, float partialTick, int vx, int vy) {
        CutawayRenderer geo = renderer();
        float eased = opening();
        geo.cutZ = CutawayRenderer.NO_CUT + (CUT_DEPTH - CutawayRenderer.NO_CUT) * eased;
        BakedGeoModel baked = geo.getGeoModel().getBakedModel(geo.getGeoModel().getModelResource(machine));
        Optional<GeoBone> hidden = baked.getBone(HIDDEN_BONE);
        boolean wasHidden = hidden.map(GeoBone::isHidden).orElse(false);

        graphics.flush();
        graphics.enableScissor(vx + 1, vy + 1, vx + viewport - 1, vy + viewport - 1);
        CutawayStats.beginGpu();
        CutawayStats.begin();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        float scale = viewport / 4.4F * (0.9F + 0.1F * eased);
        pose.translate(vx + viewport / 2.0F, vy + viewport * 0.56F, 250.0F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(20.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-30.0F));
        pose.translate(-0.5F, -1.5F, -0.5F);
        Lighting.setupForEntityInInventory();
        try {
            hidden.ifPresent(bone -> bone.setHidden(geo.cutZ < COILS_FRONT));
            geo.render(machine, partialTick, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        } finally {
            if (restoreBones) {
                hidden.ifPresent(bone -> bone.setHidden(wasHidden));
            }
        }
        // the bone poses copied above are only valid now: the next world render of any Smelter overwrites the bones
        drawAtBone(graphics, baked, "body", 0.0F, 49.0F / 16.0F, 0.0F, menu.getSlot(0).getItem());
        drawAtBone(graphics, baked, "fire", Float.NaN, 0, 0, fuel());
        drawAtBone(graphics, baked, "ingot_hot", Float.NaN, 0, 0, menu.getSlot(menu.layout().outputSlot(0)).getItem());
        graphics.flush();
        pose.popPose();
        CutawayStats.endGpu();
        CutawayStats.end();
        Lighting.setupFor3DItems();
        drawTag(graphics, baked, "body", 0.0F, 49.0F / 16.0F, 0.0F, menu.getSlot(0).getItem());
        drawTag(graphics, baked, "fire", Float.NaN, 0, 0, fuel());
        drawTag(graphics, baked, "ingot_hot", Float.NaN, 0, 0, menu.getSlot(menu.layout().outputSlot(0)).getItem());
        graphics.disableScissor();
    }

    /** A Smelter whose firebox hatch was swapped for a kinetic port has no fuel slot: that index is the player's inventory. */
    private ItemStack fuel() {
        return menu.hasFuel() ? menu.getSlot(menu.layout().size()).getItem() : ItemStack.EMPTY;
    }

    /** {@code x} NaN: at the bone's pivot. */
    private static Vector3f point(BakedGeoModel baked, String bone, float x, float y, float z, Vector3f out) {
        if (!Float.isNaN(x)) {
            return out.set(x, y, z);
        }
        GeoBone geoBone = baked.getBone(bone).orElseThrow();
        return out.set(geoBone.getPivotX() / 16.0F, geoBone.getPivotY() / 16.0F, geoBone.getPivotZ() / 16.0F);
    }

    private void drawAtBone(GuiGraphics graphics, BakedGeoModel baked, String bone, float x, float y, float z, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Matrix4f bonePose = BONE_POSES.get(bone);
        point(baked, bone, x, y, z, projected);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.last().pose().set(bonePose);
        pose.last().normal().set(bonePose).invert().transpose();
        pose.translate(projected.x, projected.y, projected.z);
        pose.scale(0.6F, 0.6F, 0.6F);
        minecraft.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                pose, graphics.bufferSource(), minecraft.level, 0);
        pose.popPose();
    }

    private void drawTag(GuiGraphics graphics, BakedGeoModel baked, String bone, float x, float y, float z, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        point(baked, bone, x, y, z, projected);
        BONE_POSES.get(bone).transformPosition(projected);
        Component name = stack.getHoverName();
        float w = ArfKit.width(name, ArfKit.Font.LABEL, ArfKit.CAPTION) + 6;
        int tx = Math.round(projected.x - w / 2);
        int ty = Math.round(projected.y) + 10;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 450);
        graphics.fill(tx, ty, tx + Math.round(w), ty + 12, 0xE0120D16);
        ArfKit.text(graphics, name, ArfKit.Font.LABEL, ArfKit.CAPTION, tx + 3, ty + 2, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        graphics.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        ArfKit.containerTitle(graphics, title, titleLabelX, 5, PANEL_W - 2 * titleLabelX);
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, PANEL_W - 2 * inventoryLabelX);
    }
}
