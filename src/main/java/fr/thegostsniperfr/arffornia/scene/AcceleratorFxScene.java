package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorLinks;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.RunState;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonConfig;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/**
 * The accelerator FX scenes (spec 022 item 8). {@code accelerator_fx}: a 164-block ring with two Spectrometers and two
 * boosters, run for real: the spin-up as frames, the ring colliding, a collision as frames, the event display, then a
 * block dropped on a segment so the beam is lost into it (frames) and the ring cooling down. {@code accelerator_rings}:
 * five rings colliding at once, one per detector type, for the stage colours and the frame cost of five rings.
 */
final class AcceleratorFxScene {
    private static final int[][] OCTAGON = {{4, 0}, {8, 4}, {8, 12}, {4, 16}, {-4, 16}, {-8, 12}, {-8, 4}, {-4, 0}};
    private static final List<Block> CORES = List.of(ModBlocks.SPECTROMETER_CORE.get(), ModBlocks.CALORIMETER_CORE.get(),
            ModBlocks.VOID_ANALYSER_CORE.get(), ModBlocks.QUANTUM_TRAP_CORE.get(), ModBlocks.SPECTROMETER_CORE.get());

    private AcceleratorFxScene() {
    }

    record Ring(InjectorBlockEntity injector, BlockPos controller, List<BlockPos> detectors) {
    }

    /**
     * A fed ring of the {@link #run} size (octagon scaled by 3, two Spectrometers) for the performance benchmark;
     * the benchmark keeps it powered, fed and emptied with {@link #keepRunning}.
     */
    static Ring runningRing(ServerLevel level, ServerPlayer player, BlockPos ground) {
        openStages(level.getServer(), player);
        Ring ring = ring(level, player, ground.above(), 3, List.of(new int[] {24, 24}, new int[] {-24, 24}), ModBlocks.SPECTROMETER_CORE.get());
        registerRecipes(level.getServer(), ring.injector().ringState().energyCeiling() * 0.95);
        feed(ring.injector());
        topUp(ring.injector());
        return ring;
    }

