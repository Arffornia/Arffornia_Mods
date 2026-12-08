package fr.thegostsniperfr.arffornia.command.zone;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import fr.thegostsniperfr.arffornia.zone.ZoneManifest;
import fr.thegostsniperfr.arffornia.zone.ZonePlacer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

/**
 * {@code /arffornia zone list|place|slots|forget}: places a zone built by {@code tools/build} (the spawn) at an anchor
 * position, the centre of the zone at walking level, and optionally makes its spawn slot the world spawn; that
 * placement is recorded ({@link PlacedZones}: protected, {@code /station} target) until {@code forget}.
 */
public final class ZoneCommand {
    public static final int PERMISSION = 3;
    private static final DynamicCommandExceptionType UNKNOWN_ZONE =
            new DynamicCommandExceptionType(id -> Component.translatable("commands.arffornia.zone.unknown", String.valueOf(id)));
    private static final SuggestionProvider<CommandSourceStack> ZONES = (context, builder) ->
            SharedSuggestionProvider.suggestResource(ZonePlacer.zones(context.getSource().getServer()), builder);

    private static final SuggestionProvider<CommandSourceStack> PLACED = (context, builder) ->
            SharedSuggestionProvider.suggestResource(PlacedZones.get(context.getSource().getServer()).zones(), builder);

    private ZoneCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("zone")
                .requires(source -> source.hasPermission(PERMISSION))
                .then(Commands.literal("list").executes(ZoneCommand::list))
                .then(Commands.literal("place")
                        .then(Commands.argument("zone", ResourceLocationArgument.id()).suggests(ZONES)
                                .then(Commands.argument("anchor", BlockPosArgument.blockPos())
                                        .executes(context -> place(context, false))
                                        .then(Commands.literal("setspawn").executes(context -> place(context, true))))))
                .then(Commands.literal("forget")
                        .then(Commands.argument("zone", ResourceLocationArgument.id()).suggests(PLACED).executes(ZoneCommand::forget)))
                .then(Commands.literal("slots")
                        .then(Commands.argument("zone", ResourceLocationArgument.id()).suggests(ZONES)
                                .then(Commands.argument("anchor", BlockPosArgument.blockPos()).executes(ZoneCommand::slots))));
    }

    private static ZoneManifest manifest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(context, "zone");
        return ZonePlacer.manifest(context.getSource().getServer(), id).orElseThrow(() -> UNKNOWN_ZONE.create(id));
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        List<ResourceLocation> zones = ZonePlacer.zones(context.getSource().getServer());
        context.getSource().sendSuccess(() -> Component.translatable("commands.arffornia.zone.list", zones.size(),
                String.join(", ", zones.stream().map(ResourceLocation::toString).toList())), false);
        return zones.size();
    }

    private static int place(CommandContext<CommandSourceStack> context, boolean setSpawn) throws CommandSyntaxException {
        ZoneManifest manifest = manifest(context);
        CommandSourceStack source = context.getSource();
        BlockPos anchor = BlockPosArgument.getBlockPos(context, "anchor");
        ZonePlacer.Placed placed;
        try {
            placed = ZonePlacer.place(source.getLevel(), manifest, anchor);
        } catch (IllegalStateException e) {
            source.sendFailure(Component.translatable("commands.arffornia.zone.failed", manifest.zone(), e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.arffornia.zone.placed", manifest.zone(),
                placed.origin().toShortString(), placed.tiles()).withStyle(ChatFormatting.GREEN), true);
        placed.ground().ifPresent(ground -> source.sendSuccess(() -> Component.translatable("commands.arffornia.zone.ground",
                ground.filled(), ground.graded()), true));
        if (placed.clippedTiles() > 0) {
            source.sendFailure(Component.translatable("commands.arffornia.zone.clipped", placed.clippedTiles()));
        }
        if (setSpawn) {
            ZonePlacer.setWorldSpawn(source.getLevel(), manifest, placed);
            PlacedZones.get(source.getServer()).record(ResourceLocationArgument.getId(context, "zone"), source.getLevel(), manifest, placed, anchor);
            source.sendSuccess(() -> Component.translatable("commands.arffornia.zone.recorded", manifest.zone()), true);
            source.sendSuccess(() -> Component.translatable("commands.arffornia.zone.spawn_set",
                    placed.spawn().toShortString()).withStyle(ChatFormatting.GREEN), true);
        }
        return placed.tiles();
    }

    private static int forget(CommandContext<CommandSourceStack> context) {
        ResourceLocation id = ResourceLocationArgument.getId(context, "zone");
        if (!PlacedZones.get(context.getSource().getServer()).forget(id)) {
            context.getSource().sendFailure(Component.translatable("commands.arffornia.zone.not_placed", id.toString()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.arffornia.zone.forgotten", id.toString()), true);
        return 1;
    }

    private static int slots(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ZoneManifest manifest = manifest(context);
        BlockPos origin = manifest.origin(BlockPosArgument.getBlockPos(context, "anchor"));
        CommandSourceStack source = context.getSource();
        int count = 0;
        for (Map.Entry<String, List<ZoneManifest.Slot>> entry : manifest.slots().entrySet()) {
            for (ZoneManifest.Slot slot : entry.getValue()) {
                BlockPos pos = origin.offset(slot.pos());
                source.sendSuccess(() -> Component.translatable("commands.arffornia.zone.slot", entry.getKey(), pos.toShortString(),
                        Math.round(slot.yaw())), false);
                count++;
            }
        }
        return count;
    }
}
