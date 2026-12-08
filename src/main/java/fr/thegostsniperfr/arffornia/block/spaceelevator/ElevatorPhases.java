package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The three build phases of the Space Elevator (machines plan v2 section 7.2, spec 025 amendment of 2026-12-08): the
 * kit is phase 0, then foundation, tower and crown, each paid with early materials put in the Elevator's storage.
 */
public final class ElevatorPhases {
    public static final int KIT = 0;
    public static final int FOUNDATION = 1;
    public static final int TOWER = 2;
    public static final int CROWN = 3;
    public static final int LAST = CROWN;

    /**
     * Decision G2 (recommended, pending Brian's confirmation): milestone deliveries open once the foundation stands.
     * Set to {@link #CROWN} to ask for the whole tower before the first launch.
     */
    public static final int DELIVERY_PHASE = FOUNDATION;

    /** The Noyau module is fed only into a finished Elevator (G2). Nothing reads it until the Noyau port exists. */
    public static final int MODULE_PHASE = CROWN;

    public record Cost(Item item, int count) {
    }

    private static final List<List<Cost>> COSTS = List.of(
            List.of(),
            List.of(new Cost(Items.IRON_BLOCK, 8), new Cost(Items.STONE_BRICKS, 192)),
            List.of(new Cost(Items.IRON_BLOCK, 16), new Cost(Items.COPPER_BLOCK, 16), new Cost(Items.STONE_BRICKS, 128)),
            List.of(new Cost(Items.IRON_BLOCK, 8), new Cost(Items.SMOOTH_STONE, 64), new Cost(Items.GLASS, 32), new Cost(Items.REDSTONE_BLOCK, 1)));

    private static final List<String> NAMES = List.of("kit", "foundation", "tower", "crown");

    private ElevatorPhases() {
    }

    /** What building {@code phase} consumes; empty for the kit. */
    public static List<Cost> cost(int phase) {
        return COSTS.get(phase);
    }

    public static Component name(int phase) {
        return Component.translatable("gui.arffornia.space_elevator.phase." + NAMES.get(phase));
    }
}
