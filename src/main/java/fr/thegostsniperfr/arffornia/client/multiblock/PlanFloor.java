package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/** The workshop floor under a 3D view, which fades out before the edge of the view. */
public final class PlanFloor {
    private static final int REACH = 7;

    private PlanFloor() {
    }

    public static void draw(PoseStack pose, MultiBufferSource buffers, float middleX, float middleZ) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.text(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite mud = sprite(Blocks.PACKED_MUD.defaultBlockState());
        TextureAtlasSprite tile = sprite(Blocks.DEEPSLATE_TILES.defaultBlockState());
        Matrix4f matrix = new Matrix4f(pose.last().pose()).translate(middleX, 0, middleZ);
        for (int x = -REACH; x < REACH; x++) {
            for (int z = -REACH; z < REACH; z++) {
                TextureAtlasSprite sprite = Math.floorMod(x, 5) == 3 && Math.floorMod(z, 5) == 3 ? tile : mud;
                corner(consumer, matrix, x, z, sprite.getU0(), sprite.getV0());
                corner(consumer, matrix, x, z + 1, sprite.getU0(), sprite.getV1());
                corner(consumer, matrix, x + 1, z + 1, sprite.getU1(), sprite.getV1());
                corner(consumer, matrix, x + 1, z, sprite.getU1(), sprite.getV0());
            }
        }
    }

    private static void corner(VertexConsumer consumer, Matrix4f matrix, int x, int z, float u, float v) {
        float away = Mth.sqrt(x * x + z * z) / REACH;
        consumer.addVertex(matrix, x, -0.01F, z).setColor(0.66F, 0.56F, 0.51F, Math.max(0, 1 - away * away)).setUv(u, v)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static TextureAtlasSprite sprite(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
    }
}
