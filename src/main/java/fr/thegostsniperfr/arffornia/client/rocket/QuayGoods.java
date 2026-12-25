package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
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
    /** The light level of the open hold's own lamps. */
    private static final int HOLD_LIGHT = 11;
    /** Three across the hold on each of its floors. */
    private static final float HOLD_STEP = 18.2F;
    /** In pixels: a flat item is one pixel deep, drawn this deep it reads as a pile. */
    private static final float FLAT_DEPTH = 8;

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

    /** {@code goods} on every stand in use, one after the other. */
    void put(List<ItemStack> goods, List<Integer> stands) {
        clear();
        for (int stand : stands) {
            for (int unit = 0; unit < UNITS && !goods.isEmpty(); unit++) {
                units[stand * UNITS + unit] = goods.get(unit % goods.size());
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
        int lamps = Math.round(HOLD_LIGHT * RocketLights.holdOpen(site.pose));
        for (int i = 0; i < units.length; i++) {
            if (units[i] != null) {
                draw(units[i], model, model.part(RocketBone.ALL[RocketBone.UNIT0_0.ordinal() + i]), 0, SKID, 0, site, pose, buffers);
                draw(units[i], model, model.part(RocketBone.ALL[RocketBone.LOAD0.ordinal() + i]), (i % UNITS - 1) * HOLD_STEP, 0, lamps, site, pose, buffers);
            }
        }
    }

    /** How far above the bottom of its square an item starts, from 0 to 1: a plank fills the middle of its picture only, and would float. */
    private static float foot(BakedModel look) {
        float lowest = 1;
        for (Direction cull : new Direction[] {null, Direction.DOWN}) {
            for (BakedQuad quad : look.getQuads(null, cull, RandomSource.create(0))) {
                for (int corner = 0; corner < 4 && quad.getDirection() == Direction.DOWN; corner++) {
                    lowest = Math.min(lowest, Float.intBitsToFloat(quad.getVertices()[corner * DefaultVertexFormat.BLOCK.getVertexSize() / 4 + 1]));
                }
            }
        }
        return lowest < 1 ? Math.max(0, lowest) : 0;
    }

    private static void draw(ItemStack good, RocketModel model, int part, float x, float y, int lamps, RocketView site, PoseStack pose, MultiBufferSource buffers) {
        if (part < 0 || !model.isShown(part)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vector3f middle = model.world(part).transformPosition(new Vector3f(x, y + SIZE / 2, 0).div(16));
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(site.toWorld(middle.x, middle.y, middle.z)));
        light = LightTexture.pack(Math.max(lamps, LightTexture.block(light)), LightTexture.sky(light));
        BakedModel look = mc.getItemRenderer().getModel(good, mc.level, null, 0);
        pose.pushPose();
        pose.mulPose(model.world(part));
        pose.translate(x / 16, (y + SIZE * (0.5F - foot(look))) / 16, 0);
        if (look.isGui3d()) {
            // The game shows a block at half its size there.
            pose.scale(SIZE / 8, SIZE / 8, SIZE / 8);
            mc.getItemRenderer().render(good, ItemDisplayContext.FIXED, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, look);
        } else {
            // PoseStack.scale would shorten the normals of an uneven scale, and the front would lose its light.
            pose.last().pose().scale(SIZE / 16, SIZE / 16, FLAT_DEPTH);
            mc.getItemRenderer().render(good, ItemDisplayContext.FIXED, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, look);
        }
        pose.popPose();
    }
}
