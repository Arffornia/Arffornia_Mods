package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.stb.STBTruetype.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import net.neoforged.fml.earlydisplay.SimpleBufferBuilder;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTTPackContext;
import org.lwjgl.stb.STBTTPackRange;
import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * One of the title screen's font files at one size, only with the characters this window writes. FML's SimpleFont covers
 * ASCII, which cannot write French. Sizes and positions are physical pixels.
 */
final class EarlyFont implements AutoCloseable {
    private static final int MAX_ATLAS = 4096;
    private final int[] alphabet;
    private final int texture;
    private int atlasSize = 256;
    private final STBTTPackedchar.Buffer chars;

    /** {@code pixels} an em, as in CSS; {@code alphabet} sorted. */
    EarlyFont(String file, int pixels, int[] alphabet) {
        ByteBuffer ttf = load(file);
        this.alphabet = drawable(ttf, alphabet);
        alphabet = this.alphabet;
        IntBuffer codepoints = MemoryUtil.memAllocInt(alphabet.length).put(alphabet).flip();
        chars = STBTTPackedchar.malloc(alphabet.length);
        ByteBuffer bitmap = null;
        try {
            do {
                atlasSize *= 2;
                MemoryUtil.memFree(bitmap);
                bitmap = MemoryUtil.memCalloc(atlasSize * atlasSize);
            } while (!pack(ttf, pixels, codepoints, bitmap) && atlasSize < MAX_ATLAS);
            texture = upload(bitmap);
        } finally {
            MemoryUtil.memFree(bitmap);
            MemoryUtil.memFree(codepoints);
            MemoryUtil.memFree(ttf);
        }
    }

    private static int[] drawable(ByteBuffer ttf, int[] wanted) {
        try (STBTTFontinfo info = STBTTFontinfo.malloc()) {
            if (!stbtt_InitFont(info, ttf)) throw new IllegalStateException("Bad font");
            return java.util.Arrays.stream(wanted).filter(cp -> stbtt_FindGlyphIndex(info, cp) != 0).toArray();
        }
    }

    private static ByteBuffer load(String file) {
        try {
            byte[] bytes = EarlyPictures.bytes("font/" + file);
            return MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private boolean pack(ByteBuffer ttf, int pixels, IntBuffer codepoints, ByteBuffer bitmap) {
        try (STBTTPackContext pc = STBTTPackContext.malloc(); STBTTPackRange.Buffer ranges = STBTTPackRange.calloc(1)) {
            // A negative size is stb_truetype's STBTT_POINT_SIZE: em size, like CSS font-size.
            ranges.get(0).font_size(-pixels).first_unicode_codepoint_in_range(0)
                    .array_of_unicode_codepoints(codepoints).num_chars(alphabet.length).chardata_for_range(chars);
            stbtt_PackBegin(pc, bitmap, atlasSize, atlasSize, 0, 1, 0L);
            stbtt_PackSetOversampling(pc, 2, 1);
            boolean fits = stbtt_PackFontRanges(pc, ttf, 0, ranges);
            stbtt_PackEnd(pc);
            return fits;
        }
    }

    private int upload(ByteBuffer bitmap) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, atlasSize, atlasSize, 0, GL_RED, GL_UNSIGNED_BYTE, bitmap);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glBindTexture(GL_TEXTURE_2D, 0);
        return id;
    }

    int texture() {
        return texture;
    }

    /** The no-break spaces of French texts are as wide as a space. */
    static int plain(int codepoint) {
        return codepoint == 0xA0 || codepoint == 0x202F ? ' ' : codepoint;
    }

    private int index(int codepoint) {
        return java.util.Arrays.binarySearch(alphabet, plain(codepoint));
    }

    float width(String text) {
        float width = 0;
        for (int cp : text.codePoints().toArray()) {
            int i = index(cp);
            if (i >= 0) width += chars.get(i).xadvance();
        }
        return width;
    }

    /** Emits the quads of one line, its baseline starting at ({@code left}, {@code baseline}), turned by {@code degrees} around (cx, cy). */
    void draw(SimpleBufferBuilder bb, String text, float left, float baseline, int colour, float cx, float cy, float degrees, float scale) {
        float c = (float) Math.cos(Math.toRadians(degrees)) * scale, n = (float) Math.sin(Math.toRadians(degrees)) * scale;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var x = stack.floats(left);
            var y = stack.floats(baseline);
            STBTTAlignedQuad q = STBTTAlignedQuad.malloc(stack);
            for (int cp : text.codePoints().toArray()) {
                int i = index(cp);
                if (i < 0) continue;
                stbtt_GetPackedQuad(chars, atlasSize, atlasSize, i, x, y, q, false);
                corner(bb, q.x0() - cx, q.y0() - cy, cx, cy, c, n, q.s0(), q.t0(), colour);
                corner(bb, q.x1() - cx, q.y0() - cy, cx, cy, c, n, q.s1(), q.t0(), colour);
                corner(bb, q.x0() - cx, q.y1() - cy, cx, cy, c, n, q.s0(), q.t1(), colour);
                corner(bb, q.x1() - cx, q.y1() - cy, cx, cy, c, n, q.s1(), q.t1(), colour);
            }
        }
    }

    private static void corner(SimpleBufferBuilder bb, float dx, float dy, float cx, float cy, float c, float n, float u, float v, int colour) {
        bb.pos(cx + dx * c - dy * n, cy + dx * n + dy * c).tex(u, v).colour(colour).endVertex();
    }

    @Override
    public void close() {
        glDeleteTextures(texture);
        chars.free();
    }
}
