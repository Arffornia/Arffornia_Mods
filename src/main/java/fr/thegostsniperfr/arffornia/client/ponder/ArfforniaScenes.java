package fr.thegostsniperfr.arffornia.client.ponder;

import fr.thegostsniperfr.arffornia.particle.ModParticles;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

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

        BlockPos table = util.grid().at(0, 1, 4);
        scene.world().showSection(util.select().position(table), Direction.DOWN);
        scene.idle(15);
        scene.effects().indicateSuccess(table);
        scene.overlay().showText(80).text("A finished goal unlocks new recipes at the crafting table.")
                .pointAt(util.vector().topOf(table)).placeNearTarget().attachKeyFrame();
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
        // the template faces north here: the hatch under the controller, the output port west, the input port on top
        BlockPos firebox = util.grid().at(2, 1, 1);
        BlockPos outputPort = util.grid().at(1, 1, 2);
        BlockPos inputPort = util.grid().at(2, 3, 2);
        scene.overlay().showText(70).text("First layer: machine casings, the Firebox in front and the output port at the side.")
                .pointAt(util.vector().blockSurface(firebox, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().layer(2), Direction.DOWN);
        scene.overlay().showText(60).text("Second layer: the controller in front, bricks and a magma block.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(70);
        scene.world().showSection(util.select().layer(3), Direction.DOWN);
        scene.overlay().showText(60).text("Third layer: bricks, and the input port on top.")
                .pointAt(util.vector().topOf(inputPort)).placeNearTarget().attachKeyFrame();
        scene.idle(70);

        scene.overlay().showControls(controllerFront, Pointing.DOWN, 40).rightClick().withItem(new ItemStack(ModItems.WRENCH.get()));
        scene.overlay().showText(60).text("Use the Wrench on the controller. The Smelter forms.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        form(scene, util, controller, ModBlocks.SMELTER.get(), new BlockPos(1, 1, 1), new BlockPos(3, 3, 3));
        scene.idle(50);

        Vec3 hatch = util.vector().blockSurface(firebox, Direction.NORTH);
        scene.overlay().showOutline(PonderPalette.BLUE, "fuel", util.select().position(firebox), 80);
        scene.overlay().showControls(hatch, Pointing.DOWN, 60).withItem(new ItemStack(Items.COAL, 8));
        scene.overlay().showText(80).text("It burns coal or any furnace fuel put in the Firebox, by hand or with a hopper. No electricity.")
                .colored(PonderPalette.BLUE).pointAt(hatch).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        Vec3 input = util.vector().topOf(inputPort);
        Vec3 output = util.vector().blockSurface(outputPort, Direction.WEST);
        Optional<MachineNeeds> example = exampleOf(MachineTypes.SMELTER.id(), false, recipe -> true);
        example.map(needs -> needs.shown(List.of()).getFirst()).ifPresent(first -> scene.overlay().showControls(input, Pointing.DOWN, 40).withItem(first));
        scene.overlay().showText(90).text("A hopper on the input port feeds it the ingredients. They melt, and the result comes out of the output port.")
                .pointAt(input).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntityNBT(util.select().position(controller), MultiblockMachineBlockEntity.class, tag -> {
            tag.putBoolean("working", true);
            tag.putBoolean("burning", true);
        });
        // The chimney mouth of the formed model, as in SmelterBlock.animateTick for a north-facing Smelter.
        scene.effects().emitParticles(util.vector().of(2.5 - 17 / 16.0, 1 + 48.5 / 16.0, 2.5 + 17 / 16.0),
                scene.effects().simpleParticleEmitter(ModParticles.KILN_SMOKE.get(), new Vec3(0, 0.05, 0)), 1, 90);
        scene.idle(40);
        for (int i = 0; i < 3; i++) {
            example.ifPresent(needs -> scene.world().createItemEntity(output.add(-0.2, 0, 0), new Vec3(-0.1, 0.18, 0),
                    needs.recipe().value().mainResult().copyWithCount(1)));
            scene.idle(15);
        }
        scene.idle(40);
        scene.world().modifyEntities(ItemEntity.class, ItemEntity::discard);
        scene.markAsFinished();
    }

    /** A recipe of the machine to show at work, as the world has it now: a {@code wanted} one if there is any. */
    private static Optional<MachineNeeds> exampleOf(ResourceLocation machine, boolean hasTank, Predicate<MachineRecipe> wanted) {
        var level = Minecraft.getInstance().level;
        return level == null ? Optional.empty() : MachineNeeds.of(level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()), machine, hasTank,
                List.of(), List.of(), wanted);
    }

    static void assembler(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("assembler", "The Assembler");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        Selection structure = util.select().fromTo(1, 1, 2, 5, 3, 3);
        BlockPos controller = util.grid().at(3, 1, 2);
        Vec3 controllerFront = util.vector().blockSurface(controller, Direction.NORTH);

        scene.overlay().showOutline(PonderPalette.WHITE, "ghost", structure, 80);
        scene.overlay().showText(70).text("The Assembler joins items and wood tar into parts. It is a multiblock.")
                .pointAt(util.vector().topOf(3, 3, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(util.select().layer(1), Direction.DOWN);
        scene.overlay().showText(90).text("First layer: the controller in the middle, the output port at one end, the drive and the fluid port at the back corners.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().layer(2), Direction.DOWN);
        scene.overlay().showText(50).text("Second layer: machine casings.")
                .pointAt(util.vector().topOf(3, 2, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(60);
        scene.world().showSection(util.select().layer(3), Direction.DOWN);
        scene.overlay().showText(50).text("Third layer: machine casings, and the input port at the corner over the drive.")
                .pointAt(util.vector().topOf(5, 3, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(60);

        BlockPos drive = util.grid().at(5, 1, 3);
        scene.overlay().showOutline(PonderPalette.BLUE, "drive", util.select().position(drive), 140);
        scene.overlay().showText(70).text("The drive powers it: an Energy Input Port for FE...")
                .colored(PonderPalette.BLUE).pointAt(util.vector().blockSurface(drive, Direction.EAST)).placeNearTarget().attachKeyFrame();
        scene.idle(75);
        scene.world().setBlock(drive, PortBlock.of(PortKind.FIREBOX, Direction.EAST), true);
        scene.overlay().showText(70).text("...or a Firebox for coal, or with Create a Kinetic Input Port at 32 RPM or more. All run at the same speed.")
                .colored(PonderPalette.BLUE).pointAt(util.vector().blockSurface(drive, Direction.EAST)).placeNearTarget();
        scene.idle(80);

        scene.overlay().showControls(controllerFront, Pointing.DOWN, 40).rightClick().withItem(new ItemStack(ModItems.WRENCH.get()));
        scene.overlay().showText(60).text("Use the Wrench on the controller. The Assembler forms.")
                .pointAt(controllerFront).placeNearTarget().attachKeyFrame();
        scene.idle(30);
        form(scene, util, controller, ModBlocks.ASSEMBLER.get(), new BlockPos(1, 1, 2), new BlockPos(5, 3, 3));
        scene.idle(50);

        Vec3 fluidPort = util.vector().blockSurface(util.grid().at(1, 1, 3), Direction.SOUTH);
        scene.overlay().showControls(fluidPort, Pointing.DOWN, 50).withItem(new ItemStack(ModItems.WOOD_TAR_BUCKET.get()));
        scene.overlay().showText(70).text("Pour wood tar into the fluid port, with a bucket or a pipe.")
                .pointAt(fluidPort).placeNearTarget().attachKeyFrame();
        scene.idle(80);

        Vec3 input = util.vector().blockSurface(util.grid().at(5, 3, 2), Direction.NORTH);
        Vec3 output = util.vector().blockSurface(util.grid().at(1, 1, 2), Direction.NORTH);
        FluidStack tar = new FluidStack(ModFluids.WOOD_TAR.get(), FluidType.BUCKET_VOLUME);
        Optional<MachineNeeds> example = exampleOf(MachineTypes.ASSEMBLER.id(), true,
                recipe -> recipe.fluidIngredients().stream().anyMatch(fluid -> fluid.ingredient().test(tar)));
        List<ItemStack> ingredients = example.map(needs -> needs.shown(List.of())).orElse(List.of());
        ingredients.stream().findFirst().ifPresent(first -> scene.overlay().showControls(input, Pointing.DOWN, 40).withItem(first));
        scene.overlay().showText(80).text("Items go in the input port. The part comes out of the output port.")
                .pointAt(input).placeNearTarget().attachKeyFrame();
        scene.world().modifyBlockEntityNBT(util.select().position(controller), MultiblockMachineBlockEntity.class, tag -> {
            tag.putBoolean("working", true);
            tag.putBoolean("burning", true);
            ListTag inputs = new ListTag();
            ingredients.forEach(stack -> inputs.add(shown(stack)));
            tag.put("shownInputs", inputs);
            example.ifPresent(needs -> tag.put("shownResult", shown(needs.recipe().value().mainResult())));
        });
        // The chimneys of the formed model, as in AssemblerBlock.animateTick for a north-facing Assembler.
        for (Vec3 chimney : List.of(util.vector().of(3.5 + 34 / 16.0, 1 + 58.5 / 16.0, 3 + 10.3 / 16.0), util.vector().of(3.5 + 16 / 16.0, 1 + 58.5 / 16.0, 3 - 3.5 / 16.0))) {
            scene.effects().emitParticles(chimney, scene.effects().simpleParticleEmitter(ModParticles.KILN_SMOKE.get(), new Vec3(0, 0.05, 0)), 1, 260);
        }
        scene.idle(90);
        scene.overlay().showText(80).text("Each part is heated, forged, pressed and dipped before it leaves the line.")
                .pointAt(util.vector().topOf(3, 1, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(150);
        example.ifPresent(needs -> scene.world().createItemEntity(output.add(0, 0, -0.2), new Vec3(0, 0.1, -0.1), needs.recipe().value().mainResult().copy()));
        scene.idle(40);
        scene.world().modifyEntities(ItemEntity.class, ItemEntity::discard);
        scene.markAsFinished();
    }

    /** An item as {@code ItemStack.save} writes it. */
    private static CompoundTag shown(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        tag.putInt("count", 1);
        return tag;
    }

    /** Swaps the built blocks for the formed machine, as {@code Multiblocks.tryForm} does in a real world. */
    private static void form(SceneBuilder scene, SceneBuildingUtil util, BlockPos controller, Block formed, BlockPos from, BlockPos to) {
        scene.world().setBlocks(util.select().fromTo(from, to), ModBlocks.MULTIBLOCK_PART.get().defaultBlockState(), true);
        scene.world().setBlock(controller, formed.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH), false);
        scene.world().modifyBlockEntityNBT(util.select().position(controller), MultiblockMachineBlockEntity.class, tag -> {
            ListTag parts = new ListTag();
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                if (!pos.equals(controller)) {
                    parts.add(NbtUtils.writeBlockPos(pos.immutable()));
                }
            }
            tag.put("parts", parts);
            tag.putInt("fireboxes", 1);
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
