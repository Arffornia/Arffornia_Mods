package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** The void dimension of the tutorial plots (spec 023 The tutorial space): {@code data/arffornia/dimension/tutorial.json}. */
public final class TutorialDimension {
    /**
     * The GameTest server bakes only the dimensions of the flat preset, never those of data packs, so the GameTests
     * set {@code arffornia.tutorialDimension} to run the plots in the End.
     */
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.parse(System.getProperty("arffornia.tutorialDimension", Arffornia.MODID + ":tutorial")));

    /** The only blocks a player may place or break in a plot. */
    public static final TagKey<Block> EDITABLE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial_editable"));

    private TutorialDimension() {
    }

    public static boolean is(Level level) {
        return level.dimension() == LEVEL;
    }

    public static boolean isIn(Entity entity) {
        return is(entity.level());
    }

    /** A plot swaps the inventory out and puts it back on exit, so nothing given there may stay there. */
    public static boolean hasPlotInventory(ServerPlayer player) {
        return isIn(player) || hasSavedInventory(player);
    }

    static boolean hasSavedInventory(ServerPlayer player) {
        return player.getData(ModAttachments.TUTORIALS).savedInventory().isPresent();
    }
}
