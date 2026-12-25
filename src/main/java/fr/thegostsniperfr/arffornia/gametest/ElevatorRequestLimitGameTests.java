package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundDeliverModulePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTeamColourPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

/** The four requests of the Space Elevator's screen are limited before they are checked, so a refusal is not logged every time. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ElevatorRequestLimitGameTests {
    private static final String PLATFORM = "platform";
    private static final int REQUESTS = 100;

    private ElevatorRequestLimitGameTests() {
    }

    @GameTest(template = PLATFORM)
    public static void refusedBuildRequestsInARowAreLoggedOnce(GameTestHelper helper) {
        assertLoggedOnce(helper, (player, pos) -> ServerboundBuildElevatorPacket.processOnServer(player, new ServerboundBuildElevatorPacket(pos)));
    }

    @GameTest(template = PLATFORM)
    public static void refusedLaunchRequestsInARowAreLoggedOnce(GameTestHelper helper) {
        assertLoggedOnce(helper, (player, pos) -> ServerboundLaunchElevatorPacket.processOnServer(player, new ServerboundLaunchElevatorPacket(pos)));
    }

    @GameTest(template = PLATFORM)
    public static void refusedDeliveryRequestsInARowAreLoggedOnce(GameTestHelper helper) {
        assertLoggedOnce(helper, (player, pos) -> ServerboundDeliverModulePacket.processOnServer(player, new ServerboundDeliverModulePacket(pos)));
    }

    @GameTest(template = PLATFORM)
    public static void refusedColourRequestsInARowAreLoggedOnce(GameTestHelper helper) {
        assertLoggedOnce(helper, (player, pos) -> ServerboundTeamColourPacket.processOnServer(player, new ServerboundTeamColourPacket(pos, 0)));
    }

    private static void assertLoggedOnce(GameTestHelper helper, BiPredicate<FakePlayer, BlockPos> request) {
        String name = "limit" + GameTestIds.next();
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        RecordingAppender log = new RecordingAppender(name);
        Logger logger = (Logger) LogManager.getLogger(Arffornia.LOGGER.getName());
        log.start();
        logger.addAppender(log);

        int accepted = 0;
        try {
            for (int i = 0; i < REQUESTS; i++) {
                accepted += request.test(player, pos) ? 1 : 0;
            }
        } finally {
            logger.removeAppender(log);
            log.stop();
        }

        helper.assertTrue(accepted == 0, "no request is accepted without the menu open, got " + accepted);
        helper.assertTrue(log.lines.size() == 1, REQUESTS + " refused requests should write one line, got " + log.lines.size());
        helper.succeed();
    }

    private static final class RecordingAppender extends AbstractAppender {
        private final String playerName;
        private final List<String> lines = new ArrayList<>();

        private RecordingAppender(String playerName) {
            super(playerName, null, null, true, Property.EMPTY_ARRAY);
            this.playerName = playerName;
        }

        @Override
        public void append(LogEvent event) {
            String line = event.getMessage().getFormattedMessage();
            if (line.contains(this.playerName)) {
                this.lines.add(line);
            }
        }
    }
}
