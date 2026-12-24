package fr.thegostsniperfr.arffornia.client.screen.smelter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.math.MathValue;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.Color;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The screen model of a machine ({@code geo/gui/<machine>.geo.json}, Arffornia_Assets {@code <machine>_cutaway.mjs}), drawn
 * only by its screen (spec 032: no world renderer may load a {@code geo/gui} model). It is a separate model from the world one, so nothing set here reaches a machine in the world.
 * No GeckoLib controller runs: the screen poses every animated bone itself each frame, from the model's own animations
 * sampled at the screen's clocks, so the opening plays at the configured speed and the loops follow the real machine.
 * The pose of each {@code loc_*} bone is read during the same pass, where the screen draws real items and pins labels.
 */
final class CutawayModel {
    /** The moving parts outside the machine: its screen model has them, and its world model's clips move them. */
    static final Set<String> OUTSIDE = Set.of("ore_belt", "ore_ride", "heat_needle", "tap_valve_wheel");

    /** A bone's pose for one frame: position in px, turn in radians from the pose it is modelled in, scale, hidden. */
    static final class Pose {
        float x, y, z;
        float rx, ry, rz;
        float sx = 1, sy = 1, sz = 1;
        boolean hidden;

        void reset() {
            x = y = z = 0;
            rx = ry = rz = 0;
            sx = sy = sz = 1;
            hidden = false;
        }
    }

    private final String name;
    private final ResourceLocation geo;
    private final ResourceLocation animations;
    private final ResourceLocation worldAnimations;
    private final ResourceLocation texture;
    private final Map<String, Pose> poses = new HashMap<>();
    private final Map<String, Vector3f> locators = new HashMap<>();
    private final Animatable animatable = new Animatable();
    private final Renderer renderer;
    private int tint = 0xFFFFFFFF;
    /** Set for the pass that draws only the shell, see-through, while it melts away in the arrival. */
    private boolean shellPass;

