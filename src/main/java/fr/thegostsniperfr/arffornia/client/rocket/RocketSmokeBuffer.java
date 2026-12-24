package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import fr.thegostsniperfr.arffornia.rocket.RocketSmoke;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/** A cube and a list of puffs on the card: one draw places a cube per puff, and the shader does the rest. */
final class RocketSmokeBuffer implements AutoCloseable {
    private static final String[] PER_PUFF = {"Birth", "Speed", "Size", "Misc"};
    private static final int[][] SIDES = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    final RocketSmoke smoke;
    private final int array = GlStateManager._glGenVertexArrays();
    private final int cube = GlStateManager._glGenBuffers();
    private final int index = GlStateManager._glGenBuffers();
    private final int puffs = GlStateManager._glGenBuffers();
    private final int[] locations = new int[PER_PUFF.length];

    RocketSmokeBuffer(RocketSmoke smoke, int program) {
        this.smoke = smoke;
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(array);
        FloatBuffer corners = MemoryUtil.memAllocFloat(24 * 6);
        ByteBuffer order = MemoryUtil.memAlloc(36);
        for (int s = 0; s < 6; s++) {
            int[] n = SIDES[s];
            // u and v span the side so that u x v = n: the outer face turns counter-clockwise.
            int[] u = {Math.abs(n[1]) + Math.abs(n[2]), 0, Math.abs(n[0])};
            int[] v = {n[1] * u[2] - n[2] * u[1], n[2] * u[0] - n[0] * u[2], n[0] * u[1] - n[1] * u[0]};
            for (int c = 0; c < 4; c++) {
                float a = c == 0 || c == 3 ? -0.5F : 0.5F, b = c < 2 ? -0.5F : 0.5F;
                for (int k = 0; k < 3; k++) {
                    corners.put(n[k] * 0.5F + u[k] * a + v[k] * b);
                }
                corners.put(n[0]).put(n[1]).put(n[2]);
            }
            for (int k : new int[] {0, 1, 2, 2, 3, 0}) {
                order.put((byte) (s * 4 + k));
            }
        }
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, cube);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, corners.flip(), GL15.GL_STATIC_DRAW);
        attribute(program, "Position", 0);
        attribute(program, "Normal", 12);
        GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, index);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, order.flip(), GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(corners);
        MemoryUtil.memFree(order);

        FloatBuffer data = MemoryUtil.memAllocFloat(smoke.puffs.length).put(smoke.puffs).flip();
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, puffs);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(data);
        for (int i = 0; i < PER_PUFF.length; i++) {
            locations[i] = GL20.glGetAttribLocation(program, PER_PUFF[i]);
            GL20.glEnableVertexAttribArray(locations[i]);
            GL33.glVertexAttribDivisor(locations[i], 1);
        }
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GlStateManager._glBindVertexArray(0);
    }

    private static void attribute(int program, String name, long offset) {
        int location = GL20.glGetAttribLocation(program, name);
        GL20.glEnableVertexAttribArray(location);
        GL20.glVertexAttribPointer(location, 3, GL11.GL_FLOAT, false, 24, offset);
    }

    /** The list is sorted by birth, so what is alive is one range: the attributes start at its first puff. */
    void draw(int first, int end) {
        if (end <= first) {
            return;
        }
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(array);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, puffs);
        for (int i = 0; i < PER_PUFF.length; i++) {
            GL20.glVertexAttribPointer(locations[i], 4, GL11.GL_FLOAT, false, RocketSmoke.STRIDE * 4, (long) first * RocketSmoke.STRIDE * 4 + i * 16L);
        }
        GL31.glDrawElementsInstanced(GL11.GL_TRIANGLES, 36, GL11.GL_UNSIGNED_BYTE, 0, end - first);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GlStateManager._glBindVertexArray(0);
    }

    @Override
    public void close() {
        GlStateManager._glDeleteVertexArrays(array);
        GlStateManager._glDeleteBuffers(cube);
        GlStateManager._glDeleteBuffers(index);
        GlStateManager._glDeleteBuffers(puffs);
    }
}
