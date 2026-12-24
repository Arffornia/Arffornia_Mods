package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The list of a machine's sheet the player keeps in sight while gathering. Once they look at a controller of that machine it
 * follows that one structure and asks only for what is left there; it goes away when the machine is formed.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PinnedList {
    enum Kind { BLOCKS, MATERIALS }

    private record Pinned(ResourceLocation machine, Kind kind) {
    }

    /** What the HUD shows. */
    record Content(MultiblockDefinition machine, Kind kind, List<Stock.Need> needs) {
    }

    private static final int REFRESH_TICKS = 10;

    @Nullable
    private static Pinned pinned;
    @Nullable
    private static GlobalPos site;
    private static Map<Block, Integer> left = Map.of();
    @Nullable
    private static Content content;

    private PinnedList() {
    }

    static boolean isPinned(MultiblockDefinition machine, Kind kind) {
        return new Pinned(machine.id(), kind).equals(pinned);
    }

    static void toggle(MultiblockDefinition machine, Kind kind) {
        Pinned asked = new Pinned(machine.id(), kind);
        if (asked.equals(pinned)) {
            clear();
            return;
        }
        if (pinned == null || !pinned.machine().equals(asked.machine())) {
            leaveSite();
        }
        pinned = asked;
        refresh();
    }

    public static void clear() {
        pinned = null;
        content = null;
        leaveSite();
    }

    public static void pinForTests(String machine, boolean isMaterials) {
        clear();
        MachineSheet.definition(machine).ifPresent(definition -> toggle(definition, isMaterials ? Kind.MATERIALS : Kind.BLOCKS));
    }

    private static void leaveSite() {
        site = null;
        left = Map.of();
    }

    /** The plan around {@code controller} was just looked at: {@code remaining} is what it still misses. */
    public static void built(ClientLevel level, BlockPos controller, MultiblockDefinition machine, Map<Block, Integer> remaining) {
        if (pinned == null || !pinned.machine().equals(machine.id())) {
            return;
        }
        GlobalPos here = GlobalPos.of(level.dimension(), controller.immutable());
        if (site == null || site.equals(here)) {
            site = here;
            left = Map.copyOf(remaining);
        }
    }

    @Nullable
    static Content content() {
        return content;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (pinned != null && level != null && level.getGameTime() % REFRESH_TICKS == 0) {
            checkSite(level);
            refresh();
        }
    }

    private static void checkSite(ClientLevel level) {
        if (site == null || !site.dimension().equals(level.dimension()) || !level.isLoaded(site.pos())) {
            return;
        }
        boolean isStillBuilt = MultiblockDefinitions.forTrigger(level, level.getBlockState(site.pos()).getBlock())
                .filter(definition -> definition.id().equals(pinned.machine())).isPresent();
        if (!isStillBuilt && level.getBlockEntity(site.pos()) instanceof MultiblockMachineBlockEntity) {
            clear();
        } else if (!isStillBuilt) {
            leaveSite();
        }
    }

    private static void refresh() {
        content = pinned == null ? null : MultiblockDefinitions.client().stream().filter(definition -> definition.id().equals(pinned.machine())).findFirst()
                .map(PinnedList::contentOf).orElse(null);
    }

    @Nullable
    private static Content contentOf(MultiblockDefinition machine) {
        MachineSheet sheet = MachineSheet.of(machine);
        Map<Block, Integer> wanted = site == null ? sheet.needs(0) : sheet.chosen(left);
        if (wanted.isEmpty()) {
            return null;
        }
        Content fresh = new Content(machine, pinned.kind(), pinned.kind() == Kind.BLOCKS ? Stock.blocks(wanted) : Stock.materials(sheet, wanted));
        // the same object as long as nothing changed, so the HUD keeps its layout
        return fresh.equals(content) ? content : fresh;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }
}