    CutawayModel(String name) {
        this.name = name;
        this.geo = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "geo/gui/" + name + ".geo.json");
        this.animations = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "animations/gui/" + name + ".animation.json");
        this.worldAnimations = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "animations/block/" + name + ".animation.json");
        this.texture = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/gui/cutaway/" + name + ".png");
        this.renderer = new Renderer(new Model());
    }

    void loadTexture() {
        Minecraft.getInstance().getTextureManager().getTexture(texture);
    }

    Pose pose(String bone) {
        return poses.computeIfAbsent(bone, b -> new Pose());
    }

    void resetPoses() {
        poses.values().forEach(Pose::reset);
    }

    /** Multiplies every face's colour this frame (ARGB); white draws the texture as it is. */
    void tint(int argb) {
        tint = argb;
    }

    /** Samples {@code animation} at {@code seconds} into the poses of the bones it moves (linear between keys). */
    void sample(String animation, double seconds) {
        BakedAnimations baked = GeckoLibCache.getBakedAnimations().get(animations);
        Animation anim = baked == null ? null : baked.getAnimation("animation." + name + "_cutaway." + animation);
        if (anim == null) {
            return;
        }
        double ticks = Math.max(0, Math.min(seconds * 20, anim.length()));
        for (BoneAnimation bone : anim.boneAnimations()) {
            Pose pose = pose(bone.boneName());
            var position = bone.positionKeyFrames();
            if (!position.xKeyframes().isEmpty()) {
                pose.x = (float) at(position.xKeyframes(), ticks, 0);
                pose.y = (float) at(position.yKeyframes(), ticks, 0);
                pose.z = (float) at(position.zKeyframes(), ticks, 0);
            }
            var scale = bone.scaleKeyFrames();
            if (!scale.xKeyframes().isEmpty()) {
                pose.sx = (float) at(scale.xKeyframes(), ticks, 1);
                pose.sy = (float) at(scale.yKeyframes(), ticks, 1);
                pose.sz = (float) at(scale.zKeyframes(), ticks, 1);
            }
        }
    }

    /** Moves the {@link #OUTSIDE} parts as the machine in the world does {@code seconds} into its clip {@code animation}. */
    void sampleOutside(String animation, double seconds) {
        BakedAnimations baked = GeckoLibCache.getBakedAnimations().get(worldAnimations);
        Animation anim = baked == null ? null : baked.getAnimation("animation." + name + "." + animation);
        if (anim == null) {
            return;
        }
        double ticks = Math.max(0, Math.min(seconds * 20, anim.length()));
        for (BoneAnimation bone : anim.boneAnimations()) {
            if (!OUTSIDE.contains(bone.boneName())) {
                continue;
            }
            Pose pose = pose(bone.boneName());
            var position = bone.positionKeyFrames();
            if (!position.xKeyframes().isEmpty()) {
                pose.x = (float) at(position.xKeyframes(), ticks, 0);
                pose.y = (float) at(position.yKeyframes(), ticks, 0);
                pose.z = (float) at(position.zKeyframes(), ticks, 0);
            }
            var rotation = bone.rotationKeyFrames();
            if (!rotation.xKeyframes().isEmpty()) {
                pose.rx = (float) at(rotation.xKeyframes(), ticks, 0);
                pose.ry = (float) at(rotation.yKeyframes(), ticks, 0);
                pose.rz = (float) at(rotation.zKeyframes(), ticks, 0);
            }
        }
    }

    private static double at(List<Keyframe<MathValue>> frames, double ticks, double rest) {
        double start = 0;
        for (Keyframe<MathValue> frame : frames) {
            double end = start + frame.length();
            if (ticks <= end) {
                double k = frame.length() > 0 ? (ticks - start) / frame.length() : 1;
                return frame.startValue().get() + (frame.endValue().get() - frame.startValue().get()) * k;
            }
            start = end;
        }
        return frames.isEmpty() ? rest : frames.getLast().endValue().get();
    }

    /** Draws the model with the poses set for this frame and records the locators, in the pose stack's space. */
    void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick) {
        locators.clear();
        renderer.render(poseStack, animatable, buffers, null, null, packedLight, partialTick);
    }

    /**
     * Draws only the shell halves, see-through at the tint's alpha, over a model drawn without them: the front wall
     * melting away in the arrival. Locators are left as the main pass recorded them.
     */
    void renderShell(PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick) {
        shellPass = true;
        try {
            renderer.render(poseStack, animatable, buffers, null, null, packedLight, partialTick);
        } finally {
            shellPass = false;
        }
    }

    /** Takes the recorded locators through a projective lens, after a pass drawn in a camera's view space. */
    void projectLocators(org.joml.Matrix4fc lens) {
        locators.values().forEach(lens::transformProject);
    }

    /** A locator's position in the space the model was drawn in (GUI pixels), or null when the model has no such bone. */
    @Nullable
    Vector3f locator(String name) {
        return locators.get(name);
    }

    private final class Model extends GeoModel<Animatable> {
        @Override
        public ResourceLocation getModelResource(Animatable animatable) {
            return geo;
        }

        @Override
        public ResourceLocation getTextureResource(Animatable animatable) {
            return texture;
        }

        @Override
        public ResourceLocation getAnimationResource(Animatable animatable) {
            return animations;
        }
    }

    private final class Renderer extends GeoObjectRenderer<Animatable> {
        Renderer(GeoModel<Animatable> model) {
            super(model);
        }

        /** Culled: the shell's faces towards the inside are never drawn, so the cut shows its section, not its back. */
        @Override
        public RenderType getRenderType(Animatable animatable, ResourceLocation texture, @Nullable MultiBufferSource buffers, float partialTick) {
            return shellPass ? RenderType.entityTranslucent(texture) : RenderType.entityCutout(texture);
        }

        @Override
        public Color getRenderColor(Animatable animatable, float partialTick, int packedLight) {
            return new Color(tint);
        }

        @Override
        public void renderRecursively(PoseStack poseStack, Animatable animatable, GeoBone bone, RenderType renderType,
                                      MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender, float partialTick,
                                      int packedLight, int packedOverlay, int colour) {
            Pose pose = poses.get(bone.getName());
            boolean wasHidden = bone.isHidden();
            if (shellPass && bone.getParent() == null) {
                if (!bone.getName().startsWith("shell_")) {
                    return;
                }
                bone.updatePosition(0, 0, 0);
                bone.updateScale(1, 1, 1);
                bone.setHidden(false);
            } else if (pose != null) {
                bone.updatePosition(pose.x, pose.y, pose.z);
                bone.updateScale(pose.sx, pose.sy, pose.sz);
                if (OUTSIDE.contains(bone.getName())) {
                    bone.saveInitialSnapshot();
                    var modelled = bone.getInitialSnapshot();
                    bone.updateRotation(modelled.getRotX() + pose.rx, modelled.getRotY() + pose.ry, modelled.getRotZ() + pose.rz);
                }
                bone.setHidden(pose.hidden);
            }
            if (!isReRender && !shellPass && bone.getName().startsWith("loc_")) {
                poseStack.pushPose();
                RenderUtil.prepMatrixForBone(poseStack, bone);
                locators.put(bone.getName(), poseStack.last().pose().transformPosition(bone.getPivotX() / 16F, bone.getPivotY() / 16F, bone.getPivotZ() / 16F, new Vector3f()));
                poseStack.popPose();
            }
            try {
                super.renderRecursively(poseStack, animatable, bone, renderType, buffers, buffer, isReRender, partialTick, packedLight,
                        packedOverlay, colour);
            } finally {
                bone.setHidden(wasHidden);
            }
        }
    }

    private static final class Animatable implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return 0;
        }
    }
}
