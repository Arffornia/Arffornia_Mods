package fr.thegostsniperfr.arffornia.client.rules;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.ponder.ArfforniaPonder;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The pictures of the rules page (spec 023): small live scenes drawn from the game's own block and item models, so they
 * follow the models and the resource pack. A rule with a Ponder scene names it, for the page to open on click.
 */
public final class RulePictures {
    private static final List<ItemStack> HEADS = List.of(head("4f3a1c2e-0000-4000-8000-000000000001"), head("4f3a1c2e-0000-4000-8000-000000000007"),
            head("4f3a1c2e-0000-4000-8000-00000000000c"));

    private RulePictures() {
    }

    /** The Ponder scene that shows a rule in motion, if any. */
    public static Optional<ResourceLocation> scene(String ruleId) {
        return Optional.ofNullable(switch (ruleId) {
            case "elevator", "goals", "delivery" -> ArfforniaPonder.SPACE_ELEVATOR;
            case "stages" -> ArfforniaPonder.STAGE_BAND;
            case "locked" -> ArfforniaPonder.CRAFTER;
            default -> null;
        });
    }

    /** Draws the picture of a rule in the box {@code x, y, w, h}, clipped to it; {@code time} in ticks animates it. */
    public static void draw(GuiGraphics graphics, String ruleId, int x, int y, int w, int h, float time) {
        ArfKit.scissor(graphics, x, y, x + w, y + h);
        Picture picture = new Picture(graphics, x + w / 2f, y + h / 2f, Math.min(w, h * 1.6f) / 100f, time);
        switch (ruleId) {
            case "elevator" -> spaceElevator(picture);
            case "goals" -> goals(picture);
            case "delivery" -> delivery(picture);
            case "stages" -> stages(picture);
            case "locked" -> locked(picture);
            default -> teams(picture);
        }
        graphics.disableScissor();
    }

