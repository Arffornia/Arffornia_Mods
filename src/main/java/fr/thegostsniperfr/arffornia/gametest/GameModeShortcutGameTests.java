package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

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
    public static void aPlayerWithoutRightsCannotSwitch(GameTestHelper helper) {
        ServerPlayer player = TutorialCommandGameTests.player(helper);

        helper.assertTrue(!run(player.createCommandSourceStack(), "gm1"), "gm1 is refused");

        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "the mode does not change");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }
}
