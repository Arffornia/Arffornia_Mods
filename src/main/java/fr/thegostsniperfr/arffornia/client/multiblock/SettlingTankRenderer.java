package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Draws the Settling Tank as its blocks, then its fluid filling the interior up to the stored fraction, one sprite per
 * block face so it tiles like a placed fluid. Seen through glass windows.
 */
public class SettlingTankRenderer extends BuiltBlocksRenderer<SettlingTankBlockEntity> {
    private static final float INSET = 0.002F;

    @Override
    public void render(SettlingTankBlockEntity tank, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        super.render(tank, partialTick, poseStack, buffers, packedLight, packedOverlay);
        Level level = tank.getLevel();
        FluidStack fluid = tank.tank().getFluid();
        int capacity = tank.tank().getCapacity();
        if (level == null || tank.parts().isEmpty() || fluid.isEmpty() || capacity <= 0) {
            return;
        }
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(fluid));
        int colour = extensions.getTintColor(fluid);
        AABB bounds = tank.bounds();
        BlockPos origin = tank.getBlockPos();
        float x0 = (float) (bounds.minX - origin.getX()) + 1 + INSET;
        float y0 = (float) (bounds.minY - origin.getY()) + 1 + INSET;
        float z0 = (float) (bounds.minZ - origin.getZ()) + 1 + INSET;
        float x1 = (float) (bounds.maxX - origin.getX()) - 1 - INSET;
        float z1 = (float) (bounds.maxZ - origin.getZ()) - 1 - INSET;
        float height = (float) (bounds.getYsize() - 2) * Math.min(1.0F, fluid.getAmount() / (float) capacity);
        float y1 = y0 + height - 2 * INSET;
        BlockPos inside = BlockPos.containing(bounds.minX + 1, bounds.minY + 1, bounds.minZ + 1);
        int light = fluid.getFluidType().getLightLevel(fluid) > 0 ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, inside);
        VertexConsumer buffer = buffers.getBuffer(Sheets.translucentItemSheet());
        PoseStack.Pose pose = poseStack.last();
        for (float x = x0; x < x1; x += 1) {
            float xe = Math.min(x + 1, x1);
            for (float z = z0; z < z1; z += 1) {
                float ze = Math.min(z + 1, z1);
                quad(buffer, pose, sprite, colour, light, new float[][] {{x, y1, z}, {x, y1, ze}, {xe, y1, ze}, {xe, y1, z}}, xe - x, ze - z, 0, 1, 0);
            }
        }
        for (float y = y0; y < y1; y += 1) {
            float ye = Math.min(y + 1, y1);
            for (float x = x0; x < x1; x += 1) {
                float xe = Math.min(x + 1, x1);
                quad(buffer, pose, sprite, colour, light, new float[][] {{x, ye, z0}, {x, y, z0}, {xe, y, z0}, {xe, ye, z0}}, xe - x, ye - y, 0, 0, -1);
                quad(buffer, pose, sprite, colour, light, new float[][] {{x, ye, z1}, {x, y, z1}, {xe, y, z1}, {xe, ye, z1}}, xe - x, ye - y, 0, 0, 1);
            }
            for (float z = z0; z < z1; z += 1) {
                float ze = Math.min(z + 1, z1);
                quad(buffer, pose, sprite, colour, light, new float[][] {{x0, ye, z}, {x0, y, z}, {x0, y, ze}, {x0, ye, ze}}, ze - z, ye - y, -1, 0, 0);
                quad(buffer, pose, sprite, colour, light, new float[][] {{x1, ye, z}, {x1, y, z}, {x1, y, ze}, {x1, ye, ze}}, ze - z, ye - y, 1, 0, 0);
            }
        }
    }

    /** Corners go top-left, bottom-left, bottom-right, top-right; the sprite is cropped to the quad's size. Drawn without culling. */
    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int colour, int light,
                             float[][] corners, float width, float height, float nx, float ny, float nz) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU(Math.min(1.0F, width));
        float v0 = sprite.getV0();
        float v1 = sprite.getV(Math.min(1.0F, height));
        float[][] uvs = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        for (int i = 0; i < 4; i++) {
            buffer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(colour).setUv(uvs[i][0], uvs[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
