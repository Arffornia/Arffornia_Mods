package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.command.admin.GameModeShortcuts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.concurrent.atomic.AtomicInteger;

@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class GameModeShortcutGameTests {
    private GameModeShortcutGameTests() {
    }

    private static boolean run(CommandSourceStack source, String command) {
        try {
            return source.getServer().getCommands().getDispatcher().execute(command, source) > 0;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    @GameTest(template = "platform")
    public static void anOperatorSwitchesToEveryModeWithItsNumber(GameTestHelper helper) {
        ServerPlayer player = TutorialCommandGameTests.player(helper);
        CommandSourceStack operator = player.createCommandSourceStack().withPermission(2);

        for (int id : new int[]{1, 2, 3, 0}) {
            helper.assertTrue(run(operator, "gm" + id), "gm" + id + " runs");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.byId(id), "gm" + id + " sets its mode");
        }
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void anOperatorSwitchesAnotherPlayerOnly(GameTestHelper helper) {
        ServerPlayer operator = TutorialCommandGameTests.player(helper);
        ServerPlayer other = TutorialCommandGameTests.player(helper);
        CommandSourceStack source = operator.createCommandSourceStack().withPermission(2);

        helper.assertTrue(run(source, "execute in minecraft:overworld run gm1 " + other.getGameProfile().getName()), "gm1 takes a player");

        helper.assertTrue(other.gameMode.getGameModeForPlayer() == GameType.CREATIVE, "the named player changes");
        helper.assertTrue(operator.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "the operator does not");
        operator.server.getPlayerList().remove(operator);
        other.server.getPlayerList().remove(other);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aShortcutReportsItsResultOnce(GameTestHelper helper) {
        ServerPlayer player = TutorialCommandGameTests.player(helper);
        AtomicInteger results = new AtomicInteger();
        CommandSourceStack operator = player.createCommandSourceStack().withPermission(2).withCallback((success, result) -> results.addAndGet(success ? result : 100));

        player.server.getCommands().performPrefixedCommand(operator, "gm1");
        player.server.getCommands().performPrefixedCommand(operator, "gm0 @s");

        helper.assertTrue(results.get() == 2, "two commands give two results, got " + results.get());
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aPlayerWithoutRightsCannotSwitch(GameTestHelper helper) {
        ServerPlayer player = TutorialCommandGameTests.player(helper);

        CommandSourceStack source = player.createCommandSourceStack();
        CommandNode<CommandSourceStack> gm1 = player.server.getCommands().getDispatcher().getRoot().getChild("gm1");

        helper.assertTrue(!run(source, "gm1"), "gm1 is refused");
        helper.assertTrue(!gm1.canUse(source) && gm1.canUse(source.withPermission(2)), "only an operator is offered gm1");

        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "the mode does not change");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    /** What {@code /execute as} does with a permission mod: the right belongs to who typed, not to who is moved. */
    @GameTest(template = "platform")
    public static void theRightIsAskedOfWhoeverTyped(GameTestHelper helper) throws CommandSyntaxException {
        ServerPlayer allowed = TutorialCommandGameTests.player(helper);
        ServerPlayer moved = TutorialCommandGameTests.player(helper);
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.register(Commands.literal("gamemode").requires(source -> source.getEntity() == allowed)
                .then(Commands.literal("creative").executes(ctx -> 0)));
        GameModeShortcuts.register(dispatcher);

        ParseResults<CommandSourceStack> typed = dispatcher.parse("gm1", allowed.createCommandSourceStack());
        dispatcher.execute(Commands.mapSource(typed, source -> source.withEntity(moved)));

        helper.assertTrue(moved.gameMode.getGameModeForPlayer() == GameType.CREATIVE, "the player the command runs as changes");
        helper.assertTrue(allowed.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "who typed it does not");
        helper.assertTrue(!dispatcher.getRoot().getChild("gm1").canUse(moved.createCommandSourceStack().withPermission(4)), "gm1 asks what gamemode asks");
        allowed.server.getPlayerList().remove(allowed);
        moved.server.getPlayerList().remove(moved);
        helper.succeed();
    }
}
