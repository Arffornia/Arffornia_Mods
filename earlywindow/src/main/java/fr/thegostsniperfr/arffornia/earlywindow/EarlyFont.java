package fr.thegostsniperfr.arffornia.earlywindow;

import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.util.freetype.FreeType.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import net.neoforged.fml.earlydisplay.SimpleBufferBuilder;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;

/**
 * One of the title screen's font files at one size, only with the characters this window writes. Rasterised by FreeType as
 * Minecraft does: another library draws other letter widths, and small texts would look double while this window fades.
 * Sizes and positions are physical pixels.
 */
final class EarlyFont implements AutoCloseable {
    private static final int GAP = 2;

    /** The bitmap's place in the atlas and its upper left corner from the pen, y downwards. */
    private record Glyph(int u, int v, int w, int h, int left, int top, float advance) {}

    private final Map<Integer, Glyph> glyphs = new HashMap<>();
    private final int texture;
    private final int atlasSize;

    /** {@code pixels} an em. */
    EarlyFont(String file, int pixels, int[] alphabet) {
        ByteBuffer ttf = load(file);
        long library = 0;
        FT_Face face = null;
        ByteBuffer atlas = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var pointer = stack.mallocPointer(1);
            check(FT_Init_FreeType(pointer));
            library = pointer.get(0);
            check(FT_New_Memory_Face(library, ttf, 0, pointer));
            face = FT_Face.create(pointer.get(0));
            check(FT_Set_Pixel_Sizes(face, pixels, pixels));
            int size = 256;
            while (!pack(face, alphabet, size, null)) size *= 2;
            atlasSize = size;
            atlas = MemoryUtil.memCalloc(size * size);
            pack(face, alphabet, size, atlas);
            texture = upload(atlas);
        } finally {
            MemoryUtil.memFree(atlas);
            if (face != null) FT_Done_Face(face);
            if (library != 0) FT_Done_FreeType(library);
            MemoryUtil.memFree(ttf);
        }
    }

    private static void check(int error) {
        if (error != 0) throw new IllegalStateException("FreeType error " + error);
    }

    private static ByteBuffer load(String file) {
        try {
            byte[] bytes = EarlyPictures.bytes("font/" + file);
            return MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Rows of glyphs; without {@code atlas} only tells whether they fit. */
    private boolean pack(FT_Face face, int[] alphabet, int size, ByteBuffer atlas) {
        int x = GAP, y = GAP, row = 0;
        for (int cp : alphabet) {
            int index = FT_Get_Char_Index(face, cp);
            if (index == 0) continue;
            check(FT_Load_Glyph(face, index, FT_LOAD_RENDER));
            var slot = face.glyph();
            var bitmap = slot.bitmap();
            int w = bitmap.width(), h = bitmap.rows(), pitch = bitmap.pitch();
            if (x + w + GAP > size) {
                x = GAP;
                y += row + GAP;
                row = 0;
            }
            if (x + w + GAP > size || y + h + GAP > size) return false;
            if (atlas != null) {
                ByteBuffer source = w * h == 0 ? null : bitmap.buffer(pitch * h);
                for (int line = 0; line < h; line++) MemoryUtil.memCopy(MemoryUtil.memAddress(source, line * pitch), MemoryUtil.memAddress(atlas, (y + line) * size + x), w);
                glyphs.put(cp, new Glyph(x, y, w, h, slot.bitmap_left(), -slot.bitmap_top(), slot.advance().x() / 64f));
            }
            x += w + GAP;
            row = Math.max(row, h);
        }
        return true;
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

    float width(String text) {
        float width = 0;
        for (int cp : text.codePoints().toArray()) {
            Glyph g = glyphs.get(plain(cp));
            if (g != null) width += g.advance();
        }
        return width;
    }

    /** Emits the quads of one line that starts at ({@code left}, {@code baseline}), turned by {@code degrees} and scaled around (cx, cy). */
    void draw(SimpleBufferBuilder bb, String text, float left, float baseline, int colour, float cx, float cy, float degrees, float scale) {
        float c = (float) Math.cos(Math.toRadians(degrees)) * scale, n = (float) Math.sin(Math.toRadians(degrees)) * scale, x = left - cx, y = baseline - cy;
        for (int cp : text.codePoints().toArray()) {
            Glyph g = glyphs.get(plain(cp));
            if (g == null) continue;
            if (g.w() > 0) {
                // A pixel of the empty gap around, so that turned letters have soft edges.
                float x0 = x + g.left() - 1, y0 = y + g.top() - 1, x1 = x0 + g.w() + 2, y1 = y0 + g.h() + 2, s = atlasSize;
                float u0 = (g.u() - 1) / s, v0 = (g.v() - 1) / s, u1 = (g.u() + g.w() + 1) / s, v1 = (g.v() + g.h() + 1) / s;
                corner(bb, x0, y0, cx, cy, c, n, u0, v0, colour);
                corner(bb, x1, y0, cx, cy, c, n, u1, v0, colour);
                corner(bb, x0, y1, cx, cy, c, n, u0, v1, colour);
                corner(bb, x1, y1, cx, cy, c, n, u1, v1, colour);
            }
            x += g.advance();
        }
    }

    private static void corner(SimpleBufferBuilder bb, float dx, float dy, float cx, float cy, float c, float n, float u, float v, int colour) {
        bb.pos(cx + dx * c - dy * n, cy + dx * n + dy * c).tex(u, v).colour(colour).endVertex();
    }

    @Override
    public void close() {
        glDeleteTextures(texture);
    }
}
