package fr.thegostsniperfr.arffornia.report;

import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the server knows about a player who reports a problem; nothing here comes from the client. */
final class ReportFacts {
    private static final double LOOK_DISTANCE = 20;
    private static final int MAX_MACHINE_STATE = 500;

    private ReportFacts() {
    }

    static JsonObject of(ServerPlayer player) {
        JsonObject facts = new JsonObject();
        BlockPos at = player.blockPosition();
        facts.addProperty("dimension", player.level().dimension().location().toString());
        facts.addProperty("x", at.getX());
        facts.addProperty("y", at.getY());
        facts.addProperty("z", at.getZ());
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty()) {
            facts.addProperty("held_item", BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
        }
        if (player.pick(LOOK_DISTANCE, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos target = hit.getBlockPos();
            BlockState state = player.level().getBlockState(target);
            facts.addProperty("target_block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            facts.addProperty("target_position", target.getX() + " " + target.getY() + " " + target.getZ());
            String machine = machineState(player.serverLevel(), target, state);
            if (!machine.isEmpty()) {
                facts.addProperty("machine_state", machine);
            }
        }
        Progressions.find(player.server, Progressions.activeProgressionOf(player)).filter(ProgressionSnapshot::hasOpenTarget)
                .map(ProgressionSnapshot::targetKey).ifPresent(key -> facts.addProperty("goal", key));
        ModList.get().getModContainerById(Arffornia.MODID)
                .ifPresent(mod -> facts.addProperty("server_mod_version", mod.getModInfo().getVersion().toString()));
        facts.addProperty("language", player.clientInformation().language());
        return facts;
    }

    private static String machineState(ServerLevel level, BlockPos pos, BlockState state) {
        List<String> parts = new ArrayList<>();
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof MultiblockPartBlockEntity part && part.machine() != null) {
            entity = part.machine();
            parts.add("machine=" + BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()));
        }
        if (entity instanceof MachineBlockEntity machine) {
            parts.add("status=" + machine.status().name().toLowerCase(Locale.ROOT));
            parts.add("progress=" + machine.progress());
            parts.add("energy=" + machine.energy().getEnergyStored() + "/" + machine.energy().getMaxEnergyStored());
            parts.add("recipe=" + machine.selectedRecipeId());
        } else if (entity instanceof SpaceElevatorBlockEntity elevator) {
            parts.add("phase=" + elevator.phase());
            parts.add("powered=" + elevator.isPowered());
            parts.add("deliveries_open=" + elevator.deliveriesOpen());
        }
        state.getValues().forEach((property, value) -> parts.add(property.getName() + "=" + value));
        String text = String.join(", ", parts);
        return text.length() > MAX_MACHINE_STATE ? text.substring(0, MAX_MACHINE_STATE) : text;
    }
}
