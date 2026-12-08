package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** The badge drawn in game: the item icon in a chamfered frame of the tier's metal, like the website's medal. */
public final class AchievementBadge {
    private AchievementBadge() {
    }

    /** {@code size} is the frame's side; the icon is 16 px, scaled to fit. Locked badges are drawn grey. */
    public static void draw(GuiGraphics graphics, ItemStack icon, Tier tier, int x, int y, int size, boolean locked) {
        int rim = locked ? 0xFF5A5060 : 0xFF000000 | tier.colour();
        int light = locked ? 0xFF6D6370 : 0xFF000000 | brighten(tier.colour());
        int cut = Math.max(2, size / 5);
        graphics.fill(x + cut, y, x + size - cut, y + size, rim);
        graphics.fill(x, y + cut, x + size, y + size - cut, rim);
        graphics.fill(x + cut / 2, y + cut / 2, x + size - cut / 2, y + size - cut / 2, rim);
        graphics.fill(x + cut, y, x + size - cut, y + 1, light);
        int inset = Math.max(2, size / 12);
        int face = 0xFF1A121C;
        graphics.fill(x + cut, y + inset, x + size - cut, y + size - inset, face);
        graphics.fill(x + inset, y + cut, x + size - inset, y + size - cut, face);
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float scale = (float) (Math.max(1, Math.floor((size - 2f * inset - 4f) / 16f * guiScale)) / guiScale);
        graphics.pose().pushPose();
        graphics.pose().translate(ArfKit.pixel(x + size / 2f - 8 * scale), ArfKit.pixel(y + size / 2f - 8 * scale), 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.renderFakeItem(icon, 0, 0);
        graphics.pose().popPose();
        if (locked) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.fill(x + inset, y + inset, x + size - inset, y + size - inset, 0x991A121C);
            graphics.pose().popPose();
        }
    }

    private static int brighten(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 0xFF) + 60);
        int g = Math.min(255, ((rgb >> 8) & 0xFF) + 60);
        int b = Math.min(255, (rgb & 0xFF) + 60);
        return (r << 16) | (g << 8) | b;
    }
}
