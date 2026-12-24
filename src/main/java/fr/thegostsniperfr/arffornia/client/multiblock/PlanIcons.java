package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;

/** Pictures of blocks and of finished machines at sizes where every texel is a whole number of physical pixels. */
public final class PlanIcons {
    private static final int[] MACHINE_PIXELS = {32, 48, 64, 96};
    /** A search through every resource pack is too slow for each frame. */
    private static final Map<ResourceLocation, Boolean> HAS_MACHINE = new HashMap<>();

    private PlanIcons() {
    }

    /** The size closest to {@code size} at which an item's texels are whole physical pixels. */
    public static float itemSize(float size) {
        double pixels = FitScale.pixelScale();
        return (float) (Math.max(1, Math.round(size * pixels / 16)) * 16 / pixels);
    }

    /** The same, kept inside a row {@code height} high unless a single pixel per texel is already too tall. */
    public static float itemSize(float size, float height) {
        double pixels = FitScale.pixelScale();
        float closest = itemSize(size);
        return closest <= height ? closest : (float) (Math.max(1, Math.floor(height * pixels / 16)) * 16 / pixels);
    }

    private static int machinePixels(float size) {
        double wanted = size * FitScale.pixelScale();
        return IntStream.of(MACHINE_PIXELS).boxed().min(Comparator.comparingDouble(pixels -> Math.abs(pixels - wanted))).orElseThrow();
    }

    private static ResourceLocation machineTexture(MultiblockDefinition machine, int pixels) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "textures/gui/machine/" + machine.id().getPath() + "_" + pixels + ".png");
    }

    private static boolean hasMachine(MultiblockDefinition machine) {
        return HAS_MACHINE.computeIfAbsent(machine.id(), id -> Minecraft.getInstance().getResourceManager().getResource(machineTexture(machine, MACHINE_PIXELS[0])).isPresent());
    }

    public static float machineSize(MultiblockDefinition machine, float size) {
        return hasMachine(machine) ? (float) (machinePixels(size) / FitScale.pixelScale()) : itemSize(size);
    }

    /** The finished machine, or the block that starts it when no picture of it exists. */
    public static void machine(GuiGraphics g, MultiblockDefinition machine, float x, float y, float size) {
        if (!hasMachine(machine)) {
            TutorialPaint.item(g, new ItemStack(machine.trigger()), x + size / 2, y + size / 2, size);
            return;
        }
        int pixels = machinePixels(size);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / pixels, size / pixels, 1);
        g.blit(machineTexture(machine, pixels), 0, 0, 0, 0, pixels, pixels, pixels, pixels);
        g.pose().popPose();
    }
}
