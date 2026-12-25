package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.Set;

/**
 * The cubes of a machine that show at least one glowing pixel. GeckoLib's glow layer draws the whole model a second time
 * with a texture that is empty nearly everywhere, so every other cube costs a full transform and shows nothing.
 */
final class GlowingCubes {
    /** Whether a pixel of the glow mask is lit. */
    interface Mask {
        int width();

        int height();

        boolean isLit(int x, int y);
    }

    private GlowingCubes() {
    }

    /** Null when the mask cannot be read: the caller then draws everything, as GeckoLib does. */
    @Nullable
    static Set<GeoCube> of(BakedGeoModel model, ResourceLocation texture) {
        ResourceLocation mask = texture.withPath(path -> path.replace(".png", "_glowmask.png"));
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(mask);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            return of(model.topLevelBones(), new Mask() {
                @Override
                public int width() {
                    return image.getWidth();
                }

                @Override
                public int height() {
                    return image.getHeight();
                }

                @Override
                public boolean isLit(int x, int y) {
                    return image.getPixelRGBA(x, y) != 0;
                }
            });
        } catch (IOException e) {
            Arffornia.LOGGER.warn("Glow mask {} is unreadable: the glow layer draws the whole machine", mask, e);
            return null;
        }
    }

    static Set<GeoCube> of(Collection<GeoBone> bones, Mask mask) {
        Set<GeoCube> glowing = Collections.newSetFromMap(new IdentityHashMap<>());
        for (GeoBone bone : bones) {
            for (GeoCube cube : bone.getCubes()) {
                if (isGlowing(cube, mask)) {
                    glowing.add(cube);
                }
            }
            glowing.addAll(of(bone.getChildBones(), mask));
        }
        return glowing;
    }

    private static boolean isGlowing(GeoCube cube, Mask mask) {
        for (GeoQuad quad : cube.quads()) {
            if (quad != null && isGlowing(quad, mask)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGlowing(GeoQuad quad, Mask mask) {
        float left = 1, top = 1, right = 0, bottom = 0;
        for (GeoVertex vertex : quad.vertices()) {
            left = Math.min(left, vertex.texU());
            right = Math.max(right, vertex.texU());
            top = Math.min(top, vertex.texV());
            bottom = Math.max(bottom, vertex.texV());
        }
        int endX = Math.min(mask.width(), (int) Math.ceil(right * mask.width()));
        int endY = Math.min(mask.height(), (int) Math.ceil(bottom * mask.height()));
        for (int y = Math.max(0, (int) Math.floor(top * mask.height())); y < endY; y++) {
            for (int x = Math.max(0, (int) Math.floor(left * mask.width())); x < endX; x++) {
                if (mask.isLit(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }
}
