package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.util.Permissions;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.Set;

/**
 * The placed zones (the station) are safe (ux-rulebook HUB-09): no hostile mob spawns there, players take no damage
 * but {@code /kill} and the void, and only players with {@code arffornia.station.build} (op 2 by default) break, place
 * or blow up blocks. The first refused try is explained once in the action bar.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StationGuards {
    /** What an operator does on purpose: those spawns go through. */
    private static final Set<MobSpawnType> DELIBERATE = Set.of(MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND, MobSpawnType.BUCKET);

    private StationGuards() {
    }

    public static boolean protects(Level level, BlockPos pos) {
        return PlacedZones.protects(level, pos);
    }

    public static boolean mayBuild(Player player) {
        return player instanceof ServerPlayer server && PermissionAPI.getPermission(server, Permissions.STATION_BUILD);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSpawnPlacement(MobSpawnEvent.SpawnPlacementCheck event) {
        if (event.getEntityType().getCategory() == MobCategory.MONSTER && !DELIBERATE.contains(event.getSpawnType())
                && protects(event.getLevel().getLevel(), event.getPos())) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && protects(player.level(), player.blockPosition())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (!mayBuild(player) && protects(player.level(), event.getPos())) {
            event.setCanceled(true);
            tellOnce(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !protects(level, event.getPos())) {
            return;
        }
        if (event.getEntity() instanceof Player player) {
            if (!mayBuild(player)) {
                event.setCanceled(true);
                tellOnce(player);
            }
        } else {
            event.setCanceled(true);
        }
    }

    /** Buckets, flint and steel, bone meal and the like change blocks without a place event; doors and the gate still open. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || event.getItemStack().isEmpty() || event.getItemStack().is(ModItems.STATION_COMPASS.get())
                || mayBuild(player) || !protects(player.level(), event.getPos())) {
            return;
        }
        event.setUseItem(TriState.FALSE);
        if (event.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem
                || event.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem) {
            tellOnce(player);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel().isClientSide() || event.getExplosion().getIndirectSourceEntity() instanceof Player player && mayBuild(player)) {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> protects(event.getLevel(), pos));
    }

    @SubscribeEvent
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (!event.getEntity().level().isClientSide() && protects(event.getEntity().level(), event.getEntity().blockPosition())) {
            event.setCanGrief(false);
        }
    }

    private static void tellOnce(Player player) {
        if (player instanceof ServerPlayer server) {
            StationState state = server.getData(ModAttachments.STATION);
            if (!state.protectionTold()) {
                server.setData(ModAttachments.STATION, state.withProtectionTold());
                server.displayClientMessage(ServerLang.translatable("chat.arffornia.station.protected").withStyle(ChatFormatting.GOLD), true);
            }
        }
    }
}