    /** Power, iron and water back to full and the detectors emptied, as a player's supply lines would keep them. */
    static void keepRunning(ServerLevel level, Ring ring) {
        InjectorBlockEntity injector = ring.injector();
        for (BlockPos pos : ring.detectors()) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof DetectorBlockEntity detector) {
                for (int slot = 0; slot < detector.items().getSlots(); slot++) {
                    detector.items().extractItem(slot, Integer.MAX_VALUE, false);
                }
            }
        }
        topUp(injector);
        injector.items().insertItem(0, new ItemStack(Items.IRON_INGOT, 64), false);
        injector.items().insertItem(1, new ItemStack(Items.IRON_INGOT, 64), false);
        injector.medium().fill(new FluidStack(Fluids.WATER, InjectorBlockEntity.TANK_CAPACITY), IFluidHandler.FluidAction.EXECUTE);
    }

    static List<Shot> run(ServerLevel level, ServerPlayer player, BlockPos ground) {
        openStages(level.getServer(), player);
        BlockPos controller = ground.above();
        Ring ring = ring(level, player, controller, 3, List.of(new int[] {24, 24}, new int[] {-24, 24}), ModBlocks.SPECTROMETER_CORE.get());
        registerRecipes(level.getServer(), ring.injector().ringState().energyCeiling() * 0.95);
        feed(ring.injector());

        Vec3 centre = Vec3.atCenterOf(controller.offset(0, 0, 24));
        Vec3 east = Vec3.atCenterOf(ring.detectors().getFirst());
        InjectorBlockEntity injector = ring.injector();
        Predicate<MinecraftServer> started = server -> {
            topUp(injector);
            return injector.runState() == RunState.SPIN_UP;
        };
        Predicate<MinecraftServer> colliding = server -> {
            topUp(injector);
            return injector.runState() == RunState.COLLIDING && injector.collisions() >= 4;
        };
        BlockPos block = controller.offset(24, 0, 17);
        AtomicLong lossAsked = new AtomicLong(-1);
        Predicate<MinecraftServer> lost = server -> {
            if (lossAsked.get() < 0) {
                lossAsked.set(level.getGameTime());
                level.setBlock(block, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                return false;
            }
            return injector.runState() == RunState.BEAM_LOSS;
        };
        Predicate<MinecraftServer> cooling = server -> injector.runState() == RunState.BEAM_LOSS
                && level.getGameTime() - lossAsked.get() > 80;
        Vec3 wide = centre.add(40, 26, -30);
        return List.of(
                frames("accel_spinup", wide, centre, started, 26),
                shot("accel_colliding_wide", wide, centre, colliding),
                frames("accel_collision", east.add(14, 7, -11), east.add(0, 3, 0), justCollided(injector, level, 0), 12),
                shot("accel_event_display", east.add(9, 6.5, -3), east.add(0, 4.5, 0), justCollided(injector, level, 6)),
                shot("accel_colliding_low", centre.add(-6, -0.2, -34), centre.add(0, 0.5, 0), colliding),
                frames("accel_beam_loss", Vec3.atCenterOf(controller.offset(36, 6, 4)), Vec3.atCenterOf(controller.offset(24, 0, 15)), lost, 16),
                shot("accel_cooldown", wide, centre, cooling));
    }

    static List<Shot> fiveRings(ServerLevel level, ServerPlayer player, BlockPos ground) {
        openStages(level.getServer(), player);
        int[][] places = {{0, 0}, {40, 0}, {80, 0}, {20, 44}, {60, 44}};
        List<Ring> rings = new ArrayList<>();
        for (int i = 0; i < places.length; i++) {
            BlockPos controller = ground.above().offset(places[i][0], 0, places[i][1]);
            rings.add(ring(level, player, controller, 2, List.of(new int[] {16, 16}), CORES.get(i)));
        }
        registerRecipes(level.getServer(), rings.stream().mapToDouble(ring -> ring.injector().ringState().energyCeiling()).min().orElseThrow() * 0.9);
        rings.forEach(ring -> feed(ring.injector()));
        Predicate<MinecraftServer> allColliding = server -> {
            rings.forEach(ring -> topUp(ring.injector()));
            return rings.stream().allMatch(ring -> ring.injector().runState() == RunState.COLLIDING && ring.injector().collisions() >= 2);
        };
        Vec3 middle = Vec3.atCenterOf(ground.offset(40, 1, 38));
        Vec3 voidDetector = Vec3.atCenterOf(rings.get(2).detectors().getFirst());
        Vec3 trapDetector = Vec3.atCenterOf(rings.get(3).detectors().getFirst());
        return List.of(
                shot("accel_rings_wide", middle.add(-6, 46, -64), middle, allColliding),
                shot("accel_rings_void", voidDetector.add(14, 5, -16), voidDetector.add(-6, 2, 0), allColliding),
                shot("accel_rings_trap", trapDetector.add(16, 6, -10), trapDetector.add(-4, 2, 0), allColliding));
    }

    /** A ring of eight Mk1 pylons, the octagon scaled by {@code scale}, two level 3 boosters, detectors of one type, linked with the Wrench. */
    private static Ring ring(ServerLevel level, ServerPlayer player, BlockPos controller, int scale, List<int[]> detectorAt, Block core) {
        SceneBuilder.place(level, controller, ModBlocks.INJECTOR_CONTROLLER.get(), Direction.NORTH);
        SceneBuilder.fill(level, controller, Direction.NORTH);
        InjectorBlockEntity injector = (InjectorBlockEntity) SceneBuilder.form(level, player, controller);
        List<BlockPos> detectors = new ArrayList<>();
        for (int[] at : detectorAt) {
            BlockPos pos = controller.offset(at[0], 0, at[1]);
            SceneBuilder.place(level, pos, core, Direction.NORTH);
            SceneBuilder.fill(level, pos, Direction.NORTH);
            SceneBuilder.form(level, player, pos);
            detectors.add(pos);
        }
        long progression = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        AcceleratorLinks.use(wrench, player, controller);
        List<BlockPos> heads = new ArrayList<>();
        for (int[] corner : OCTAGON) {
            BlockPos head = AcceleratorScene.pylon(level, controller.offset(corner[0] * scale, 0, corner[1] * scale), progression);
            AcceleratorLinks.use(wrench, player, head);
            heads.add(head);
        }
        AcceleratorLinks.use(wrench, player, controller);
        for (BlockPos booster : List.of(heads.get(1), heads.get(5))) {
            player.teleportTo(level, booster.getX() + 2, booster.getY(), booster.getZ(), 0, 0);
            PylonConfig.Result result = PylonConfig.apply(player, booster, PylonRole.BOOSTER, 3, 1, false);
            if (result != PylonConfig.Result.APPLIED) {
                throw new IllegalStateException("Scene booster at " + booster + ": " + result);
            }
        }
        if (!injector.ringState().valid()) {
            throw new IllegalStateException("Scene ring at " + controller + " is not valid: " + injector.ringState());
        }
        return new Ring(injector, controller, detectors);
    }

    private static void openStages(MinecraftServer server, ServerPlayer player) {
        long id = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(), null, false, Set.of(SceneBuilder.SCENE_MILESTONE), 11));
    }

    /** One scene recipe per detector type, iron and a little water at {@code energy}, so every ring can run. */
    private static void registerRecipes(MinecraftServer server, double energy) {
        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        for (Block core : List.of(ModBlocks.SPECTROMETER.get(), ModBlocks.CALORIMETER.get(), ModBlocks.QUANTUM_TRAP.get(), ModBlocks.VOID_ANALYSER.get())) {
            ResourceLocation detector = BuiltInRegistries.BLOCK.getKey(core);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "scene/fx_" + detector.getPath());
            recipes.removeIf(holder -> holder.id().equals(id));
            recipes.add(new RecipeHolder<>(id, new AcceleratorRecipe(Optional.empty(), List.of(SizedIngredient.of(Items.IRON_INGOT, 1)),
                    Optional.of(SizedFluidIngredient.of(Fluids.WATER, 10)), detector, (int) Math.floor(energy), 0, List.of(new ItemStack(Items.DIAMOND)))));
        }
        manager.replaceRecipes(recipes);
    }

    private static void feed(InjectorBlockEntity injector) {
        injector.items().insertItem(0, new ItemStack(Items.IRON_INGOT, 64), false);
        injector.items().insertItem(1, new ItemStack(Items.IRON_INGOT, 64), false);
        injector.medium().fill(new FluidStack(Fluids.WATER, InjectorBlockEntity.TANK_CAPACITY), IFluidHandler.FluidAction.EXECUTE);
    }

    /** The scene's power supply: filled when a shot checks, so a ring only starts once its shot waits for it. */
    private static void topUp(InjectorBlockEntity injector) {
        while (injector.energy().receiveEnergy(Integer.MAX_VALUE, false) > 0) {
        }
    }

    /** True {@code after} ticks after the next collision, so frames start on the flash. */
    private static Predicate<MinecraftServer> justCollided(InjectorBlockEntity injector, ServerLevel level, int after) {
        AtomicLong seen = new AtomicLong(-1);
        AtomicLong at = new AtomicLong(-1);
        return server -> {
            topUp(injector);
            if (seen.get() < 0) {
                seen.set(injector.collisions());
                return false;
            }
            if (at.get() < 0 && injector.collisions() > seen.get()) {
                at.set(level.getGameTime());
            }
            return at.get() >= 0 && level.getGameTime() - at.get() >= after;
        };
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready) {
        return new Shot(name, eye, target, Optional.empty(), ready, server -> {
        }, false);
    }

    private static Shot frames(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready, int frames) {
        return new Shot(name, eye, target, Optional.empty(), ready, server -> {
        }, false, frames);
    }
}
