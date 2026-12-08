package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;

/**
 * Draws block quads see-through: the block renderer always passes full alpha, this scales it. The tint multiplies
 * every quad, since the block renderer applies its own colour only to quads with a tint index.
 */
final class GhostVertexConsumer implements VertexConsumer {
    private final VertexConsumer delegate;
    private final float alpha;
    private final float red;
    private final float green;
    private final float blue;

    GhostVertexConsumer(VertexConsumer delegate, float alpha) {
        this(delegate, alpha, 1.0F, 1.0F, 1.0F);
    }

    GhostVertexConsumer(VertexConsumer delegate, float alpha, float red, float green, float blue) {
        this.delegate = delegate;
        this.alpha = alpha;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    @Override
    public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, float alpha,
                            int[] lightmap, int packedOverlay, boolean readAlpha) {
        delegate.putBulkData(pose, quad, brightness, red * this.red, green * this.green, blue * this.blue, alpha * this.alpha,
                lightmap, packedOverlay, readAlpha);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return delegate.addVertex(x, y, z);
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return delegate.setColor(red, green, blue, alpha);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return delegate.setUv(u, v);
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return delegate.setUv1(u, v);
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return delegate.setUv2(u, v);
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return delegate.setNormal(x, y, z);
    }
}
