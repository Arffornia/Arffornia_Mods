package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.AchievementDef;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.achievement.InMemoryAchievementsClient;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Spec 024 engine on a real server: unlock once, counters, game mode, catalogue updates without a restart. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AchievementGameTests {
    private AchievementGameTests() {
    }

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "achiever"));
        player.setGameMode(GameType.SURVIVAL);
        Achievements.useCatalogue(AchievementCatalogue.bundled());
        return player;
    }

    private static long sentFor(UUID player, String id) {
        return ((InMemoryAchievementsClient) Achievements.client()).received().stream()
                .filter(u -> u.player().equals(player) && u.achievementId().equals(id)).count();
    }

    @GameTest(template = "platform", timeoutTicks = 60)
    public static void aMultiblockFormedUnlocksOnceAndReachesTheOutbox(GameTestHelper helper) {
        FakePlayer player = player(helper);
        TriggerEvent formed = TriggerEvent.of("multiblock_formed", Map.of("multiblock", "arffornia:smelter_controller")).at("0,0,0");

        Achievements.fire(player, formed);
        Achievements.fire(player, formed);

        AchievementState state = player.getData(ModAttachments.ACHIEVEMENTS);
        helper.assertTrue(state.has("arffornia:some_assembly", 1), "some_assembly unlocked");
        helper.assertTrue(!state.has("arffornia:atom_smasher", 1), "atom_smasher needs the particle accelerator");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(sentFor(player.getUUID(), "arffornia:some_assembly") == 1, "sent once, got " + sentFor(player.getUUID(), "arffornia:some_assembly"));
            helper.succeed();
        });
    }

    /** Alone in its batch: goals completed by other tests are told to every player online. */
    @GameTest(template = "platform", batch = "launch_achievement")
    public static void whatADeliveryUnlocksIsACardForEachMateAndNoChat(GameTestHelper helper) {
        long team = GameTestIds.next();
        ServerPlayer earner = StageKeyGameTests.newPlayer(helper, team), mate = StageKeyGameTests.newPlayer(helper, team);
        StageKeyGameTests.party(earner, mate);
        earner.setGameMode(GameType.SURVIVAL);
        Achievements.useCatalogue(AchievementCatalogue.bundled());
        int before = LaunchEffectsGameTests.chat(earner).size() + LaunchEffectsGameTests.chat(mate).size();

        Achievements.fire(earner, TriggerEvent.of("milestone_delivered", Map.of("milestone", "gametest/any", "all", false)));

        int said = LaunchEffectsGameTests.chat(earner).size() + LaunchEffectsGameTests.chat(mate).size() - before;
        long own = ClientPackets.sentTo(earner, ClientboundAchievementToastPacket.class).count(), news = ClientPackets.sentTo(mate, ClientboundTeamNewsPacket.class).count();
        boolean isEarned = earner.getData(ModAttachments.ACHIEVEMENTS).has("arffornia:signed_delivered", 1);
        StageKeyGameTests.leave(mate);
        StageKeyGameTests.leave(earner);
        helper.assertTrue(isEarned, "the first delivery is an achievement");
        helper.assertTrue(own == 1 && news == 1, "a card for the earner and one for the mate, got " + own + " and " + news);
        helper.assertTrue(said == 0, "no line of chat, got " + said);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = "launch_achievement")
    public static void aMateWhoAlreadyHasATeamAchievementStillHearsOfIt(GameTestHelper helper) {
        long team = GameTestIds.next();
        ServerPlayer earner = StageKeyGameTests.newPlayer(helper, team), mate = StageKeyGameTests.newPlayer(helper, team);
        StageKeyGameTests.party(earner, mate);
        earner.setGameMode(GameType.SURVIVAL);
        Achievements.useCatalogue(AchievementCatalogue.bundled());
        mate.setData(ModAttachments.ACHIEVEMENTS, mate.getData(ModAttachments.ACHIEVEMENTS).withUnlock("arffornia:core_business", 1, 0));

        Achievements.fire(earner, TriggerEvent.of("stage_opened", Map.of("stage", 2, "last", false)));

        long news = ClientPackets.sentTo(mate, ClientboundTeamNewsPacket.class).count();
        StageKeyGameTests.leave(mate);
        StageKeyGameTests.leave(earner);
        helper.assertTrue(news == 1, "one card, got " + news);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aPlayTimeStatIsReadWithoutCrashingTheServerTick(GameTestHelper helper) {
        FakePlayer player = player(helper);
        java.util.Optional<Integer> value = Achievements.statValue(player, "minecraft:custom:minecraft.play_time");

        helper.assertTrue(value.isPresent(), "play_time is read, got " + value);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aCounterClimbsItsLevels(GameTestHelper helper) {
        FakePlayer player = player(helper);

        Achievements.fire(player, TriggerEvent.of("machine_output", Map.of("machine", "arffornia:smelter")).withAmount(999));
        helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).levelsOf("arffornia:never_sleeps").isEmpty(), "999 is under the first target");
        Achievements.fire(player, TriggerEvent.of("machine_output", Map.of("machine", "arffornia:smelter")).withAmount(9_001));

        AchievementState state = player.getData(ModAttachments.ACHIEVEMENTS);
        helper.assertTrue(state.levelsOf("arffornia:never_sleeps").equals(java.util.Set.of(1, 2)), "levels I and II, got " + state.levelsOf("arffornia:never_sleeps"));
        helper.assertTrue(state.progressOf("arffornia:never_sleeps") == 10_000, "counter at 10000");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void creativePlayersEarnNothing(GameTestHelper helper) {
        FakePlayer player = player(helper);
        player.setGameMode(GameType.CREATIVE);

        Achievements.fire(player, TriggerEvent.of("team_joined"));

        helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).unlocked().isEmpty(), "nothing unlocked in creative");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aRetiredAchievementStopsAtOnce(GameTestHelper helper) {
        FakePlayer player = player(helper);
        AchievementCatalogue bundled = AchievementCatalogue.bundled();
        List<AchievementDef> retired = bundled.achievements().stream()
                .map(a -> a.id().equals("arffornia:better_together") ? new AchievementDef(a.id(), a.category(), a.source(), "retired", a.name(), a.description(),
                        a.hint(), a.iconItem(), a.visibility(), a.scope(), a.criteria(), a.levels(), a.from(), a.until(), a.showToast(), a.rarity()) : a)
                .toList();
        Achievements.useCatalogue(new AchievementCatalogue(bundled.version() + 1, retired, bundled.points()));

        Achievements.fire(player, TriggerEvent.of("team_joined"));

        helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).unlocked().isEmpty(), "a retired achievement is not earned");
        Achievements.useCatalogue(bundled);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theOutboxRetriesStuckUnlocksAtTheBackAndDropsSettledOnes(GameTestHelper helper) {
        fr.thegostsniperfr.arffornia.achievement.AchievementOutbox outbox = fr.thegostsniperfr.arffornia.achievement.AchievementOutbox.get(helper.getLevel().getServer());
        UUID paused = UUID.randomUUID();
        UUID fine = UUID.randomUUID();
        long now = System.currentTimeMillis();
        outbox.addUnlock(paused, "arffornia:going_up", 1, now, java.util.Optional.empty(), true);
        outbox.addUnlock(fine, "arffornia:going_up", 1, now, java.util.Optional.empty(), true);

        outbox.settle(List.of(
                new fr.thegostsniperfr.arffornia.achievement.AchievementsClient.UnlockResult(paused, "arffornia:going_up", 1, "refused", "paused"),
                new fr.thegostsniperfr.arffornia.achievement.AchievementsClient.UnlockResult(fine, "arffornia:going_up", 1, "recorded", "")), now);

        helper.assertTrue(outbox.pendingKeys(fine).isEmpty(), "a recorded unlock leaves");
        helper.assertTrue(outbox.pendingKeys(paused).contains("arffornia:going_up#1"), "a paused unlock stays");
        outbox.settle(List.of(new fr.thegostsniperfr.arffornia.achievement.AchievementsClient.UnlockResult(paused, "arffornia:going_up", 1, "refused", "paused")),
                now + 15L * 24 * 3600 * 1000);
        helper.assertTrue(outbox.pendingKeys(paused).isEmpty(), "dropped after two weeks");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 60)
    public static void killingTheWitherUnlocksWitherHunter(GameTestHelper helper) {
        FakePlayer player = player(helper);
        WitherBoss wither = helper.spawn(EntityType.WITHER, 1, 2, 1);

        wither.hurt(player.damageSources().playerAttack(player), Float.MAX_VALUE);

        helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).has("arffornia:wither_hunter", 1), "wither_hunter unlocked by the kill");
        wither.discard();
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void discoveredBiomesClimbTheGlobetrotterLevels(GameTestHelper helper) {
        FakePlayer player = player(helper);

        Achievements.fire(player, TriggerEvent.of("biomes_explored", Map.of("value", 25)));

        AchievementState state = player.getData(ModAttachments.ACHIEVEMENTS);
        helper.assertTrue(state.levelsOf("arffornia:globetrotter").equals(java.util.Set.of(1, 2)), "levels I and II, got " + state.levelsOf("arffornia:globetrotter"));
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void onlyTheLastMissingMilestoneUnlocksCompletionist(GameTestHelper helper) {
        FakePlayer player = player(helper);

        Achievements.fire(player, TriggerEvent.of("milestone_delivered", Map.of("milestone", "a", "all", false)));
        helper.assertTrue(!player.getData(ModAttachments.ACHIEVEMENTS).has("arffornia:completionist", 1), "not every milestone yet");
        Achievements.fire(player, TriggerEvent.of("milestone_delivered", Map.of("milestone", "b", "all", true)));

        helper.assertTrue(player.getData(ModAttachments.ACHIEVEMENTS).has("arffornia:completionist", 1), "completionist unlocked");
        helper.succeed();
    }
}
