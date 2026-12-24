package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.logging.LogUtils;
import fr.thegostsniperfr.arffornia.Arffornia;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * The title screen's pictures: decoded off the render thread, uploaded one a frame, with premultiplied alpha so that
 * mipmaps keep clean outlines. They stay loaded while the player goes through the menus and are dropped on joining a world.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class TitleTextures {
    static final String PLATES = "plates.png";
    private static final String DIR = "textures/gui/title/menu/";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<String, Integer> IDS = new HashMap<>();
    private static final Map<String, CompletableFuture<Pixels>> DECODING = new HashMap<>();
    @Nullable private static TitleArt art;
    private static boolean uploadedThisFrame, all;

    private record Pixels(ByteBuffer data, int w, int h) {}

    private TitleTextures() {}

    static TitleArt art() {
        if (art == null) art = TitleArt.parse(new String(bytes("menu.json"), StandardCharsets.UTF_8));
        return art;
    }

    /** {@code everything}: upload whatever is decoded at once, while the loading window still hides a slow frame. */
    static void newFrame(boolean everything) {
        uploadedThisFrame = false;
        all = everything;
    }

    /** Starts to decode the pictures of one place and of the menu. */
    static void prepare(String place) {
        TitleArt.Place p = art().places().get(place);
        decoding(place + ".jpg");
        for (int i = 0; i < p.regions().size(); i++) decoding(place + "_" + i + ".jpg");
        if (p.near() != null) decoding(place + "_near.png");
        decoding(TitleScenery.WORD);
        decoding(PLATES);
        art().stages().forEach((name, stage) -> {
            decoding("stage_" + name + ".png");
            if (stage.anim() != null) decoding("stage_" + name + "_anim.png");
        });
    }

    @Nullable
    private static CompletableFuture<Pixels> decoding(String file) {
        return IDS.containsKey(file) ? null : DECODING.computeIfAbsent(file, f -> CompletableFuture.supplyAsync(() -> decode(f), Util.backgroundExecutor()));
    }

    /** The GL texture of {@code file}, or 0 while it is on its way (or cannot be read). Render thread. */
    static int id(String file) {
        Integer id = IDS.get(file);
        if (id != null) return id;
        CompletableFuture<Pixels> decoding = decoding(file);
        if (uploadedThisFrame && !all || !decoding.isDone()) return 0;
        DECODING.remove(file);
        int uploaded = 0;
        try {
            uploaded = upload(decoding.join(), !file.equals(PLATES));
            uploadedThisFrame = true;
        } catch (RuntimeException e) {
            LOGGER.error("Title screen picture {} is unreadable", file, e);
        }
        IDS.put(file, uploaded);
        return uploaded;
    }

    /** Frees the pictures of one place. */
    static void release(String place) {
        IDS.entrySet().removeIf(e -> {
            boolean gone = e.getKey().startsWith(place + ".") || e.getKey().startsWith(place + "_");
            if (gone && e.getValue() != 0) TextureUtil.releaseTextureId(e.getValue());
            return gone;
        });
    }

    @SubscribeEvent
    public static void onJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        IDS.values().stream().filter(id -> id != 0).forEach(TextureUtil::releaseTextureId);
        IDS.clear();
        DECODING.values().forEach(d -> d.thenAccept(p -> MemoryUtil.memFree(p.data())));
        DECODING.clear();
    }

    private static byte[] bytes(String file) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, DIR + file))) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** PNG or JPEG through STB: NativeImage only reads PNG. */
    private static Pixels decode(String file) {
        byte[] encoded = bytes(file);
        ByteBuffer in = MemoryUtil.memAlloc(encoded.length).put(encoded).flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            ByteBuffer decoded = STBImage.stbi_load_from_memory(in, w, h, stack.mallocInt(1), 4);
            if (decoded == null) throw new IllegalStateException(STBImage.stbi_failure_reason());
            ByteBuffer data = MemoryUtil.memAlloc(decoded.remaining());
            MemoryUtil.memCopy(decoded, data);
            STBImage.stbi_image_free(decoded);
            if (file.endsWith(".png")) premultiply(data);
            return new Pixels(data, w.get(0), h.get(0));
        } finally {
            MemoryUtil.memFree(in);
        }
    }

    private static void premultiply(ByteBuffer data) {
        for (int i = 0; i < data.capacity(); i += 4) {
            int a = data.get(i + 3) & 0xff;
            if (a == 255) continue;
            for (int c = 0; c < 3; c++) data.put(i + c, (byte) ((data.get(i + c) & 0xff) * a / 255));
        }
    }

    private static int upload(Pixels p, boolean smooth) {
        try {
            int levels = smooth ? 31 - Integer.numberOfLeadingZeros(Math.max(p.w(), p.h())) : 0;
            int id = TextureUtil.generateTextureId();
            TextureUtil.prepareImage(id, levels, p.w(), p.h());
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._texSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, p.w(), p.h(), GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MemoryUtil.memAddress(p.data()));
            if (smooth) GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, smooth ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            return id;
        } finally {
            MemoryUtil.memFree(p.data());
        }
    }
}
