package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import java.util.ArrayList;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorLinks;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlock;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Particle Accelerator scene of {@code make scene SCENE=accelerator}: a small ring of eight Mk1 pylons around an
 * Injector, linked with the Wrench the way a player would, a Spectrometer on one segment, then a link refused through
 * a block in red with its reason on the HUD (run it with {@code SCENE_LANG=fr_fr} for French).
 */
final class AcceleratorScene {
    private static final int[][] OCTAGON = {{4, 0}, {8, 4}, {8, 12}, {4, 16}, {-4, 16}, {-8, 12}, {-8, 4}, {-4, 0}};

    private AcceleratorScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        registerRecipe(level.getServer());
        BlockPos controller = ground.above();
        SceneBuilder.place(level, controller, ModBlocks.INJECTOR_CONTROLLER.get(), Direction.NORTH);
        SceneBuilder.fill(level, controller, Direction.NORTH);
        InjectorBlockEntity injector = (InjectorBlockEntity) SceneBuilder.form(level, player, controller);

        BlockPos core = controller.offset(8, 0, 8);
        SceneBuilder.place(level, core, ModBlocks.SPECTROMETER_CORE.get(), Direction.NORTH);
        SceneBuilder.fill(level, core, Direction.NORTH);
        SceneBuilder.form(level, player, core);

        long progression = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        AcceleratorLinks.use(wrench, player, controller);
        for (int[] corner : OCTAGON) {
            BlockPos head = pylon(level, controller.offset(corner[0], 0, corner[1]), progression);
            AcceleratorLinks.use(wrench, player, head);
        }
        AcceleratorLinks.use(wrench, player, controller);

        BlockPos stray = pylon(level, controller.offset(-12, 0, -10), progression);
        level.setBlock(controller.offset(-10, 0, -3), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos lastCorner = controller.offset(-8, 0, 4);
        Consumer<MinecraftServer> refuse = server -> {
            InjectorBlockEntity.LinkOutcome outcome = injector.link(level, lastCorner, stray);
            player.sendSystemMessage(AcceleratorLinks.refusal(outcome.issue()));
        };
        Consumer<MinecraftServer> status = server -> player.sendSystemMessage(AcceleratorLinks.summary(injector.ringState()));

        Vec3 centre = Vec3.atCenterOf(controller.offset(0, 0, 8));
        Predicate<MinecraftServer> closed = server -> injector.ringState().valid();
        return List.of(
                shot("accelerator_ring_high", centre.add(10, 16, 22), centre, closed, server -> { }, false),
                shot("accelerator_ring_low", centre.add(15, 2.5, 13), centre.add(0, -1, 0), closed, server -> { }, false),
                shot("accelerator_ring_status", Vec3.atCenterOf(controller).add(-3, 2, -6), Vec3.atCenterOf(controller.offset(0, 0, 4)), closed, status, true),
                shot("accelerator_refused", Vec3.atCenterOf(controller).add(-4, 4, -16), Vec3.atCenterOf(controller.offset(-10, 0, -4)), closed, refuse, true),
                shot("accelerator_recipe_jei", centre.add(10, 16, 22), centre, closed, server -> { }, true));
    }

    /** A scene-only recipe, so JEI has an accelerator recipe to show with its needs. */
    private static void registerRecipe(MinecraftServer server) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "scene/accelerator_iron");
        AcceleratorRecipe recipe = new AcceleratorRecipe(Optional.of("arffornia:stage/8"), List.of(SizedIngredient.of(Items.IRON_INGOT, 1)),
                Optional.of(SizedFluidIngredient.of(Fluids.WATER, 100)), ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "spectrometer"),
                100, 1, List.of(new ItemStack(Items.DIAMOND)));
        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(id));
        recipes.add(new RecipeHolder<>(id, recipe));
        manager.replaceRecipes(recipes);
        server.getPlayerList().reloadResources();
    }

    /** A pylon whose head is at {@code head}, its base standing in the ground. */
    private static BlockPos pylon(ServerLevel level, BlockPos head, long progression) {
        Block tier = ModBlocks.PYLON_MK1.get();
        level.setBlock(head.below(2), tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.BASE), Block.UPDATE_ALL);
        level.setBlock(head.below(), tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.MAST), Block.UPDATE_ALL);
        level.setBlock(head, tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.HEAD), Block.UPDATE_ALL);
        ((PylonBlockEntity) level.getBlockEntity(head)).linkToProgression(progression);
        return head;
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup, boolean gui) {
        return new Shot(name, eye, target, Optional.empty(), ready, setup, gui);
    }
}
