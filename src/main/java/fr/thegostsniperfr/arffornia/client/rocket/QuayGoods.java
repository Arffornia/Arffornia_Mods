package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/** The goods on the pallets, under the crane and in the hold: the items the team brought, drawn as themselves. */
final class QuayGoods {
    static final int UNITS = 3;
    /** In pixels: how big one good is, and how high a pallet's skids lift it. */
    private static final float SIZE = 14, SKID = 2;
    /** Three across the hold on each of its floors. */
    private static final float HOLD_STEP = 18.2F;
    private static final float[] ROW = {-4.5F, 0, 4.5F};

    /** Null where nothing lies: an empty ItemStack needs the game's registries, which the unit tests of the bench do without. */
    private final ItemStack[] units = new ItemStack[RocketSite.STANDS.size() * UNITS];

    void clear() {
        Arrays.fill(units, null);
    }

    /** Only what is there is shown: a pallet with one of its two items carries that one alone. */
    void set(List<Want> wants, List<Integer> stands) {
        clear();
        for (int place = 0; place < stands.size(); place++) {
            List<Want> brought = brought(wants, place, stands.size());
            for (int unit = 0; unit < UNITS && !brought.isEmpty(); unit++) {
                units[stands.get(place) * UNITS + unit] = new ItemStack(brought.get(unit % brought.size()).item());
            }
        }
    }

    static List<Want> brought(List<Want> wants, int place, int stands) {
        return ElevatorLayout.ofStand(wants, place, stands).stream().filter(want -> want.given() > 0).toList();
    }

    /** {@code model} stands in this frame's pose already. */
    void draw(RocketView site, RocketModel model, Vec3 camera, MultiBufferSource buffers) {
        PoseStack pose = new PoseStack();
        pose.translate(site.centre.x - camera.x, site.centre.y - camera.y, site.centre.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(-site.yaw));
        for (int i = 0; i < units.length; i++) {
            if (units[i] != null) {
                draw(units[i], model, model.part(RocketBone.ALL[RocketBone.UNIT0_0.ordinal() + i]), 0, SKID, site, pose, buffers);
                draw(units[i], model, model.part(RocketBone.ALL[RocketBone.LOAD0.ordinal() + i]), (i % UNITS - 1) * HOLD_STEP, 0, site, pose, buffers);
            }
        }
    }

    private static void draw(ItemStack good, RocketModel model, int part, float x, float y, RocketView site, PoseStack pose, MultiBufferSource buffers) {
        if (part < 0 || !model.isShown(part)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vector3f middle = model.world(part).transformPosition(new Vector3f(x, y + SIZE / 2, 0).div(16));
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(site.toWorld(middle.x, middle.y, middle.z)));
        BakedModel look = mc.getItemRenderer().getModel(good, mc.level, null, 0);
        pose.pushPose();
        pose.mulPose(model.world(part));
        pose.translate(x / 16, (y + SIZE / 2) / 16, 0);
        if (look.isGui3d()) {
            // The game shows a block at half its size there.
            pose.scale(SIZE / 8, SIZE / 8, SIZE / 8);
            mc.getItemRenderer().render(good, ItemDisplayContext.FIXED, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, look);
        } else {
            for (float z : ROW) {
                pose.pushPose();
                pose.translate(0, 0, z / 16);
                pose.scale(SIZE / 16, SIZE / 16, SIZE / 16);
                mc.getItemRenderer().render(good, ItemDisplayContext.FIXED, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, look);
                pose.popPose();
            }
        }
        pose.popPose();
    }
}
