package fr.thegostsniperfr.arffornia.client.ponder;

import fr.thegostsniperfr.arffornia.particle.ModParticles;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.createmod.catnip.gui.element.ScreenElement;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The Arffornia Ponder storyboards. Ponder reads each text from {@code arffornia.ponder.<scene>.text_<n>} in the lang
 * files, numbered in the order of the {@code text} calls below; the English here is only used in Ponder's editing mode.
 */
final class ArfforniaScenes {
    private ArfforniaScenes() {
    }

    static void spaceElevator(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("space_elevator", "The Space Elevator");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);

        BlockPos elevator = util.grid().at(2, 1, 2);
        Vec3 top = util.vector().topOf(elevator);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 2, 2), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(70).text("This is the Space Elevator. One per team is enough.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        scene.overlay().showControls(top.add(0, 0.5, 0), Pointing.DOWN, 70).showing(keyCap());
        scene.overlay().showText(70).text("Press [G] to open the progression. Pick a goal and target it.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        Vec3 front = util.vector().blockSurface(elevator, Direction.NORTH);
        scene.overlay().showControls(front, Pointing.DOWN, 40).rightClick();
        scene.idle(45);
        scene.overlay().showControls(front, Pointing.DOWN, 25).withItem(new ItemStack(Items.IRON_INGOT, 32));
        scene.idle(30);
        scene.overlay().showControls(front, Pointing.DOWN, 25).withItem(new ItemStack(Items.COPPER_INGOT, 16));
        scene.overlay().showText(70).text("Open the Space Elevator and put the goal's items inside.")
                .pointAt(front).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        scene.overlay().showText(70).text("Press Launch: the items go up and the goal is done.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(10);
        launch(scene, top);
        scene.effects().indicateSuccess(elevator);
        scene.idle(70);

        scene.overlay().showText(70).text("Delivering is the only way to finish a goal.")
                .colored(PonderPalette.GREEN).pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        BlockPos crafter = util.grid().at(0, 1, 4);
        scene.world().showSection(util.select().fromTo(0, 1, 4, 0, 2, 4), Direction.DOWN);
        scene.idle(15);
        scene.effects().indicateSuccess(crafter);
        scene.overlay().showText(80).text("A finished goal unlocks new recipes, for example in the Crafter.")
                .pointAt(util.vector().topOf(crafter)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    static void stageBand(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("stage_band", "Stages and the Noyau module");
        scene.configureBasePlate(0, 0, 12);
        scene.removeShadow();
        scene.scaleSceneView(0.75f);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 10, 1, 1), Direction.DOWN);
        scene.idle(10);
        BlockPos elevator = util.grid().at(10, 1, 3);
        Vec3 top = util.vector().topOf(elevator);
        scene.world().showSection(util.select().fromTo(10, 1, 3, 10, 2, 3), Direction.DOWN);
        scene.idle(20);

        Vec3 bandMiddle = util.vector().topOf(5, 1, 1);
        scene.overlay().showText(80).text("Goals belong to a stage. This stage band shows how much of the stage is done.")
                .pointAt(bandMiddle).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        scene.overlay().showText(90).text("Each goal you deliver in the Space Elevator fills the band a bit more.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        // The band reads from the Space Elevator's end (x = 10) towards x = 1, left to right on screen.
        for (int cell = 10; cell >= 3; cell--) {
            scene.overlay().showControls(top, Pointing.DOWN, 8).withItem(new ItemStack(cell % 2 == 0 ? Items.IRON_INGOT : Items.REDSTONE));
            scene.idle(6);
            scene.world().setBlock(util.grid().at(cell, 1, 1), Blocks.LIME_CONCRETE.defaultBlockState(), false);
            scene.effects().indicateSuccess(util.grid().at(cell, 1, 1));
            scene.idle(8);
        }
        scene.idle(10);

        Vec3 threshold = util.vector().of(3, 1, 1);
        scene.overlay().showBigLine(PonderPalette.OUTPUT, threshold, threshold.add(0, 1.6, 0), 160);
        scene.overlay().showBigLine(PonderPalette.OUTPUT, threshold.add(0, 0, 1), threshold.add(0, 1.6, 1), 160);
        scene.overlay().showText(70).text("At 80 %, the stage is almost done.")
                .colored(PonderPalette.OUTPUT).pointAt(threshold.add(0, 1.6, 0.5)).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        scene.overlay().showText(80).text("Now build the Noyau module of the stage and deliver it in the Space Elevator.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.overlay().showControls(top, Pointing.DOWN, 60).withItem(new ItemStack(ModItems.SEED_CORE.get()));
        scene.idle(70);
        launch(scene, top);
        scene.idle(20);

        for (int cell = 10; cell >= 3; cell--) {
            scene.world().setBlock(util.grid().at(cell, 1, 1), Blocks.GOLD_BLOCK.defaultBlockState(), false);
        }
        scene.effects().emitParticles(bandMiddle.add(0, 0.3, 0),
                scene.effects().simpleParticleEmitter(ParticleTypes.HAPPY_VILLAGER, new Vec3(0, 0.05, 0)), 6, 10);
        scene.overlay().showText(90).text("The next stage opens for your whole team. Goals left behind stay open.")
                .colored(PonderPalette.GREEN).pointAt(bandMiddle).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    static void crafter(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("crafter", "The Crafter");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);
        BlockPos crafter = util.grid().at(2, 1, 2);
        Vec3 top = util.vector().topOf(crafter);
        Vec3 front = util.vector().blockSurface(crafter, Direction.NORTH);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 2, 2), Direction.DOWN);
        scene.idle(20);

        scene.overlay().showText(60).text("The Crafter makes the Arffornia parts.")
                .pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(70);

        scene.overlay().showControls(front, Pointing.DOWN, 50).rightClick();
        scene.overlay().showText(60).text("Right-click it and pick a recipe.")
                .pointAt(front).placeNearTarget().attachKeyFrame();
        scene.idle(70);

        scene.overlay().showControls(top, Pointing.DOWN, 70).withItem(new ItemStack(ModItems.SEED_CORE.get()));
        scene.overlay().showText(80).text("Some recipes are locked. A goal unlocks them: the goal's card shows what it unlocks.")
                .colored(PonderPalette.RED).pointAt(top).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        Vec3 west = util.vector().blockSurface(crafter, Direction.WEST);
        scene.overlay().showBigLine(PonderPalette.BLUE, util.vector().of(0, 1.5, 2.5), west, 90);
        scene.overlay().showText(80).text("It needs FE power. Bring a cable from a generator.")
                .colored(PonderPalette.BLUE).pointAt(util.vector().of(1, 1.5, 2.5)).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        scene.overlay().showControls(top, Pointing.DOWN, 30).withItem(new ItemStack(Items.IRON_INGOT, 8));
        scene.idle(40);
        Vec3 east = util.vector().blockSurface(crafter, Direction.EAST);
        scene.world().createItemEntity(east.add(0.2, 0, 0), new Vec3(0.12, 0.2, 0), new ItemStack(ModItems.DRIVE_CORE.get()));
        scene.overlay().showText(80).text("Put the items in. The part comes out at the bottom or the east side.")
                .pointAt(east).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().modifyEntities(ItemEntity.class, ItemEntity::discard);
        scene.markAsFinished();
    }

    static void smelter(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("smelter", "The Smelter");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);
        Selection structure = util.select().fromTo(1, 1, 1, 3, 3, 3);
        BlockPos controller = util.grid().at(2, 2, 1);
        Vec3 controllerFront = util.vector().blockSurface(controller, Direction.NORTH);

        scene.overlay().showOutline(PonderPalette.WHITE, "ghost", structure, 80);
        scene.overlay().showText(70).text("The Smelter is a multiblock: you build it from several blocks.")
                .pointAt(util.vector().topOf(2, 3, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        scene.overlay().showControls(controllerFront, Pointing.DOWN, 70).withItem(new ItemStack(ModItems.WRENCH.get()));
        scene.overlay().showOutline(PonderPalette.WHITE, "ghost", structure, 80);
        scene.overlay().showText(80).text("Hold the Wrench and look at the Smelter Controller: a ghost shows where each block goes.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().layer(1), Direction.DOWN);
        scene.overlay().showText(50).text("First layer: machine casings.")
                .pointAt(util.vector().topOf(1, 1, 1)).placeNearTarget().attachKeyFrame();
        scene.idle(60);
        scene.world().showSection(util.select().layer(2), Direction.DOWN);
        scene.overlay().showText(70).text("Second layer: the controller, bricks, a magma block and the three ports.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().layer(3), Direction.DOWN);
        scene.overlay().showText(50).text("Third layer: bricks on top.")
                .pointAt(util.vector().topOf(2, 3, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(60);

        scene.overlay().showControls(controllerFront, Pointing.DOWN, 40).rightClick().withItem(new ItemStack(ModItems.WRENCH.get()));
        scene.overlay().showText(60).text("Use the Wrench on the controller. The Smelter forms.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        form(scene, util, controller);
        scene.idle(50);

        BlockPos energyPort = util.grid().at(2, 2, 3);
        scene.overlay().showOutline(PonderPalette.BLUE, "energy", util.select().position(energyPort), 70);
        scene.overlay().showText(70).text("It needs FE power at the energy port.")
                .colored(PonderPalette.BLUE).pointAt(util.vector().blockSurface(energyPort, Direction.SOUTH)).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        Vec3 input = util.vector().blockSurface(util.grid().at(3, 2, 2), Direction.EAST);
        Vec3 output = util.vector().blockSurface(util.grid().at(1, 2, 2), Direction.WEST);
        scene.overlay().showControls(input, Pointing.DOWN, 40).withItem(new ItemStack(Items.RAW_IRON, 16));
        scene.overlay().showText(90).text("Ore goes in the input port. It melts, and ingots come out of the output port.")
                .pointAt(input).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntityNBT(util.select().position(controller), MultiblockMachineBlockEntity.class, tag -> tag.putBoolean("working", true));
        // The chimney mouth of the formed model, as in SmelterBlock.animateTick for a north-facing Smelter.
        scene.effects().emitParticles(util.vector().of(2.5 - 8 / 16.0, 1 + 46 / 16.0, 2.5 + 11 / 16.0),
                scene.effects().simpleParticleEmitter(ModParticles.KILN_SMOKE.get(), new Vec3(0, 0.05, 0)), 1, 90);
        scene.idle(40);
        for (int i = 0; i < 3; i++) {
            scene.world().createItemEntity(output.add(-0.2, 0, 0), new Vec3(-0.1, 0.18, 0), new ItemStack(Items.IRON_INGOT));
            scene.idle(15);
        }
        scene.idle(40);
        scene.world().modifyEntities(ItemEntity.class, ItemEntity::discard);
        scene.markAsFinished();
    }

    /** Swaps the built blocks for the formed machine, as {@code Multiblocks.tryForm} does in a real world. */
    private static void form(SceneBuilder scene, SceneBuildingUtil util, BlockPos controller) {
        Selection structure = util.select().fromTo(1, 1, 1, 3, 3, 3);
        scene.world().setBlocks(structure, ModBlocks.MULTIBLOCK_PART.get().defaultBlockState(), true);
        scene.world().setBlock(controller, ModBlocks.SMELTER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH), false);
        scene.world().modifyBlockEntityNBT(util.select().position(controller), MultiblockMachineBlockEntity.class, tag -> {
            ListTag parts = new ListTag();
            for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 3, 3, 3)) {
                if (!pos.equals(controller)) {
                    parts.add(NbtUtils.writeBlockPos(pos.immutable()));
                }
            }
            tag.put("parts", parts);
        }, true);
        scene.effects().indicateSuccess(controller);
    }

    /** Sparks and smoke rising from the top of the Space Elevator. */
    private static void launch(SceneBuilder scene, Vec3 top) {
        scene.effects().emitParticles(top, scene.effects().simpleParticleEmitter(ParticleTypes.END_ROD, new Vec3(0, 0.35, 0)), 3, 20);
        scene.effects().emitParticles(top, scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, 0.08, 0)), 2, 15);
    }

    /** The key of "open progression" as a key cap, so a rebound key shows its own letter. */
    private static ScreenElement keyCap() {
        return (graphics, x, y) -> {
            var font = Minecraft.getInstance().font;
            String key = Keybindings.OPEN_GRAPH_KEY.getTranslatedKeyMessage().getString();
            int width = Math.max(16, font.width(key) + 8);
            int left = x + 8 - width / 2;
            graphics.fill(left, y, left + width, y + 16, 0xFF2B2B2B);
            graphics.fill(left + 1, y + 1, left + width - 1, y + 14, 0xFFE8E8E8);
            graphics.drawString(font, key, left + (width - font.width(key)) / 2, y + 4, 0xFF202020, false);
        };
    }
}
