package fr.thegostsniperfr.arffornia.client.rocket;

import org.joml.Vector3f;
import net.minecraft.util.Mth;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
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
import fr.thegostsniperfr.arffornia.rocket.FarView;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketSmoke;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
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
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Draws the sites around: at most five draw calls for each, whatever the moment. */
final class RocketRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/rocket/site.png");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int TUBE_SIDES = 12, TUBE_RINGS = 10;
    @Nullable
    private static ShaderInstance modelShader;
    @Nullable
    private static ShaderInstance smokeShader;
    @Nullable
    private static ShaderInstance glowShader;

    /** One per level of site, read when the first site of that level is drawn. */
    private static final RocketMesh[] meshes = new RocketMesh[RocketSite.LEVELS.size()];
    private static int texture;
    @Nullable
    private static VertexBuffer glowMesh;
    private static final Map<RocketMotion.Timing, RocketSmokeBuffer> flights = new HashMap<>();
    private static final Map<RocketMotion.Timing, RocketSmoke> packFlights = new HashMap<>();
    private static final Map<RocketSite.Level, RocketSmokeBuffer> resting = new HashMap<>();
    private static final Map<RocketSite.Level, RocketSmoke> packResting = new HashMap<>();
    @Nullable
    private static RocketQuality smokeQuality;
    private static final Vector3f[] SUNLIGHT = {new Vector3f(0.2F, 1, -0.7F).normalize(), new Vector3f(-0.2F, 1, 0.7F).normalize()};
    /** Half the widest site, and its height. */
    private static final double HALF = 44, HEIGHT = 92;
    /** How much of the floodlights the smoke around the deck catches. */
    private static final float SITE_LIGHT = 0.6F;
    private static float night;

    /** What the flames of a night flight light around each site, while they burn. */
    private static final Map<RocketView, RocketGround> grounds = new HashMap<>();
    @Nullable
    private static ShaderInstance groundShader;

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
        event.registerShader(new ShaderInstance(resources, id("rocket_ground"), DefaultVertexFormat.POSITION), shader -> groundShader = shader);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, path);
    }

    static void close() {
        closeSmoke();
        grounds.values().forEach(RocketGround::close);
        grounds.clear();
        for (int i = 0; i < meshes.length; i++) {
            if (meshes[i] != null) {
                meshes[i].close();
                meshes[i] = null;
            }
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
        resting.values().forEach(RocketSmokeBuffer::close);
        resting.clear();
    }

    private static RocketMesh mesh(int level) {
        if (meshes[level] == null) {
            try {
                meshes[level] = new RocketMesh(level);
            } catch (IOException e) {
                throw new IllegalStateException("The baked rocket is missing from the mod", e);
            }
        }
        return meshes[level];
    }

    private static void load() {
        try {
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

    /** The models and the smoke: opaque, so they go with the blocks and hide behind them. */
    static void drawSolid(ClientLevel level, Collection<RocketView> sites, Vec3 camera, Matrix4f modelView, Matrix4f projection, Frustum frustum, float partial, double clock) {
        drawCalls = quads = puffsDrawn = 0;
        if (modelShader == null || smokeShader == null || glowShader == null) {
            return;
        }
        if (texture == 0) {
            load();
        }
        grounds.entrySet().removeIf(entry -> {
            boolean isOver = !RocketClient.sites().contains(entry.getKey()) || !entry.getKey().lights.burning;
            if (isOver) {
                entry.getValue().close();
            }
            return isOver;
        });
        RocketQuality quality = RocketQuality.current();
        night = 1 - Math.clamp((level.getSkyDarken(partial) - 0.2F) / 0.8F, 0, 1);
        for (RocketView site : sites) {
            RocketMesh mesh = mesh(site.level().index());
            mesh.pose(site);
            site.lights.update(mesh.model, site.pose, site.timing, site.seconds, (float) (clock % 1000), night, site.toModel(camera), quality);
            place(site, camera, modelView);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RocketTimers.begin(Mark.MODEL);
        sites.forEach(site -> model(site, site.toModel(camera), projection, frustum, quality, 0));
        // The buffers also hold what the game has yet to draw, which must not go through the lens of a far launch.
        if (sites.stream().noneMatch(site -> site.isFar)) {
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            for (RocketView site : sites) {
                RocketMesh mesh = mesh(site.level().index());
                mesh.pose(site);
                site.goods.draw(site, mesh.model, camera, buffers);
            }
            buffers.endBatch();
        }
        // The game's own render types leave it off, and the smoke would then cover what stands in front of it.
        RenderSystem.enableDepthTest();
        RocketTimers.end(Mark.MODEL);
        RocketTimers.begin(Mark.SMOKE);
        for (RocketView site : sites) {
            if (!site.isFar && site.phase >= ElevatorPhases.LAST && site.lights.burning && night > 0.05F && groundShader != null && !RocketShaderPacks.inUse()) {
                ground(site, projection);
            }
        }
        for (RocketView site : sites) {
            if (site.phase >= ElevatorPhases.LAST) {
                smoke(level, site, projection, frustum, partial, clock, quality);
            }
        }
        RocketTimers.end(Mark.SMOKE);
        VertexBuffer.unbind();
    }

    /** A site that is not built yet, as a see-through screen of dots in {@code tint}'s colour. */
    static void drawGhost(RocketView site, Vec3 camera, Matrix4f modelView, Matrix4f projection, Frustum frustum, Vector3f tint) {
        if (modelShader == null || RocketShaderPacks.inUse()) {
            return;
        }
        if (texture == 0) {
            load();
        }
        place(site, camera, modelView);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        modelShader.safeGetUniform("GhostTint").set(tint.x, tint.y, tint.z);
        model(site, site.toModel(camera), projection, frustum, RocketQuality.current(), 1);
        VertexBuffer.unbind();
    }

    private static void place(RocketView site, Vec3 camera, Matrix4f modelView) {
        Vec3 from = site.centre.subtract(camera);
        site.matrix.set(modelView).translate((float) from.x, (float) from.y, (float) from.z).rotateY(-site.yaw * Mth.DEG_TO_RAD);
    }

    private static AABB around(Vec3 centre, double side, double height) {
        return new AABB(centre.x - side, centre.y - 2, centre.z - side, centre.x + side, centre.y + height, centre.z + side);
    }

    private static void model(RocketView site, Vec3 eye, Matrix4f projection, Frustum frustum, RocketQuality quality, float ghost) {
        RocketPose pose = site.pose;
        RocketLights lights = site.lights;
        boolean isGroundSeen = !site.isFar && frustum.isVisible(around(site.centre, HALF, HEIGHT));
        // The ship and the boosters fly far above the site; the rest of the moving parts stays with it.
        double top = 0, nearestFlying = Double.POSITIVE_INFINITY;
        for (var part : new RocketBone[] {RocketBone.SHIP,
                RocketBone.BOOSTER_L, RocketBone.BOOSTER_R}) {
            if (pose.get(part, RocketPose.SHOWN) > 0) {
                top = Math.max(top, pose.get(part, RocketPose.Y) / 16);
                nearestFlying = Math.min(nearestFlying, fromHull(eye, pose, part, site.level().tip() / 16));
            }
        }
        boolean flying = (top > 0 || site.isFar) && frustum.isVisible(around(site.centre, 200, HEIGHT + top));
        if (!isGroundSeen && !flying) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        double nearest = Math.max(4, Math.sqrt(square(Math.max(0, Math.abs(eye.x) - HALF)) + square(Math.max(0, Math.abs(eye.z) - 20)) + square(Math.max(0, eye.y - HEIGHT))));
        // The size in blocks of one pixel one block away: faces smaller than it at their distance would only shimmer.
        double pixel = 2 / projection.m11() / mc.getWindow().getHeight() * quality.pixels;
        float smallest = (float) (nearest * pixel);
        // The guided view flies beside the rocket, far from the site.
        float smallestMoving = (float) (Math.max(4, Math.min(nearest, nearestFlying)) * pixel);
        RocketMesh mesh = mesh(site.level().index());
        mesh.pose(site);
        if (RocketShaderPacks.inUse()) {
            drawCalls += RocketPackRenderer.model(mesh, site.colour, TEXTURE, site.matrix, projection);
            return;
        }
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.setShaderTexture(0, texture);
        ShaderInstance shader = modelShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, site.matrix, projection, mc.getWindow());
        haze(shader);
        lit(shader, lights);
        paint(shader, site.colour);
        shader.safeGetUniform("Ghost").set(ghost);
        for (int i = 0; i < SUNLIGHT.length; i++) {
            shader.safeGetUniform("Light" + i + "_Direction").set(site.directionToModel(SUNLIGHT[i].x, SUNLIGHT[i].y, SUNLIGHT[i].z).toVector3f());
        }
        shader.apply();
        upload(shader, mesh, lights);
        for (int i = 0; i < copies; i++) {
            if (isGroundSeen) {
                draw(mesh.fixed, mesh.fixed.atLeast(smallest));
            }
            draw(mesh.moving, mesh.moving.atLeast(smallestMoving));
        }
        shader.clear();
        mc.gameRenderer.lightTexture().turnOffLightLayer();
    }

    /** Blocks from the eye to the upright hull of a flying part. */
    private static double fromHull(Vec3 eye, RocketPose pose, RocketBone part, double tall) {
        double foot = (RocketMotion.PAD + pose.get(part, RocketPose.Y)) / 16, up = Math.max(0, Math.max(foot - eye.y, eye.y - foot - tall));
        return Math.sqrt(square(eye.x - pose.get(part, RocketPose.X) / 16) + square(eye.z - pose.get(part, RocketPose.Z) / 16) + square(up));
    }

    /** Before the shader is applied. */
    private static void lit(ShaderInstance shader, RocketLights lights) {
        shader.safeGetUniform("GlowColor").set(lights.glow);
        shader.safeGetUniform("FlameReach").set(lights.flameReach);
        shader.safeGetUniform("FlameSoftness").set(lights.flameSoftness);
        shader.safeGetUniform("FloodCount").set((float) lights.floodCount);
        shader.safeGetUniform("FloodColor").set(RocketLights.FLOOD_COLOR);
    }

    private static void paint(ShaderInstance shader, TeamColour colour) {
        shader.safeGetUniform("TeamColor").set(Vec3.fromRGB24(colour.rgb).toVector3f());
        shader.safeGetUniform("InkColor").set(Vec3.fromRGB24(colour.ink).toVector3f());
    }

    /** Once the shader is applied: arrays are not in the game's own list of uniforms. */
    private static void upload(ShaderInstance shader, RocketMesh mesh, RocketLights lights) {
        mesh.uploadMatrices(GL20.glGetUniformLocation(shader.getId(), "Bones"));
        GL20.glUniform1fv(GL20.glGetUniformLocation(shader.getId(), "Lamps"), lights.lamps);
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Lights"), lights.lights);
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Floods"), lights.floods);
    }

    /**
     * The site small, in the open screen's own light: neither the world's haze nor its night reach it. What is not built
     * yet stands behind as dots in {@code tint}'s colour. {@code site.matrix} is already set.
     */
    static void drawInGui(RocketView site, Matrix4f projection, float clock, Vector3f tint) {
        if (modelShader == null) {
            return;
        }
        if (texture == 0) {
            load();
        }
        RocketMesh mesh = mesh(site.level().index());
        site.lights.update(mesh.model, site.pose, site.timing, site.seconds, clock, 0, new Vec3(60, 50, 60), RocketQuality.current());
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        guiPass(site, mesh, projection, site.phase, 0);
        if (site.phase < ElevatorPhases.LAST) {
            // the built parts are in both passes: at the same depth they must stay solid
            RenderSystem.depthFunc(GL11.GL_LESS);
            modelShader.safeGetUniform("GhostTint").set(tint.x, tint.y, tint.z);
            guiPass(site, mesh, projection, ElevatorPhases.LAST, 1);
        }
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        VertexBuffer.unbind();
    }

    private static void guiPass(RocketView site, RocketMesh mesh, Matrix4f projection, int phase, float ghost) {
        mesh.pose(site.pose, phase, 0);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderTexture(2, WHITE);
        ShaderInstance shader = modelShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, site.matrix, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("HazeMost").set(0F);
        lit(shader, site.lights);
        paint(shader, site.colour);
        shader.safeGetUniform("Ghost").set(ghost);
        for (int i = 0; i < SUNLIGHT.length; i++) {
            shader.safeGetUniform("Light" + i + "_Direction").set(SUNLIGHT[i]);
        }
        shader.apply();
        upload(shader, mesh, site.lights);
        draw(mesh.fixed, mesh.fixed.sizes.length);
        draw(mesh.moving, mesh.moving.sizes.length);
        shader.clear();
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

    private static void smoke(ClientLevel level, RocketView site, Matrix4f projection, Frustum frustum, float partial, double clock, RocketQuality quality) {
        boolean flight = site.flying();
        if (!frustum.isVisible(flight ? around(site.centre, 200, site.isFar ? FarView.HIGHEST : 420) : around(site.centre, HALF, HEIGHT))) {
            return;
        }
        RocketMotion.Timing timing = site.timing;
        RocketLights lights = site.lights;
        double seconds = site.seconds;
        if (RocketShaderPacks.inUse()) {
            packSmoke(site, clock);
            return;
        }
        if (smokeQuality != quality) {
            closeSmoke();
            smokeQuality = quality;
        }
        ShaderInstance shader = smokeShader;
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, site.matrix, projection, Minecraft.getInstance().getWindow());
        haze(shader);
        float day = 1 - night;
        double sun = level.getSunAngle(partial);
        shader.safeGetUniform("GlowColor").set(lights.glow);
        shader.safeGetUniform("FlameReach").set(lights.flameReach);
        shader.safeGetUniform("FlameSoftness").set(lights.flameSoftness);
        float spill = night * SITE_LIGHT;
        shader.safeGetUniform("SiteLight").set(RocketLights.FLOOD_COLOR[0] * spill, RocketLights.FLOOD_COLOR[1] * spill, RocketLights.FLOOD_COLOR[2] * spill);
        shader.safeGetUniform("Teal").set(timing.grade == RocketMotion.Grade.STAGE ? 1F : 0F);
        shader.safeGetUniform("SmokeRise").set(site.smokeFrom, site.smokeWhole);
        shader.safeGetUniform("Ambient").set(0.1F + 0.74F * day, 0.12F + 0.75F * day, 0.18F + 0.74F * day);
        shader.safeGetUniform("Sun").set(0.05F + 0.42F * day, 0.06F + 0.4F * day, 0.09F + 0.34F * day);
        shader.safeGetUniform("SunDirection").set(site.directionToModel(-Math.sin(sun) * 0.8, Math.max(0.35, Math.abs(Math.cos(sun))), 0.35).toVector3f());
        if (flight) {
            RocketSmokeBuffer smoke = flights.computeIfAbsent(timing, g -> new RocketSmokeBuffer(RocketSmoke.flight(g, quality.puffs), shader.getId()));
            puffs(shader, lights, smoke, (float) seconds, 0, 0, smoke.smoke.first(seconds), smoke.smoke.end(seconds));
        }
        if (!site.isFar && (!flight || seconds < timing.ignition + 0.1)) {
            RocketSmokeBuffer steam = resting.computeIfAbsent(site.level(), at -> new RocketSmokeBuffer(RocketSmoke.resting(at, quality.puffs), shader.getId()));
            puffs(shader, lights, steam, (float) (clock % 800), RocketSmoke.REST_LOOP, site.pose.vent * 0.95F + 0.02F, 0, steam.smoke.count);
        }
    }

    private static void packSmoke(RocketView site, double clock) {
        RocketLights lights = site.lights;
        if (site.flying()) {
            RocketSmoke smoke = packFlights.computeIfAbsent(site.timing, g -> RocketSmoke.flight(g, RocketPackRenderer.PUFFS));
            puffsDrawn += RocketPackRenderer.smoke(smoke, site.seconds, 0, 0, site.matrix, smoke.first(site.seconds), smoke.end(site.seconds), lights.lights, lights.glow, site.smokeFrom, site.smokeWhole);
        } else {
            RocketSmoke steam = packResting.computeIfAbsent(site.level(), at -> RocketSmoke.resting(at, RocketPackRenderer.PUFFS));
            puffsDrawn += RocketPackRenderer.smoke(steam, clock % 800, RocketSmoke.REST_LOOP, site.pose.vent, site.matrix, 0, steam.count, lights.lights, lights.glow, site.smokeFrom, site.smokeWhole);
        }
        drawCalls++;
    }

    private static void puffs(ShaderInstance shader, RocketLights lights, RocketSmokeBuffer smoke, float time, float loop, float vent, int first, int end) {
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

    /** Multiplies what is already on the screen, so that grass, sand and stone keep their own colours: before the smoke, which it would tint. */
    private static void ground(RocketView site, Matrix4f projection) {
        RocketGround ground = grounds.computeIfAbsent(site, at -> new RocketGround(Minecraft.getInstance().level, at));
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ONE);
        ShaderInstance shader = groundShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, site.matrix, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("GlowColor").set(site.lights.glow);
        shader.safeGetUniform("Night").set(night);
        shader.apply();
        GL20.glUniform4fv(GL20.glGetUniformLocation(shader.getId(), "Lights"), site.lights.lights);
        for (int pass = 0; pass < RocketGround.PASSES; pass++) {
            ground.draw();
            drawCalls++;
        }
        shader.clear();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    /** Flames and halos, after everything opaque and translucent. */
    static void drawGlow(RocketView site, Matrix4f projection, double clock) {
        RocketLights lights = site.lights;
        if (glowMesh == null || glowShader == null || !lights.burning && !lights.shining) {
            return;
        }
        RocketTimers.begin(Mark.GLOW);
        if (RocketShaderPacks.inUse()) {
            if (lights.burning) {
                RocketPackRenderer.flames(lights.flames, lights.glow, site.matrix);
                drawCalls++;
            }
            RocketTimers.end(Mark.GLOW);
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        ShaderInstance shader = glowShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, site.matrix, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("Clock").set((float) (clock % 100));
        shader.safeGetUniform("Teal").set(site.timing.grade == RocketMotion.Grade.STAGE ? 1F : 0F);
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
