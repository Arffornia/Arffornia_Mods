package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineType;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * The machine of a formed structure, at the trigger's position. It owns inventory, energy and recipe processing; the
 * other blocks are {@link MultiblockPartBlock}s pointing here. It remembers the trigger block it replaced and where its
 * parts are, so any shape can be taken apart. Once formed it is drawn with the GeckoLib model named after its block
 * ({@code geo/block/<block>.geo.json}), playing {@code working} while a recipe runs and {@code idle} otherwise.
 */
public class MultiblockMachineBlockEntity extends MachineBlockEntity implements GeoBlockEntity {
    private static final int IDLE_AFTER_TICKS = 20;

    private BlockState original = Blocks.AIR.defaultBlockState();
    private List<BlockPos> parts = List.of();
    private boolean mirrored;
    private int units = 1;
    private boolean disassembling;
    private boolean working;
    private int ticksSinceRunning = IDLE_AFTER_TICKS;
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);

    public MultiblockMachineBlockEntity(BlockEntityType<?> blockEntityType, MachineType type, BlockPos pos, BlockState state) {
        super(blockEntityType, type, pos, state);
    }

    void formed(BlockState trigger, Formation formation, long progressionId) {
        this.original = trigger;
        this.parts = formation.positions().stream().filter(pos -> !pos.equals(worldPosition)).toList();
        this.mirrored = formation.mirrored();
        this.units = formation.units();
        linkToProgression(progressionId);
        onFormed();
    }

    /** Called once the structure is formed and its parts are known. */
    protected void onFormed() {
    }

    /** What a fluid port of this machine exposes for {@code mode}; null when the machine has no tank. */
    @Nullable
    public IFluidHandler fluidView(SideMode mode) {
        return null;
    }

    /**
     * Puts every block of the structure back as it was before formation, except {@code removed}, the block being
     * broken. Called once, by whichever block of the structure goes first.
     */
    void disassemble(BlockPos removed) {
        if (disassembling || level == null || level.isClientSide()) {
            return;
        }
        disassembling = true;
        for (BlockPos pos : parts) {
            if (!pos.equals(removed) && level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.belongsTo(worldPosition)) {
                level.setBlock(pos, part.original(), 3);
            }
        }
        if (!worldPosition.equals(removed)) {
            level.setBlock(worldPosition, original, 3);
        }
    }

    @Override
    public void serverTick(ServerLevel level) {
        super.serverTick(level);
        ticksSinceRunning = status() == MachineStatus.RUNNING ? 0 : Math.min(ticksSinceRunning + 1, IDLE_AFTER_TICKS);
        // An underpowered machine alternates RUNNING and NO_ENERGY every few ticks; it should look like it keeps working.
        boolean looksWorking = ticksSinceRunning < IDLE_AFTER_TICKS;
        if (looksWorking != working) {
            working = looksWorking;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Whether a recipe is running; on the client, as last sent by the server. */
    public boolean working() {
        return working;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String model = BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
        RawAnimation workingLoop = RawAnimation.begin().thenLoop("animation." + model + ".working");
        RawAnimation idleLoop = RawAnimation.begin().thenLoop("animation." + model + ".idle");
        controllers.add(new AnimationController<>(this, "state", 5, state -> state.setAndContinue(working ? workingLoop : idleLoop)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    @Override
    protected boolean canOperate() {
        return !parts.isEmpty();
    }

    public BlockState original() {
        return original;
    }

    public List<BlockPos> parts() {
        return parts;
    }

    public boolean mirrored() {
        return mirrored;
    }

    /** How many units the structure links, such as the kilns of an Alloy Furnace; 1 for a single structure. */
    public int units() {
        return units;
    }

    public AABB bounds() {
        AABB box = new AABB(worldPosition);
        for (BlockPos pos : parts) {
            box = box.minmax(new AABB(pos));
        }
        return box;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        ListTag list = new ListTag();
        parts.forEach(pos -> list.add(NbtUtils.writeBlockPos(pos)));
        tag.put("parts", list);
        tag.putBoolean("mirrored", mirrored);
        tag.putInt("units", units);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        List<BlockPos> loaded = new ArrayList<>();
        for (Tag entry : tag.getList("parts", Tag.TAG_INT_ARRAY)) {
            NbtUtils.readBlockPos(wrap(entry), "pos").ifPresent(loaded::add);
        }
        parts = List.copyOf(loaded);
        mirrored = tag.getBoolean("mirrored");
        units = Math.max(1, tag.getInt("units"));
        working = tag.getBoolean("working");
    }

    private static CompoundTag wrap(Tag entry) {
        CompoundTag holder = new CompoundTag();
        holder.put("pos", entry);
        return holder;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        ListTag list = new ListTag();
        parts.forEach(pos -> list.add(NbtUtils.writeBlockPos(pos)));
        tag.put("parts", list);
        tag.putBoolean("mirrored", mirrored);
        tag.putInt("units", units);
        tag.putBoolean("working", working);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
