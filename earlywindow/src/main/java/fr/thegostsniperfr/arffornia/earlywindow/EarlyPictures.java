package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The title screen's own pictures of one place, copied into this jar at build time: decoded beside the render thread,
 * premultiplied like {@code TitleTextures} does. A picture that is missing or broken is logged and simply not drawn.
 */
final class EarlyPictures implements TitleScenery.Pictures, AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("ArfforniaEarlyWindow");
    private static final int[] WORD_SIZE = { 2245, 280 };

    private record Pixels(ByteBuffer data, int w, int h) {}

    private final Map<String, Integer> ids = new HashMap<>();
    private final Map<String, CompletableFuture<Pixels>> decoding = new LinkedHashMap<>();
    private final String name;
    @Nullable private final TitleArt art;

    EarlyPictures(String place) {
        art = art();
        name = art == null || art.places().containsKey(place) ? place : EarlyOptions.FIRST_PLACE;
        List<String> files = new ArrayList<>(List.of(TitleScenery.WORD));
        TitleArt.Place p = place();
        if (p != null) {
            files.add(name + ".jpg");
            for (int i = 0; i < p.regions().size(); i++) files.add(name + "_" + i + ".jpg");
            if (p.near() != null) files.add(name + "_near.png");
        }
        for (String file : files) decoding.put(file, CompletableFuture.supplyAsync(() -> decode(file), EarlyPictures::start));
    }

    private static void start(Runnable work) {
        Thread thread = new Thread(work, "Arffornia early pictures");
        thread.setDaemon(true);
        thread.start();
    }

    @Nullable
    private static TitleArt art() {
        try {
            return TitleArt.parse(new String(bytes("menu/menu.json"), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            LOGGER.error("No description of the places: the loading window stays plain", e);
            return null;
        }
    }

    String name() {
        return name;
    }

    @Nullable
    TitleArt.Place place() {
        return art == null ? null : art.places().get(name);
    }

    int[] word() {
        return art == null ? WORD_SIZE : art.word();
    }

    @Override
    public int id(String file) {
        return ids.getOrDefault(file, 0);
    }

    /** Waits for the decoding. Render thread. */
    void upload() {
        decoding.forEach((file, pixels) -> {
            try {
                ids.put(file, upload(pixels.join()));
            } catch (RuntimeException e) {
                LOGGER.error("Loading window picture {} is unreadable", file, e);
            }
        });
        decoding.clear();
    }

    static byte[] bytes(String resource) throws IOException {
        try (InputStream in = EarlyPictures.class.getResourceAsStream("/arffornia_earlywindow/" + resource)) {
            if (in == null) throw new IOException("Missing resource " + resource);
            return in.readAllBytes();
        }
    }

    private static Pixels decode(String file) {
        ByteBuffer in = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            byte[] encoded = bytes("menu/" + file);
            in = MemoryUtil.memAlloc(encoded.length).put(encoded).flip();
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            ByteBuffer data = STBImage.stbi_load_from_memory(in, w, h, stack.mallocInt(1), 4);
            if (data == null) throw new IllegalStateException(STBImage.stbi_failure_reason());
            if (file.endsWith(".png")) premultiply(data);
            return new Pixels(data, w.get(0), h.get(0));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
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

    /** Minecraft leaves the row length and the skips of its last upload, a frame of an animated texture for one. */
    static void wholePictures() {
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
        glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
        glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
    }

    private static int upload(Pixels p) {
        try {
            int id = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, id);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            wholePictures();
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, p.w(), p.h(), 0, GL_RGBA, GL_UNSIGNED_BYTE, p.data());
            glGenerateMipmap(GL_TEXTURE_2D);
            glBindTexture(GL_TEXTURE_2D, 0);
            return id;
        } finally {
            STBImage.stbi_image_free(p.data());
        }
    }

    @Override
    public void close() {
        ids.values().forEach(id -> glDeleteTextures(id));
        ids.clear();
        decoding.values().forEach(d -> d.thenAccept(p -> STBImage.stbi_image_free(p.data())));
        decoding.clear();
    }
}
