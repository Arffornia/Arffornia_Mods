package fr.thegostsniperfr.arffornia.item;

import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.station.StationTeleport;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Points to the station's spawn point through the vanilla lodestone target (untracked, so no lodestone block is
 * needed), refreshed on the server while carried; right-click is {@code /station}.
 */
public class StationCompassItem extends Item {
    private static final int REFRESH_TICKS = 40;

    public StationCompassItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static ItemStack pointing(GlobalPos target) {
        ItemStack stack = new ItemStack(ModItems.STATION_COMPASS.get());
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(target), false));
        return stack;
    }

    public static Optional<GlobalPos> target(ItemStack stack) {
        LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
        return tracker == null ? Optional.empty() : tracker.target();
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player && (player.tickCount % REFRESH_TICKS == 0 || target(stack).isEmpty())) {
            GlobalPos station = StationTeleport.destination(player.server, StationConfig.zone()).global();
            if (!target(stack).equals(Optional.of(station))) {
                stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(station), false));
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            StationTeleport.start(server);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.arffornia.station_compass.points").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.arffornia.station_compass.use").withStyle(ChatFormatting.GOLD));
    }
}
