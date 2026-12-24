package fr.thegostsniperfr.arffornia.client.report;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.report.ProblemReports;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** A game picture as a JPEG small enough for a problem report. */
final class ScreenshotJpeg {
    private static final int MAX_WIDTH = 1280;
    private static final int MAX_HEIGHT = 1280;
    private static final int[] QUALITIES = {80, 60, 40, 20};

    private ScreenshotJpeg() {
    }

    /** Closes {@code picture}. Null when no quality fits the limit. */
    static byte @Nullable [] encode(NativeImage picture) {
        try (picture) {
            float scale = Math.min(1, Math.min(MAX_WIDTH / (float) picture.getWidth(), MAX_HEIGHT / (float) picture.getHeight()));
            int width = Math.max(1, Math.round(picture.getWidth() * scale));
            int height = Math.max(1, Math.round(picture.getHeight() * scale));
            try (NativeImage small = new NativeImage(width, height, false)) {
                picture.resizeSubRectTo(0, 0, picture.getWidth(), picture.getHeight(), small);
                ByteBuffer rgb = MemoryUtil.memAlloc(width * height * 3);
                try {
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            int abgr = small.getPixelRGBA(x, y);
                            rgb.put((byte) abgr).put((byte) (abgr >> 8)).put((byte) (abgr >> 16));
                        }
                    }
                    rgb.flip();
                    for (int quality : QUALITIES) {
                        byte[] jpeg = write(rgb, width, height, quality);
                        if (jpeg != null && jpeg.length <= ProblemReports.MAX_SCREENSHOT_BYTES) {
                            return jpeg;
                        }
                    }
                    return null;
                } finally {
                    MemoryUtil.memFree(rgb);
                }
            }
        }
    }

    private static byte @Nullable [] write(ByteBuffer rgb, int width, int height, int quality) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (STBIWriteCallback callback = STBIWriteCallback.create((context, data, size) -> {
            byte[] chunk = new byte[size];
            STBIWriteCallback.getData(data, size).get(chunk);
            out.writeBytes(chunk);
        })) {
            return STBImageWrite.stbi_write_jpg_to_func(callback, 0, width, height, 3, rgb, quality) != 0 ? out.toByteArray() : null;
        }
    }
}
