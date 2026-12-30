package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Data structure blocks of a plot template, replaced when the plot is pasted. Their metadata:
 * <ul>
 *   <li>{@code spawn} or {@code spawn:<yaw>}: where members arrive, facing {@code yaw};</li>
 *   <li>{@code power:<group>}: an unlit teal lamp that the {@code power_on} action of that group lights;</li>
 *   <li>{@code ingredients:<item>}: a barrel holding the ingredients of the crafting-table recipe of that item, read
 *       from the recipes at paste time, so a new recipe needs no new template (spec 023 D9);</li>
 *   <li>{@code deliver:<milestone>}: a barrel holding what that sandbox milestone asks for;</li>
 *   <li>{@code stock}: an empty barrel under a sign, where the steps leave what they hand out ({@link PlotStock});</li>
 *   <li>{@code tower:<dx>,<dy>,<dz>}: a finished Space Elevator that far from the marker, outside the plot
 *       ({@link PlotLandmark});</li>
 * </ul>
 */
public final class PlotMarkers {
    static final Block LAMP = Blocks.WAXED_OXIDIZED_COPPER_BULB;

    private PlotMarkers() {
    }

    public static void apply(ServerLevel level, BlockPos origin, StructureTemplate template, BiConsumer<BlockPos, Float> spawn,
                      Consumer<Map<String, List<BlockPos>>> groups) {
        Map<String, List<BlockPos>> found = new LinkedHashMap<>();
        for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(origin, new StructurePlaceSettings(), Blocks.STRUCTURE_BLOCK)) {
            if (info.nbt() == null || !"DATA".equals(info.nbt().getString("mode"))) {
                continue;
            }
            String metadata = info.nbt().getString("metadata").trim();
            BlockPos pos = info.pos();
            int colon = metadata.indexOf(':');
            String kind = colon < 0 ? metadata : metadata.substring(0, colon);
            String value = colon < 0 ? "" : metadata.substring(colon + 1);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            switch (kind) {
                case "spawn" -> spawn.accept(pos, value.isEmpty() ? Float.NaN : Float.parseFloat(value));
                case "power" -> {
                    level.setBlock(pos, LAMP.defaultBlockState(), Block.UPDATE_CLIENTS);
                    found.computeIfAbsent(value, g -> new ArrayList<>()).add(pos);
                }
                case "ingredients" -> barrel(level, pos, ingredientsOf(level, ResourceLocation.parse(value)));
                case "deliver" -> barrel(level, pos, SandboxMilestones.get(value).map(SandboxMilestones.Milestone::deliver).orElseGet(() -> {
                    Arffornia.LOGGER.error("Plot marker {}: no sandbox milestone {}", pos, value);
                    return List.of();
                }));
                case "stock" -> workshop(level, pos);
                case "tower" -> PlotLandmark.build(level, pos.offset(offset(value)));
                default -> Arffornia.LOGGER.warn("Plot marker {} has unknown metadata '{}'", pos, metadata);
            }
        }
        groups.accept(Map.copyOf(found));
    }

    /** A member left, maybe with what the plot's barrels held: whoever stays finds there what their next steps still take. */
    static void refill(ServerLevel level, BlockPos origin, StructureTemplate template, TutorialSession session, List<ServerPlayer> staying) {
        for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(origin, new StructurePlaceSettings(), Blocks.STRUCTURE_BLOCK)) {
            String metadata = info.nbt() == null ? "" : info.nbt().getString("metadata").trim();
            String value = metadata.substring(metadata.indexOf(':') + 1);
            if (metadata.startsWith("ingredients:")) {
                ResourceLocation item = ResourceLocation.parse(value);
                boolean isAtHand = staying.stream().anyMatch(member -> HeldItems.coversRecipe(member, item)
                        || HeldItems.count(member, stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item)) > 0);
                if (!isAtHand && isStillAsked(session, value)) {
                    barrel(level, info.pos(), ingredientsOf(level, item));
                }
            } else if (metadata.startsWith("deliver:") && !HeldItems.coversDelivery(staying.getFirst(), value) && isStillAsked(session, value)) {
                barrel(level, info.pos(), SandboxMilestones.get(value).map(SandboxMilestones.Milestone::deliver).orElse(List.of()));
            }
        }
    }

    /** Whether the present step or a later one makes, places or delivers this; a click on a placed block takes nothing. */
    private static boolean isStillAsked(TutorialSession session, String id) {
        return session.def().steps().stream().skip(session.stepIndex()).map(TutorialStep::completeWhen)
                .filter(when -> Set.of("item_crafted", "place_block", "milestone_delivered").contains(when.trigger()))
                .anyMatch(when -> Stream.of("block", "item", "milestone").anyMatch(key -> when.args().has(key) && when.args().get(key).getAsString().equals(id)));
    }

    static BlockPos offset(String value) {
        String[] parts = value.split(",");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    /** Where the template's {@code tower} marker puts the finished Space Elevator, if it has one. */
    static Optional<BlockPos> tower(StructureTemplate template, BlockPos origin) {
        return template.filterBlocks(origin, new StructurePlaceSettings(), Blocks.STRUCTURE_BLOCK).stream()
                .filter(info -> info.nbt() != null && info.nbt().getString("metadata").startsWith("tower:"))
                .map(info -> info.pos().offset(offset(info.nbt().getString("metadata").substring("tower:".length())))).findFirst();
    }

    /** Lights a group of lamps; the state stays, since a copper bulb only changes on a redstone pulse. */
    public static void powerOn(ServerLevel level, List<BlockPos> lamps) {
        for (BlockPos pos : lamps) {
            if (level.getBlockState(pos).is(LAMP)) {
                level.setBlock(pos, level.getBlockState(pos).setValue(CopperBulbBlock.LIT, true), Block.UPDATE_ALL);
            }
        }
    }

    /** Machines pasted from the template serve the session's sandbox, like the ones its members place. */
    static void linkMachines(ServerLevel level, BlockPos origin, Vec3i size, long sandboxId) {
        for (int cx = origin.getX() >> 4; cx <= (origin.getX() + size.getX()) >> 4; cx++) {
            for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + size.getZ()) >> 4; cz++) {
                for (BlockEntity entity : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                    if (entity instanceof MachineBlockEntity machine) {
                        machine.linkToProgression(sandboxId);
                    } else if (entity instanceof SpaceElevatorBlockEntity elevator) {
                        elevator.linkToProgression(sandboxId);
                    }
                }
            }
        }
    }

    /**
     * After a step back the plot is fresh from its template, so a machine holding items got them from the replay: its
     * crafts are echoes of earlier steps and must not complete the step gone back to.
     */
    static void markReplayedMachines(ServerLevel level, BlockPos origin, Vec3i size) {
        for (int cx = origin.getX() >> 4; cx <= (origin.getX() + size.getX()) >> 4; cx++) {
            for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + size.getZ()) >> 4; cz++) {
                for (BlockEntity entity : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                    if (entity instanceof MachineBlockEntity machine && holdsItems(machine)) {
                        machine.markReplayed();
                    }
                }
            }
        }
    }

    private static boolean holdsItems(MachineBlockEntity machine) {
        for (int slot = 0; slot < machine.items().getSlots(); slot++) {
            if (!machine.items().getStackInSlot(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** The ingredients of the first crafting-table recipe that makes {@code item}, one stack per ingredient kind. */
    static List<ItemStack> ingredientsOf(ServerLevel level, ResourceLocation item) {
        for (RecipeHolder<?> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = RecipeResults.of(holder, level.registryAccess());
            if (!BuiltInRegistries.ITEM.getKey(result.getItem()).equals(item)) {
                continue;
            }
            Map<Item, Integer> counts = new HashMap<>();
            for (Ingredient ingredient : holder.value().getIngredients()) {
                ItemStack[] options = ingredient.getItems();
                if (options.length > 0) {
                    counts.merge(options[0].getItem(), 1, Integer::sum);
                }
            }
            List<ItemStack> stacks = new ArrayList<>();
            counts.forEach((ingredientItem, count) -> stacks.add(new ItemStack(ingredientItem, count)));
            return stacks;
        }
        Arffornia.LOGGER.error("Plot marker: no crafting-table recipe makes {}", item);
        return List.of();
    }

    private static void workshop(ServerLevel level, BlockPos pos) {
        Component name = Component.translatable("tutorial.arffornia.workshop");
        barrel(level, pos, List.of());
        if (level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            barrel.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, name).build(), DataComponentPatch.EMPTY);
        }
        level.setBlock(pos.above(), Blocks.OAK_SIGN.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos.above()) instanceof SignBlockEntity sign) {
            // Waxed, or a click would open the sign's editor.
            sign.setWaxed(true);
            SignText text = new SignText().setMessage(1, name).setMessage(2, Component.translatable("tutorial.arffornia.workshop.sign")).setColor(DyeColor.ORANGE).setHasGlowingText(true);
            sign.setText(text, true);
            sign.setText(text, false);
        }
    }

    /** Adds what is missing from {@code contents}: a refill finds what the players left. */
    private static void barrel(ServerLevel level, BlockPos pos, List<ItemStack> contents) {
        level.setBlock(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            Map<Item, Integer> left = new HashMap<>();
            contents.forEach(stack -> left.put(stack.getItem(), barrel.countItem(stack.getItem())));
            int slot = 0;
            for (ItemStack stack : contents) {
                ItemStack rest = stack.copy();
                int present = Math.min(rest.getCount(), left.get(stack.getItem()));
                left.merge(stack.getItem(), -present, Integer::sum);
                rest.shrink(present);
                for (; !rest.isEmpty() && slot < barrel.getContainerSize(); slot++) {
                    if (barrel.getItem(slot).isEmpty()) {
                        barrel.setItem(slot, rest.split(rest.getMaxStackSize()));
                    }
                }
            }
        }
    }
}
