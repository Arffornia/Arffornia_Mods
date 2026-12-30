package fr.thegostsniperfr.arffornia.command.cosmetic;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.thegostsniperfr.arffornia.cosmetic.Cosmetics;
import fr.thegostsniperfr.arffornia.cosmetic.Outfit;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

/** {@code /arffornia cosmetic try|bare|end}: an admin dresses players without the website, until they leave (permission level 2). */
public final class CosmeticCommand {
    private static final int ADMIN_LEVEL = 2;
    private static final DynamicCommandExceptionType UNKNOWN =
            new DynamicCommandExceptionType(key -> Component.translatable("commands.arffornia.cosmetic.unknown", String.valueOf(key)));
    private static final SimpleCommandExceptionType OFF = new SimpleCommandExceptionType(Component.translatable("commands.arffornia.cosmetic.off"));

    private CosmeticCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("cosmetic")
                .requires(source -> source.hasPermission(ADMIN_LEVEL))
                .then(Commands.literal("try").then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("cosmetic", ResourceLocationArgument.id())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(Outfit.MODELLED, builder))
                                .executes(CosmeticCommand::tryOn))))
                .then(Commands.literal("bare").then(Commands.argument("targets", EntityArgument.players())
                        .executes(context -> each(context, "commands.arffornia.cosmetic.bare", player -> Cosmetics.tryOn(player, Outfit.NONE)))))
                .then(Commands.literal("end").then(Commands.argument("targets", EntityArgument.players())
                        .executes(context -> each(context, "commands.arffornia.cosmetic.ended", Cosmetics::endTryOn))));
    }

    private static int tryOn(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ResourceLocation key = ResourceLocationArgument.getId(context, "cosmetic");
        if (!Outfit.MODELLED.contains(key)) {
            throw UNKNOWN.create(key);
        }
        return each(context, "commands.arffornia.cosmetic.worn", player -> Cosmetics.tryOn(player, player.getData(ModAttachments.OUTFIT).with(key)));
    }

    private static int each(CommandContext<CommandSourceStack> context, String done, Consumer<ServerPlayer> change) throws CommandSyntaxException {
        if (!Cosmetics.isEnabled()) {
            throw OFF.create();
        }
        var players = EntityArgument.getPlayers(context, "targets");
        players.forEach(change);
        context.getSource().sendSuccess(() -> Component.translatable(done, players.size()), true);
        return players.size();
    }
}
