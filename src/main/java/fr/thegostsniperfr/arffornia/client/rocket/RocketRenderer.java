package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.rocket.RocketTimers.Mark;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSmoke;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/** Draws one moment of the show: at most five draw calls, whatever the moment. */
final class RocketRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/rocket/middle.png");
    private static final int TUBE_SIDES = 12, TUBE_RINGS = 10;
    @Nullable
    private static ShaderInstance modelShader;
    @Nullable
    private static ShaderInstance smokeShader;
    @Nullable
    private static ShaderInstance glowShader;

    @Nullable
    private static RocketMesh mesh;
    private static int texture;
    @Nullable
    private static VertexBuffer glowMesh;
    private static final Map<RocketMotion.Grade, RocketSmokeBuffer> flights = new EnumMap<>(RocketMotion.Grade.class);
    private static final Map<RocketMotion.Grade, RocketSmoke> packFlights = new EnumMap<>(RocketMotion.Grade.class);
    @Nullable
    private static RocketSmoke packResting;
    @Nullable
    private static RocketSmokeBuffer resting;
    @Nullable
    private static RocketQuality smokeQuality;
    private static final RocketPose pose = new RocketPose();
    private static final RocketLights lights = new RocketLights();
    private static final Matrix4f view = new Matrix4f();
    private static float night;
    private static double seconds;

    /** Draws the model this many times over, to measure what a heavier one would cost. */
    static int copies = 1;
    /** What the last frame drew, for the measurements. */
    static int drawCalls;
    static int quads;
    static int puffsDrawn;

    private RocketRenderer() {
    }

    static void registerShaders(RegisterShadersEvent event) throws IOException {
        close();
        ResourceProvider resources = event.getResourceProvider();
        event.registerShader(new ShaderInstance(resources, id("rocket_model"), DefaultVertexFormat.NEW_ENTITY), shader -> modelShader = shader);
        event.registerShader(new ShaderInstance(resources, id("rocket_puffs"), DefaultVertexFormat.POSITION), shader -> smokeShader = shader);
        event.registerShader(new ShaderInstance(resources, id("rocket_glow"), DefaultVertexFormat.NEW_ENTITY), shader -> glowShader = shader);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, path);
    }

    static void close() {
        closeSmoke();
        if (mesh != null) {
            mesh.close();
            mesh = null;
        }
        if (glowMesh != null) {
            glowMesh.close();
            glowMesh = null;
        }
        if (texture != 0) {
            TextureUtil.releaseTextureId(texture);
            texture = 0;
        }
    }

    private static void closeSmoke() {
        flights.values().forEach(RocketSmokeBuffer::close);
        flights.clear();
        if (resting != null) {
            resting.close();
            resting = null;
        }
    }

    private static void load() {
        try {
            mesh = new RocketMesh();
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(TEXTURE); NativeImage image = NativeImage.read(in)) {
                texture = TextureUtil.generateTextureId();
                int levels = 3;
                TextureUtil.prepareImage(texture, levels, image.getWidth(), image.getHeight());
                image.upload(0, 0, 0, false);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_LINEAR);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            }
            glowMesh = buildGlow();
        } catch (IOException e) {
            throw new IllegalStateException("The baked rocket is missing from the mod", e);
        }
    }

    /** Halo squares first, then a sheath and a core tube per flame; the shader puts each in its place. */
    private static VertexBuffer buildGlow() {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        int count = RocketLights.HALOS + RocketLights.FLAMES * 2 * TUBE_SIDES * TUBE_RINGS;
        try (ByteBufferBuilder memory = new ByteBufferBuilder(count * 4 * DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (int i = 0; i < RocketLights.HALOS; i++) {
                corner(b, -1, -1, 0, i, 2);
                corner(b, 1, -1, 0, i, 2);
                corner(b, 1, 1, 0, i, 2);
                corner(b, -1, 1, 0, i, 2);
            }
            for (int i = 0; i < RocketLights.FLAMES; i++) {
                for (int type = 0; type < 2; type++) {
                    for (int r = 0; r < TUBE_RINGS; r++) {
                        for (int s = 0; s < TUBE_SIDES; s++) {
                            double a = Math.PI * 2 * s / TUBE_SIDES, c = Math.PI * 2 * (s + 1) / TUBE_SIDES;
                            float top = (float) r / TUBE_RINGS, low = (float) (r + 1) / TUBE_RINGS;
                            corner(b, (float) Math.sin(a), top, (float) Math.cos(a), i, type);
                            corner(b, (float) Math.sin(c), top, (float) Math.cos(c), i, type);
                            corner(b, (float) Math.sin(c), low, (float) Math.cos(c), i, type);
                            corner(b, (float) Math.sin(a), low, (float) Math.cos(a), i, type);
                        }
                    }
                }
            }
            buffer.bind();
            buffer.upload(b.buildOrThrow());
            VertexBuffer.unbind();
        }
        return buffer;
    }

    private static void corner(BufferBuilder b, float x, float y, float z, int index, int type) {
        b.addVertex(x, y, z).setColor(-1).setUv(0, 0).setUv1(index, type).setLight(0).setNormal(0, 1, 0);
    }

    static RocketPose pose() {
        return pose;
    }

    /** Works out the moment once per frame, before anything asks for it (camera, drawing). */
    static void moment(RocketMotion.Grade grade, double t, double fill, double clock) {
        seconds = t;
        RocketMotion.pose(pose, grade, t, fill, clock);
    }

    /** The model and the smoke: opaque, so they go with the blocks and hide behind them. */
    static void drawSolid(ClientLevel level, Vec3 base, Vec3 camera, Matrix4f modelView, Matrix4f projection, Frustum frustum, float partial, RocketMotion.Grade grade,
                          double clock) {
        drawCalls = quads = puffsDrawn = 0;
        if (modelShader == null || smokeShader == null || glowShader == null) {
            return;
        }
        if (mesh == null) {
            load();
        }
        RocketQuality quality = RocketQuality.current();
        night = 1 - Math.clamp((level.getSkyDarken(partial) - 0.2F) / 0.8F, 0, 1);
        Vec3 eye = camera.subtract(base);
        lights.update(pose, grade, seconds, (float) (clock % 1000), night, eye, quality);
        view.set(modelView).translate((float) -eye.x, (float) -eye.y, (float) -eye.z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RocketTimers.begin(Mark.MODEL);
        model(base, eye, projection, frustum, quality);
        RocketTimers.end(Mark.MODEL);
        RocketTimers.begin(Mark.SMOKE);
        smoke(level, base, projection, frustum, partial, grade, clock, quality);
        RocketTimers.end(Mark.SMOKE);
        VertexBuffer.unbind();
    }

    private static void model(Vec3 base, Vec3 eye, Matrix4f projection, Frustum frustum, RocketQuality quality) {
        boolean site = frustum.isVisible(new AABB(base.x - 36, base.y, base.z - 24, base.x + 36, base.y + 92, base.z + 24));
        // The ship and the boosters fly far above the site; the rest of the moving parts stays with it.
        double top = 0;
        for (var part : new fr.thegostsniperfr.arffornia.rocket.RocketBone[] {fr.thegostsniperfr.arffornia.rocket.RocketBone.SHIP,
                fr.thegostsniperfr.arffornia.rocket.RocketBone.BOOSTER_L, fr.thegostsniperfr.arffornia.rocket.RocketBone.BOOSTER_R}) {
            if (pose.get(part, RocketPose.SHOWN) > 0) {
                top = Math.max(top, pose.get(part, RocketPose.Y) / 16);
            }
        }
        boolean flying = top > 0 && frustum.isVisible(new AABB(base.x - 60, base.y, base.z - 60, base.x + 60, base.y + 92 + top, base.z + 200));
        if (!site && !flying) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        double nearest = Math.max(4, Math.sqrt(square(Math.max(0, Math.abs(eye.x) - 30)) + square(Math.max(0, Math.abs(eye.z) - 20)) + square(Math.max(0, eye.y - 92))));
        // The size in blocks of one pixel at that distance: smaller faces would only shimmer.
        float smallest = (float) (nearest * 2 / projection.m11() / mc.getWindow().getHeight() * quality.pixels);
        mesh.pose(pose);
        if (RocketShaderPacks.inUse()) {
            drawCalls += RocketPackRenderer.model(mesh, TEXTURE, view, projection);
            return;
        }
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.setShaderTexture(0, texture);
        ShaderInstance shader = modelShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, mc.getWindow());
        haze(shader);
        shader.safeGetUniform("GlowColor").set(lights.glow);
        shader.apply();
        mesh.uploadMatrices(GL20.glGetUniformLocation(shader.getId(), "Bones"));
        GL20.glUniform1fv(GL20.glGetUniformLocation(shader.getId(), "Lamps"), lights.lamps);
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Lights"), lights.lights);
        for (int i = 0; i < copies; i++) {
            if (site) {
                draw(mesh.fixed, mesh.fixed.atLeast(smallest));
            }
            draw(mesh.moving, mesh.moving.atLeast(smallest));
        }
        shader.clear();
        mc.gameRenderer.lightTexture().turnOffLightLayer();
    }

    private static double square(double v) {
        return v * v;
    }

    private static void draw(RocketMesh.Part part, int count) {
        part.buffer.bind();
        part.draw(count);
        drawCalls++;
        quads += count;
    }

    private static void haze(ShaderInstance shader) {
        float end = RenderSystem.getShaderFogEnd();
        // Water, lava and blindness bring the fog close and must hide the rocket; the edge of the view distance must not.
        boolean thick = end < 60;
        shader.safeGetUniform("HazeStart").set(thick ? RenderSystem.getShaderFogStart() : 200);
        shader.safeGetUniform("HazeEnd").set(thick ? end : 700);
        shader.safeGetUniform("HazeMost").set(thick ? 1 : 0.55F);
    }

    private static void smoke(ClientLevel level, Vec3 base, Matrix4f projection, Frustum frustum, float partial, RocketMotion.Grade grade, double clock, RocketQuality quality) {
        if (!frustum.isVisible(new AABB(base.x - 110, base.y - 2, base.z - 110, base.x + 110, base.y + 420, base.z + 200))) {
            return;
        }
        boolean flight = seconds >= 0 && seconds < grade.end;
        if (RocketShaderPacks.inUse()) {
            packSmoke(flight, grade, clock);
            return;
        }
        if (smokeQuality != quality) {
            closeSmoke();
            smokeQuality = quality;
        }
        ShaderInstance shader = smokeShader;
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, projection, Minecraft.getInstance().getWindow());
        haze(shader);
        float day = 1 - night;
        double sun = level.getSunAngle(partial);
        shader.safeGetUniform("GlowColor").set(lights.glow);
        shader.safeGetUniform("Teal").set(grade == RocketMotion.Grade.STAGE ? 1F : 0F);
        shader.safeGetUniform("Ambient").set(0.1F + 0.74F * day, 0.12F + 0.75F * day, 0.18F + 0.74F * day);
        shader.safeGetUniform("Sun").set(0.05F + 0.42F * day, 0.06F + 0.4F * day, 0.09F + 0.34F * day);
        shader.safeGetUniform("SunDirection").set((float) -Math.sin(sun) * 0.8F, Math.max(0.35F, (float) Math.abs(Math.cos(sun))), 0.35F);
        if (flight) {
            RocketSmokeBuffer smoke = flights.computeIfAbsent(grade, g -> new RocketSmokeBuffer(RocketSmoke.flight(g, quality.puffs), shader.getId()));
            puffs(shader, smoke, (float) seconds, 0, 0, smoke.smoke.first(seconds), smoke.smoke.end(seconds));
        }
        if (!flight || seconds < grade.ignition + 0.1) {
            if (resting == null) {
                resting = new RocketSmokeBuffer(RocketSmoke.resting(quality.puffs), shader.getId());
            }
            puffs(shader, resting, (float) (clock % 800), RocketSmoke.REST_LOOP, pose.vent * 0.95F + 0.02F, 0, resting.smoke.count);
        }
    }

    private static void packSmoke(boolean flight, RocketMotion.Grade grade, double clock) {
        if (flight) {
            RocketSmoke smoke = packFlights.computeIfAbsent(grade, g -> RocketSmoke.flight(g, RocketPackRenderer.PUFFS));
            puffsDrawn += RocketPackRenderer.smoke(smoke, seconds, 0, 0, view, smoke.first(seconds), smoke.end(seconds), lights.lights, lights.glow);
        } else {
            if (packResting == null) {
                packResting = RocketSmoke.resting(RocketPackRenderer.PUFFS);
            }
            puffsDrawn += RocketPackRenderer.smoke(packResting, clock % 800, RocketSmoke.REST_LOOP, pose.vent, view, 0, packResting.count, lights.lights, lights.glow);
        }
        drawCalls++;
    }

    private static void puffs(ShaderInstance shader, RocketSmokeBuffer smoke, float time, float loop, float vent, int first, int end) {
        if (end <= first) {
            return;
        }
        shader.safeGetUniform("Seconds").set(time);
        shader.safeGetUniform("Loop").set(loop);
        shader.safeGetUniform("Vent").set(vent);
        shader.apply();
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Lights"), lights.lights);
        smoke.draw(first, end);
        shader.clear();
        drawCalls++;
        puffsDrawn += end - first;
    }

    /** Flames and halos, after everything opaque and translucent. */
    static void drawGlow(Matrix4f projection, double clock, RocketMotion.Grade grade) {
        if (glowMesh == null || glowShader == null || !lights.burning && !lights.shining) {
            return;
        }
        RocketTimers.begin(Mark.GLOW);
        if (RocketShaderPacks.inUse()) {
            if (lights.burning) {
                RocketPackRenderer.flames(lights.flames, lights.glow, view);
                drawCalls++;
            }
            RocketTimers.end(Mark.GLOW);
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        ShaderInstance shader = glowShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("Clock").set((float) (clock % 100));
        shader.safeGetUniform("Teal").set(grade == RocketMotion.Grade.STAGE ? 1F : 0F);
        shader.apply();
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Flames"), lights.flames);
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Halos"), lights.halos);
        glowMesh.bind();
        int count = RocketLights.HALOS + (lights.burning ? RocketLights.FLAMES * 2 * TUBE_SIDES * TUBE_RINGS : 0);
        RenderSystem.drawElements(GL11.GL_TRIANGLES, count * 6, RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType);
        VertexBuffer.unbind();
        shader.clear();
        drawCalls++;
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RocketTimers.end(Mark.GLOW);
    }
}