    private static void spaceElevator(Picture p) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(p.time / 12f);
        p.beam(0, -60, -14, 5, 0x0040E0D0, (int) (0x50 + 0x40 * pulse) << 24 | 0x40E0D0);
        p.block(ModBlocks.SPACE_ELEVATOR.get().defaultBlockState(), 0, 2, 30);
    }

    private static void goals(Picture p) {
        p.line(-30, 14, 0, -12, 0xFF8F7D8A);
        p.line(0, -12, 30, 14, 0xFF8F7D8A);
        p.node(new ItemStack(Items.IRON_INGOT), -30, 14, false, true);
        p.node(new ItemStack(ModItems.DRIVE_CORE.get()), 0, -12, true, false);
        p.node(new ItemStack(Items.REDSTONE), 30, 14, false, false);
        Component key = Keybindings.OPEN_GRAPH_KEY.getTranslatedKeyMessage();
        p.keyCap(key, -40, -30);
    }

    private static void delivery(Picture p) {
        float t = (p.time % 40f) / 40f;
        p.item(new ItemStack(Items.IRON_INGOT), -34 + 22 * t, -6 - 6 * t, 20);
        p.item(new ItemStack(Items.COPPER_INGOT), -40 + 22 * t, 12 - 6 * t, 20);
        p.arrow(-16, 2, 4, 2, 0xFFFF8C2E);
        p.block(ModBlocks.SPACE_ELEVATOR.get().defaultBlockState(), 20, 2, 28);
        p.check(4, -24);
    }

    private static void stages(Picture p) {
        p.band(-46, -22, 58, 9, 0.8f);
        p.item(new ItemStack(ModItems.SEED_CORE.get()), 30, 0, 22);
        p.plus(30, 14);
        p.block(ModBlocks.SPACE_ELEVATOR.get().defaultBlockState(), -26, 14, 18);
        p.block(Blocks.LIME_CONCRETE.defaultBlockState(), -6, 18, 11);
    }

    private static void locked(Picture p) {
        p.block(ModBlocks.CRAFTER_BLOCK.get().defaultBlockState(), -16, 2, 30);
        p.item(new ItemStack(ModItems.DRIVE_CORE.get()), 26, -6, 24);
        p.padlock(36, 6);
    }

    private static void teams(Picture p) {
        p.block(ModBlocks.SPACE_ELEVATOR.get().defaultBlockState(), 0, -8, 20);
        p.item(HEADS.get(0), -30, 10, 20);
        p.item(HEADS.get(1), 0, 15, 20);
        p.item(HEADS.get(2), 30, 10, 20);
    }

    static ItemStack head(String uuid) {
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        stack.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(UUID.fromString(uuid), "")));
        return stack;
    }

    /** Draws in picture units: (0, 0) is the centre and one unit is {@code scale} GUI pixels. */
    private static final class Picture {
        final GuiGraphics g;
        final float cx;
        final float cy;
        final float scale;
        final float time;

        Picture(GuiGraphics g, float cx, float cy, float scale, float time) {
            this.g = g;
            this.cx = cx;
            this.cy = cy;
            this.scale = scale;
            this.time = time;
        }

        int px(float x) {
            return Math.round(cx + x * scale);
        }

        int py(float y) {
            return Math.round(cy + y * scale);
        }

        void item(ItemStack stack, float x, float y, float size) {
            float s = size * scale / 16f;
            g.pose().pushPose();
            g.pose().translate(cx + x * scale - 8 * s, cy + y * scale - 8 * s, 0);
            g.pose().scale(s, s, s);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        }

        /** A block drawn the way the inventory draws a block item: three-quarter view from above. */
        void block(BlockState state, float x, float y, float size) {
            float s = size * scale;
            g.pose().pushPose();
            g.pose().translate(cx + x * scale, cy + y * scale, 150);
            g.pose().scale(s, -s, s);
            g.pose().mulPose(Axis.XP.rotationDegrees(30));
            g.pose().mulPose(Axis.YP.rotationDegrees(225));
            g.pose().translate(-0.5F, -0.5F, -0.5F);
            Lighting.setupFor3DItems();
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            g.flush();
            Lighting.setupForFlatItems();
            g.pose().popPose();
        }

        void line(float x1, float y1, float x2, float y2, int colour) {
            int steps = Math.max(1, Math.round(Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) * scale));
            int t = Math.max(1, Math.round(scale));
            for (int i = 0; i <= steps; i++) {
                int x = Math.round(cx + (x1 + (x2 - x1) * i / steps) * scale);
                int y = Math.round(cy + (y1 + (y2 - y1) * i / steps) * scale);
                g.fill(x, y, x + t, y + t, colour);
            }
        }

        void node(ItemStack stack, float x, float y, boolean target, boolean done) {
            int r = Math.round(11 * scale);
            int nx = px(x);
            int ny = py(y);
            int border = target ? 0xFFFF8C2E : done ? 0xFF5FD068 : 0xFF6D6370;
            g.fill(nx - r - 1, ny - r - 1, nx + r + 1, ny + r + 1, border);
            g.fill(nx - r, ny - r, nx + r, ny + r, 0xFF241B27);
            if (target) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(time / 6f);
                int ring = r + 2 + Math.round(2 * pulse * scale);
                int alpha = (int) (0x90 * (1 - pulse)) << 24;
                g.fill(nx - ring, ny - ring, nx + ring, ny - ring + 1, alpha | 0xFF8C2E);
                g.fill(nx - ring, ny + ring - 1, nx + ring, ny + ring, alpha | 0xFF8C2E);
                g.fill(nx - ring, ny - ring, nx - ring + 1, ny + ring, alpha | 0xFF8C2E);
                g.fill(nx + ring - 1, ny - ring, nx + ring, ny + ring, alpha | 0xFF8C2E);
            }
            item(stack, x, y, 15);
        }

        void keyCap(Component key, float x, float y) {
            int w = Math.max(14, Minecraft.getInstance().font.width(key) + 8);
            int kx = px(x);
            int ky = py(y);
            g.fill(kx, ky, kx + w, ky + 15, 0xFF0E0A10);
            g.fill(kx + 1, ky + 1, kx + w - 1, ky + 13, 0xFFE8E0E6);
            g.drawString(Minecraft.getInstance().font, key, kx + (w - Minecraft.getInstance().font.width(key)) / 2, ky + 3, 0xFF201820, false);
        }

        void arrow(float x1, float y1, float x2, float y2, int colour) {
            int t = Math.max(2, Math.round(2 * scale));
            int ax = px(x1);
            int bx = px(x2);
            int ay = py(y1);
            g.fill(ax, ay - t / 2, bx, ay + t - t / 2, colour);
            for (int i = 0; i < 3 * t; i++) {
                g.fill(bx - i, ay - i - t / 2, bx - i + 1, ay + i + t - t / 2, colour);
            }
        }

        void check(float x, float y) {
            int r = Math.max(6, Math.round(6 * scale));
            int nx = px(x);
            int ny = py(y);
            g.fill(nx - r, ny - r, nx + r, ny + r, 0xFF5FD068);
            g.drawCenteredString(Minecraft.getInstance().font, Component.translatable("gui.arffornia.tutorial.rules.picture.check"), nx, ny - 4, 0xFF103014);
        }

        void plus(float x, float y) {
            g.drawCenteredString(Minecraft.getInstance().font, Component.translatable("gui.arffornia.tutorial.rules.picture.noyau"), px(x), py(y), 0xFFFFD27A);
        }

        void band(float x, float y, float w, float h, float fill) {
            int left = px(x);
            int top = py(y);
            int right = px(x + w);
            int bottom = py(y + h);
            g.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF0E0A10);
            g.fill(left, top, right, bottom, 0xFF3A2C3E);
            int filled = left + Math.round((right - left) * fill);
            g.fillGradient(left, top, filled, bottom, 0xFFFFB347, 0xFFFF7300);
            int stripe = Math.max(3, Math.round(4 * scale));
            for (int sx = left; sx < filled; sx += stripe * 2) {
                g.fill(sx, bottom - Math.max(1, Math.round(scale)), Math.min(filled, sx + stripe), bottom, 0x60000000);
            }
            g.fill(filled, top - 3, filled + 1, bottom + 3, 0xFFFFFFFF);
            Component percent = Component.translatable("gui.arffornia.tutorial.rules.picture.threshold");
            g.drawString(Minecraft.getInstance().font, percent, filled - Minecraft.getInstance().font.width(percent) / 2, bottom + 4, 0xFFFFFFFF, false);
        }

        void padlock(float x, float y) {
            int u = Math.max(1, Math.round(scale * 1.6f));
            int lx = px(x) - 4 * u;
            int ly = py(y);
            g.fill(lx + u, ly, lx + 7 * u, ly + u, 0xFFB9ADB6);
            g.fill(lx + u, ly, lx + 2 * u, ly + 4 * u, 0xFFB9ADB6);
            g.fill(lx + 6 * u, ly, lx + 7 * u, ly + 4 * u, 0xFFB9ADB6);
            g.fill(lx, ly + 4 * u, lx + 8 * u, ly + 10 * u, 0xFFE0A030);
            g.fill(lx + 3 * u, ly + 6 * u, lx + 5 * u, ly + 8 * u, 0xFF3A2410);
        }

        void beam(float x, float top, float bottom, float half, int fadeColour, int baseColour) {
            g.fillGradient(px(x - half), py(top), px(x + half), py(bottom), fadeColour, baseColour);
        }
    }
}
