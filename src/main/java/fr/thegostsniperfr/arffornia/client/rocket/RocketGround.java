package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;

/** The top of the land around a site, one face a column, read once when its flames light: what they shine on. */
final class RocketGround implements AutoCloseable {
    /** Each pass can at most double what is on the screen. */
    static final int PASSES = 2;
    /** In blocks from the rocket; {@code rocket_ground.vsh} fades to nothing by then. */
    private static final int RADIUS = 36;

    private final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
    private final int quads;

    RocketGround(ClientLevel level, RocketView site) {
        int count = 0;
        int middleX = Mth.floor(site.centre.x), middleZ = Mth.floor(site.centre.z), foot = Mth.floor(site.centre.y);
        try (ByteBufferBuilder memory = new ByteBufferBuilder(4 * RADIUS * RADIUS * 4 * DefaultVertexFormat.POSITION.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int x = middleX - RADIUS; x <= middleX + RADIUS; x++) {
                for (int z = middleZ - RADIUS; z <= middleZ + RADIUS; z++) {
                    if (Mth.square(x - middleX) + Mth.square(z - middleZ) > RADIUS * RADIUS) {
                        continue;
                    }
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    if (level.getBlockState(at.set(x, top - 1, z)).getBlock() instanceof SpaceElevatorPartBlock) {
                        // The site's own blocks show nothing: the land is under them.
                        top = foot;
                    }
                    for (int corner = 0; corner < 4; corner++) {
                        Vec3 point = site.toModel(new Vec3(x + (corner >> 1), top, z + (corner + 1 >> 1 & 1)));
                        builder.addVertex((float) point.x, (float) point.y, (float) point.z);
                    }
                    count++;
                }
            }
            buffer.bind();
            buffer.upload(builder.buildOrThrow());
            VertexBuffer.unbind();
        }
        quads = count;
    }

    void draw() {
        buffer.bind();
        RenderSystem.drawElements(GL11.GL_TRIANGLES, quads * 6, RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType);
        VertexBuffer.unbind();
    }

    @Override
    public void close() {
        buffer.close();
    }
}
