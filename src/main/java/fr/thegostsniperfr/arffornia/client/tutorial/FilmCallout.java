package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What a film's caption names: the outline of its box in the world and a line from it to the caption, like the part
 * lines of the machine screens. Both are worked out again each frame from the matrices the world was just drawn with, so
 * they stay on the thing while the camera moves, and are cut to the part of the screen left free by the bars and the caption.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class FilmCallout {
    record Point(float x, float y) {
    }

    /** The part of the screen the outline may use, in GUI pixels. */
    record Area(float left, float top, float right, float bottom) {
    }

    private static final float NEAR = 0.05F;
    private static final int SHADE = 0x0E0A12;
    private static final float MARK = 3;

    private static final Matrix4f WORLD_TO_CLIP = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;

    private FilmCallout() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && TutorialCamera.active()) {
            WORLD_TO_CLIP.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
            camera = event.getCamera().getPosition();
        }
    }

    /**
     * Draws the callout of {@code box} from the caption's top middle ({@code fromX}, {@code fromY}); {@code drawn} goes from 0 to 1 as
     * the line reaches the thing, then its outline comes up.
     */
    static void draw(GuiGraphics g, AABB box, Area area, float fromX, float fromY, float drawn, float alpha) {
        List<Point> outline = outline(WORLD_TO_CLIP, camera, box, g.guiWidth(), g.guiHeight(), area);
        if (outline.size() < 3 || drawn <= 0) {
            return;
        }
        Point end = anchor(outline, fromX, fromY);
        float reach = Math.min(1, drawn * 2);
        float x = fromX + (end.x() - fromX) * reach;
        float y = fromY + (end.y() - fromY) * reach;
        float around = alpha * Math.max(0, drawn * 2 - 1);
        for (int pass = 0; pass < 2; pass++) {
            boolean isShade = pass == 0;
            float width = isShade ? 3 : 1.25F;
            if (around > 0) {
                int colour = isShade ? colour(around * 0.6F, SHADE) : colour(around, ArfTokens.ACCENT);
                for (int i = 0; i < outline.size(); i++) {
                    Point a = outline.get(i);
                    Point b = outline.get((i + 1) % outline.size());
                    if (!isCut(a, b, area)) {
                        ArfKit.stroke(g, colour, a.x(), a.y(), b.x(), b.y(), width);
                    }
                }
            }
            ArfKit.stroke(g, isShade ? colour(alpha * 0.6F, SHADE) : colour(alpha, ArfTokens.ACCENT), fromX, fromY, x, y, width);
        }
        if (reach == 1) {
            mark(g, end, MARK + 1, colour(alpha, SHADE));
            mark(g, end, MARK, colour(alpha, ArfTokens.ACCENT));
        }
    }

    private static void mark(GuiGraphics g, Point at, float r, int colour) {
        ArfKit.polygon(g, colour, at.x(), at.y() - r, at.x() + r, at.y(), at.x(), at.y() + r, at.x() - r, at.y());
    }

    private static int colour(float alpha, int rgb) {
        return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }

    /** The box's silhouette on a screen of {@code width} x {@code height}, cut to {@code area}; empty when none of it is in there. */
    static List<Point> outline(Matrix4f worldToClip, Vec3 camera, AABB box, float width, float height, Area area) {
        Vector4f[] clip = new Vector4f[8];
        for (int i = 0; i < 8; i++) {
            Vector4f at = new Vector4f((float) (((i & 1) == 0 ? box.minX : box.maxX) - camera.x), (float) (((i & 2) == 0 ? box.minY : box.maxY) - camera.y),
                    (float) (((i & 4) == 0 ? box.minZ : box.maxZ) - camera.z), 1);
            clip[i] = worldToClip.transform(at);
        }
        List<Point> corners = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            if (clip[i].w >= NEAR) {
                corners.add(onScreen(clip[i], width, height));
            }
            for (int axis = 1; axis < 8; axis <<= 1) {
                int other = i | axis;
                if (other != i && clip[i].w >= NEAR != clip[other].w >= NEAR) {
                    float k = (NEAR - clip[i].w) / (clip[other].w - clip[i].w);
                    corners.add(onScreen(new Vector4f(clip[i]).lerp(clip[other], k), width, height));
                }
            }
        }
        List<Point> cut = hull(corners);
        for (int side = 0; side < 4; side++) {
            cut = cut(cut, side, area);
        }
        return cut;
    }

    private static Point onScreen(Vector4f at, float width, float height) {
        return new Point((at.x / at.w + 1) / 2 * width, (1 - at.y / at.w) / 2 * height);
    }

    /** Whether the edge is only where the free area ends, not the thing's own side. */
    static boolean isCut(Point a, Point b, Area area) {
        for (int side = 0; side < 4; side++) {
            if (Math.abs(inside(a, side, area)) < 0.01F && Math.abs(inside(b, side, area)) < 0.01F) {
                return true;
            }
        }
        return false;
    }

    /** Andrew's monotone chain. */
    private static List<Point> hull(List<Point> points) {
        if (points.size() < 3) {
            return List.of();
        }
        List<Point> sorted = points.stream().sorted(Comparator.comparingDouble(Point::x).thenComparingDouble(Point::y)).toList();
        List<Point> hull = new ArrayList<>(chain(sorted));
        hull.addAll(chain(sorted.reversed()));
        return hull;
    }

    private static List<Point> chain(List<Point> sorted) {
        List<Point> chain = new ArrayList<>();
        for (Point p : sorted) {
            while (chain.size() >= 2 && turn(chain.get(chain.size() - 2), chain.getLast(), p) <= 0) {
                chain.removeLast();
            }
            chain.add(p);
        }
        chain.removeLast();
        return chain;
    }

    private static float turn(Point a, Point b, Point c) {
        return (b.x() - a.x()) * (c.y() - a.y()) - (b.y() - a.y()) * (c.x() - a.x());
    }

    private static List<Point> cut(List<Point> polygon, int side, Area area) {
        List<Point> kept = new ArrayList<>();
        for (int i = 0; i < polygon.size(); i++) {
            Point a = polygon.get(i);
            Point b = polygon.get((i + 1) % polygon.size());
            float da = inside(a, side, area);
            float db = inside(b, side, area);
            if (da >= 0) {
                kept.add(a);
            }
            if (da >= 0 != db >= 0) {
                float k = da / (da - db);
                kept.add(new Point(a.x() + (b.x() - a.x()) * k, a.y() + (b.y() - a.y()) * k));
            }
        }
        return kept;
    }

    /** How far inside {@code side} of the area the point is. */
    private static float inside(Point p, int side, Area area) {
        return switch (side) {
            case 0 -> p.x() - area.left();
            case 1 -> area.right() - p.x();
            case 2 -> p.y() - area.top();
            default -> area.bottom() - p.y();
        };
    }

    /** Where the straight line from the caption to the middle of the outline meets it. */
    static Point anchor(List<Point> outline, float fromX, float fromY) {
        float mx = 0;
        float my = 0;
        for (Point p : outline) {
            mx += p.x() / outline.size();
            my += p.y() / outline.size();
        }
        float nearest = 1;
        for (int i = 0; i < outline.size(); i++) {
            Point a = outline.get(i);
            Point b = outline.get((i + 1) % outline.size());
            float ex = b.x() - a.x();
            float ey = b.y() - a.y();
            float cross = (mx - fromX) * ey - (my - fromY) * ex;
            if (Math.abs(cross) < 1e-4F) {
                continue;
            }
            float along = ((a.x() - fromX) * ey - (a.y() - fromY) * ex) / cross;
            float onEdge = ((a.x() - fromX) * (my - fromY) - (a.y() - fromY) * (mx - fromX)) / cross;
            if (along >= 0 && along < nearest && onEdge >= 0 && onEdge <= 1) {
                nearest = along;
            }
        }
        return new Point(fromX + (mx - fromX) * nearest, fromY + (my - fromY) * nearest);
    }
}
