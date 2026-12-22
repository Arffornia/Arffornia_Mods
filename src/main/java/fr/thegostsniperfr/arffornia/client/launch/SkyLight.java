package fr.thegostsniperfr.arffornia.client.launch;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The light a launch is seen in: the clouds' own colour, so it is right at noon, at dusk, at night and in the rain. */
final class SkyLight {
    /** Under a full night the clouds are nearly black; the moon keeps a trail readable. */
    private static final float NIGHT_FLOOR = 0.24F;

    float r;
    float g;
    float b;
    /** 1 at noon, 0 at midnight. */
    float day;

    void read(ClientLevel level, float partialTick, SkyBrush brush) {
        Vec3 cloud = level.getCloudColor(partialTick);
        float moon = NIGHT_FLOOR * (1 - 0.35F * level.getRainLevel(partialTick));
        r = Math.max((float) cloud.x, moon * 0.88F);
        g = Math.max((float) cloud.y, moon * 0.94F);
        b = Math.max((float) cloud.z, moon * 1.1F);
        day = Mth.clamp(Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) * 2 + 0.5F, 0, 1);
        float[] fog = RenderSystem.getShaderFogColor();
        brush.haze[0] = fog[0];
        brush.haze[1] = fog[1];
        brush.haze[2] = fog[2];
        brush.hazeAmount = 0.45F * level.getRainLevel(partialTick);
    }
}
