package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Map;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundMultiblocksPacket;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Forms structures with the Wrench. A structure forms for the progression of the player who wrenches it, only while
 * that progression is known, not retired and has unlocked the definition's stage; the machine then belongs to it (#18).
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class Multiblocks {
    private static final long STATUS_COOLDOWN_MS = 250;
    private static final String READY = "chat.arffornia.multiblock.ready";
    private static final String STATUS = "chat.arffornia.multiblock.status";
    private static final String STATUS_WRONG = "chat.arffornia.multiblock.status_wrong";
    private static final String STATUS_BURIED = "chat.arffornia.multiblock.status_buried";
    private static final Set<String> PROGRESS_KEYS = Set.of(READY, STATUS, STATUS_WRONG, STATUS_BURIED);

    public enum Result { FORMED, NO_PROGRESSION, NOT_SERVING, LOCKED, INCOMPLETE }

    private Multiblocks() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new MultiblockLoader());
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        ClientboundMultiblocksPacket packet = ClientboundMultiblocksPacket.of(MultiblockDefinitions.server());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, packet));
    }

    /** Empty when the block at {@code pos} triggers no structure. */
    public static Optional<Result> tryForm(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!planTrigger(level, pos).equals(pos)) {
            explain(level, pos, player);
            return Optional.of(Result.INCOMPLETE);
        }
        return MultiblockDefinitions.forTrigger(level, level.getBlockState(pos).getBlock())
                .map(definition -> tryForm(level, pos, player, definition));
    }

    public static Result tryForm(ServerLevel level, BlockPos pos, ServerPlayer player, MultiblockDefinition definition) {
        long progressionId = Progressions.activeProgressionOf(player);
        if (progressionId == ModAttachments.NO_PROGRESSION) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.no_progression").withStyle(ChatFormatting.RED));
            return Result.NO_PROGRESSION;
        }
        if (!MachineProgressions.checkServing(player, progressionId)) {
            return Result.NOT_SERVING;
        }
        if (!Stages.isUnlocked(level.getServer(), progressionId, definition.stage())) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.multiblock.locked", definition.master().getName()).withStyle(ChatFormatting.RED));
            return Result.LOCKED;
        }
        Optional<Formation> formation = definition.shape().match(level, pos);
        if (formation.isEmpty()) {
            Component problem = definition.shape().problem(level, pos, definition.master().getName()).orElseGet(() ->
                    Component.translatable("chat.arffornia.multiblock.incomplete", definition.master().getName(),
                            definition.shape().missing(level, pos, planFacing(level.getBlockState(pos))).size()));
            player.sendSystemMessage(problem.copy().withStyle(ChatFormatting.YELLOW));
            return Result.INCOMPLETE;
        }
        form(level, definition, formation.get(), progressionId);
        player.sendSystemMessage(Component.translatable("chat.arffornia.multiblock.formed", definition.master().getName()).withStyle(ChatFormatting.GREEN));
        TriggerBus.fire(player, TriggerEvent.of("multiblock_formed",
                Map.of("multiblock", BuiltInRegistries.BLOCK.getKey(definition.master()).toString())).at(pos));
        return Result.FORMED;
    }

    /**
     * Tells the player what is left to build around the unformed controller at {@code pos}, or that the Wrench comes next.
     * It goes above the hotbar: chat lines stay, cover the plan and go out of date. A broken rule takes a sentence, so chat.
     * On the clicked controller itself the hologram already says that it is too low or complete.
     */
    public static void explain(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!ServerPayloadChecks.allowRequest(player, "multiblock_status", STATUS_COOLDOWN_MS)) {
            return;
        }
        BlockPos trigger = planTrigger(level, pos);
        MultiblockDefinitions.forTrigger(level, level.getBlockState(trigger).getBlock())
                .ifPresent(definition -> {
                    BlockGetter loaded = new LoadedBlocks(level);
                    boolean isReady = definition.shape().match(loaded, trigger).isPresent();
                    BuildProgress progress = progress(loaded, trigger, definition);
                    if (trigger.equals(pos) && (isReady || progress.buried() > 0)) {
                        return;
                    }
                    boolean breaksRule = !isReady && progress.isComplete();
                    player.displayClientMessage(status(loaded, trigger, definition), !breaksRule);
                });
    }

    /**
     * The trigger whose plan the one at {@code pos} belongs to: the crucible for the controller of an Alloy Furnace kiln,
     * itself otherwise. A controller whose own structure is complete stays on its own.
     */
    public static BlockPos planTrigger(Level level, BlockPos pos) {
        BlockGetter loaded = new LoadedBlocks(level);
        Block block = loaded.getBlockState(pos).getBlock();
        Optional<BlockPos> hub = MultiblockDefinitions.all(level).stream()
                .filter(definition -> definition.shape() instanceof LinkedUnitsShape shape && shape.unitTrigger() == block)
                .flatMap(definition -> ((LinkedUnitsShape) definition.shape()).hubOf(loaded, pos, definition.trigger()).stream())
                .findFirst();
        boolean isComplete = hub.isPresent() && MultiblockDefinitions.forTrigger(level, block)
                .flatMap(definition -> definition.shape().match(loaded, pos)).isPresent();
        return isComplete ? pos : hub.orElse(pos);
    }

    /** Whether the block at {@code pos} is one of this mod's that some structure is built from, and not yet part of one. */
    public static boolean isLoosePart(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof FormsInPlace inPlace && inPlace.structure() != null && holds(level, inPlace.structure(), pos)) {
            return false;
        }
        Block block = level.getBlockState(pos).getBlock();
        return BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Arffornia.MODID)
                && MultiblockDefinitions.all(level).stream().anyMatch(definition -> MultiblockPlan.of(definition).accepted().contains(block));
    }

    /** Whether the machine at {@code master} counts {@code pos} among its blocks; taken as true while its chunk is not loaded. */
    private static boolean holds(Level level, BlockPos master, BlockPos pos) {
        return !level.isLoaded(master) || level.getBlockEntity(master) instanceof MultiblockMachineBlockEntity machine && machine.parts().contains(pos);
    }

    /** Sneaking with a wrench picks blocks up, which a formed machine's blocks do not allow: say what does work. */
    public static void explainFormed(Player player) {
        if (player instanceof ServerPlayer) {
            player.displayClientMessage(Component.translatable("chat.arffornia.multiblock.sneak_on_formed").withStyle(ChatFormatting.YELLOW), true);
        }
    }

    /** Where the front of a plan looks while nothing built decides it: a plan never turns with the player. */
    public static Direction planFacing(BlockState trigger) {
        return trigger.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(Direction.NORTH);
    }

    /** Whether a message only says how far a structure is, as {@link #status} does; a rule it breaks or a port's side is other news. */
    public static boolean isProgress(Component message) {
        return message.getContents() instanceof TranslatableContents contents && PROGRESS_KEYS.contains(contents.getKey());
    }

    public static Component status(BlockGetter level, BlockPos pos, MultiblockDefinition definition) {
        MultiblockShape shape = definition.shape();
        Component machine = definition.master().getName();
        if (shape.match(level, pos).isPresent()) {
            return Component.translatable(READY, definition.trigger().getName()).withStyle(ChatFormatting.GREEN);
        }
        BuildProgress progress = progress(level, pos, definition);
        if (progress.isComplete()) {
            return shape.problem(level, pos, machine).orElseGet(() -> Component.translatable("chat.arffornia.multiblock.incomplete", machine, 0))
                    .copy().withStyle(ChatFormatting.YELLOW);
        }
        if (progress.buried() > 0) {
            return Component.translatable(STATUS_BURIED, progress.buried()).withStyle(ChatFormatting.YELLOW);
        }
        return Component.translatable(progress.wrong().isEmpty() ? STATUS : STATUS_WRONG,
                progress.toPlace(), progress.wrong().size()).withStyle(ChatFormatting.YELLOW);
    }

    private static BuildProgress progress(BlockGetter level, BlockPos pos, MultiblockDefinition definition) {
        return BuildProgress.of(level, pos, definition.shape().missing(level, pos, planFacing(level.getBlockState(pos))), MultiblockPlan.of(definition));
    }

    /** Only a player on the progression a structure belongs to may change its ports. */
    public static boolean mayConfigure(ServerPlayer player, MultiblockPartBlockEntity part) {
        MultiblockMachineBlockEntity machine = part.machine();
        return machine != null && mayConfigure(player, machine);
    }

    /** The formed machine a block that stayed itself belongs to, for a player who may change it. */
    public static boolean mayConfigure(ServerPlayer player, FormsInPlace part) {
        return part.structure() != null && player.level().getBlockEntity(part.structure()) instanceof MultiblockMachineBlockEntity machine && mayConfigure(player, machine);
    }

    /** Only a player on the progression a machine belongs to may change its faces. */
    public static boolean mayConfigure(ServerPlayer player, MachineBlockEntity machine) {
        return MachineProgressions.checkUse(player, machine.linkedProgressionId());
    }

    private static void form(ServerLevel level, MultiblockDefinition definition, Formation formation, long progressionId) {
        BlockState trigger = level.getBlockState(formation.trigger());
        turnPorts(level, definition, formation);
        for (BlockPos pos : formation.positions()) {
            if (pos.equals(formation.trigger())) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof FormsInPlace inPlace) {
                inPlace.joinStructure(formation.trigger());
                continue;
            }
            BlockState original = level.getBlockState(pos);
            level.setBlock(pos, ModBlocks.MULTIBLOCK_PART.get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part) {
                part.formed(original, formation.trigger());
            }
        }
        BlockState master = definition.master().defaultBlockState().setValue(MachineBlock.FACING, formation.facing());
        level.setBlock(formation.trigger(), master, Block.UPDATE_ALL);
        if (level.getBlockEntity(formation.trigger()) instanceof MultiblockMachineBlockEntity machine) {
            machine.formed(trigger, formation, progressionId);
            level.sendBlockUpdated(formation.trigger(), master, master, Block.UPDATE_CLIENTS);
        }
        // What hung on a block the machine's model does not fill comes off: it would float.
        formation.positions().forEach(pos -> level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL));
        // Neighbours may have cached "no capability" while the parts were being placed, before the master existed.
        formation.positions().forEach(level::invalidateCapabilities);
    }

    /** A port opens where the machine shows it, and never into the machine. One that works from every side stays as it is. */
    private static void turnPorts(ServerLevel level, MultiblockDefinition definition, Formation formation) {
        Set<PortKind> modelled = definition.master() instanceof MultiblockMasterBlock master ? master.modelledPorts() : Set.of();
        for (BlockPos pos : formation.positions()) {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof PortMouth port) || state.getValue(PortMouth.EVERY_SIDE)) {
                continue;
            }
            Direction given = port.mouth(state);
            boolean isModelled = port instanceof PortBlock block && modelled.contains(block.kind());
            Direction side = (isModelled ? definition.shape().mouth(formation, pos) : Optional.<Direction>empty())
                    .orElseGet(() -> PortMouth.outwards(formation.positions(), pos, given));
            if (side != given) {
                port.turn(level, pos, side);
            }
        }
    }

    /** A {@link FormsInPlace} block of the structure whose master is at {@code master} was removed: the structure comes apart. */
    public static void partRemoved(Level level, BlockPos pos, BlockPos master) {
        if (level.getBlockEntity(master) instanceof MultiblockMachineBlockEntity machine && machine.parts().contains(pos)) {
            machine.disassemble(pos);
        }
    }

    /** What a formed block drops: the block it replaced. Whether a player may harvest it is decided by {@link #canHarvest}. */
    static List<ItemStack> dropsOf(BlockState original, LootParams.Builder params) {
        return original.isAir() ? List.of() : original.getDrops(params);
    }

    /** A formed block harvests like the block it replaced, so one that needs a tool does not drop to a bare hand. */
    static boolean canHarvest(BlockState original, BlockGetter level, BlockPos pos, Player player) {
        return !original.isAir() && original.canHarvestBlock(level, pos, player);
    }

    /** How fast a formed block breaks: like the block it replaced, or like itself before the client knows that block. */
    static float destroyProgress(BlockState original, Player player, BlockGetter level, BlockPos pos, float fallback) {
        return original.isAir() ? fallback : original.getDestroyProgress(player, level, pos);
    }
}
