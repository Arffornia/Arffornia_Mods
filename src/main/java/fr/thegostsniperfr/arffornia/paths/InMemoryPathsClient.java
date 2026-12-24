package fr.thegostsniperfr.arffornia.paths;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stands for the website in GameTests and dev runs, with its first kits; a second pick is refused, as within 24 h. */
public final class InMemoryPathsClient implements PathsClient {
    private static final Map<String, Offer> OFFERS = Map.of(
            "workshop", new Offer(
                    List.of(new KitItem("arffornia:wrench", 1), new KitItem("create:goggles", 1), new KitItem("create:cogwheel", 8), new KitItem("create:belt_connector", 4)),
                    List.of(Map.of("en", "Tinkerer", "fr", "Bricoleur"), Map.of("en", "Mechanic", "fr", "Mécanicien"))),
            "arcane", new Offer(
                    List.of(new KitItem("ars_nouveau:worn_notebook", 1), new KitItem("minecraft:book", 1), new KitItem("ars_nouveau:blue_archwood_sapling", 2), new KitItem("minecraft:bone_meal", 16)),
                    List.of(Map.of("en", "Apprentice Mage", "fr", "Apprenti mage"), Map.of("en", "Mage", "fr", "Mage"))),
            "grower", new Offer(
                    List.of(new KitItem("farmersdelight:flint_knife", 1), new KitItem("farmersdelight:tomato_seeds", 8), new KitItem("minecraft:beetroot_seeds", 8), new KitItem("minecraft:bone_meal", 32)),
                    List.of(Map.of("en", "Gardener", "fr", "Jardinier"), Map.of("en", "Grower", "fr", "Cultivateur"))),
            "frontier", new Offer(
                    List.of(new KitItem("minecraft:spyglass", 1), new KitItem("minecraft:map", 1), new KitItem("minecraft:oak_chest_boat", 1), new KitItem("minecraft:torch", 32)),
                    List.of(Map.of("en", "Scout", "fr", "Éclaireur"), Map.of("en", "Explorer", "fr", "Explorateur"))));

    private static final int[] LEVELS = {0, 200, 600, 1400, 3000};
    private static final int TOUR_XP = 100;

    /** A player as the website keeps them; {@code counted} holds the quests and the tour that gave points. */
    private static final class Account {
        private String active;
        private final Map<String, Integer> xp = new HashMap<>();
        private final Set<String> counted = new HashSet<>();
        private int banked;
    }

    /** What the website answers next to a report, in place of its normal answer. */
    public enum Trouble { DOWN, ANSWER_LOST }

    private final Map<UUID, Account> accounts = new ConcurrentHashMap<>();
    private final Map<UUID, Trouble> troubles = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> reports = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Void>> lateChoices = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Void>> lateMeetings = new ConcurrentHashMap<>();
    private final Set<String> retired = ConcurrentHashMap.newKeySet();

    /** The website no longer answers for this player. */
    public void goDownFor(UUID player) {
        troubles.put(player, Trouble.DOWN);
    }

    /** The website records what this player did, but its answers never arrive. */
    public void loseAnswersFor(UUID player) {
        troubles.put(player, Trouble.ANSWER_LOST);
    }

    public void answerAgainFor(UUID player) {
        troubles.remove(player);
    }

    /** The answer to this player's next choice comes when the returned future completes. */
    public CompletableFuture<Void> delayChoiceOf(UUID player) {
        CompletableFuture<Void> answer = new CompletableFuture<>();
        lateChoices.put(player, answer);
        return answer;
    }

    /** What the website reads now for this player's next meeting arrives when the returned future completes. */
    public CompletableFuture<Void> delayMeetingOf(UUID player) {
        CompletableFuture<Void> answer = new CompletableFuture<>();
        lateMeetings.put(player, answer);
        return answer;
    }

    public void retire(String quest) {
        retired.add(quest);
    }

    /** As the website after its 24 hours: the player may pick again. */
    public void switchTo(UUID player, String path) {
        account(player).active = path;
        account(player).xp.putIfAbsent(path, 0);
    }

    public int xpOf(UUID player, String path) {
        return account(player).xp.getOrDefault(path, 0);
    }

    /** Every quest reported for this player, repeats included. */
    public List<String> reportsOf(UUID player) {
        return List.copyOf(reports.getOrDefault(player, List.of()));
    }

    private Account account(UUID player) {
        return accounts.computeIfAbsent(player, id -> new Account());
    }

    private PathState state(UUID player) {
        Account account = account(player);
        Map<String, PathState.Standing> standings = new HashMap<>();
        account.xp.forEach((path, xp) -> {
            int level = (int) Arrays.stream(LEVELS).filter(needed -> needed <= xp).count();
            standings.put(path, new PathState.Standing(xp, level, level < LEVELS.length ? LEVELS[level] : 0,
                    OFFERS.get(path).levelNames().get(Math.min(level, 2) - 1)));
        });
        return new PathState(Optional.ofNullable(account.active), 0, Map.copyOf(standings), Set.of());
    }

    @Override
    public CompletableFuture<Meeting> meet(UUID player) {
        Meeting read = troubles.get(player) == Trouble.DOWN ? null : new Meeting(state(player), OFFERS);
        CompletableFuture<Void> late = lateMeetings.remove(player);
        return late == null ? CompletableFuture.completedFuture(read) : late.thenApply(now -> read);
    }

    @Override
    public CompletableFuture<Choice> choose(UUID player, String path) {
        CompletableFuture<Void> late = lateChoices.remove(player);
        return late != null ? late.thenCompose(now -> choose(player, path)) : CompletableFuture.completedFuture(pick(player, path));
    }

    private Choice pick(UUID player, String path) {
        if (troubles.get(player) == Trouble.DOWN) {
            return Choice.FAILED;
        }
        Account account = account(player);
        if (account.active != null && !account.active.equals(path)) {
            return Choice.TOO_SOON;
        }
        account.active = path;
        account.xp.merge(path, account.banked, Integer::sum);
        account.banked = 0;
        return Choice.CHOSEN;
    }

    @Override
    public CompletableFuture<Optional<QuestsAnswer>> quests(@Nullable String since) {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Answer> questDone(UUID player, String path, String quest, String idempotencyKey) {
        reports.computeIfAbsent(player, id -> new CopyOnWriteArrayList<>()).add(quest);
        Account account = account(player);
        if (troubles.get(player) == Trouble.DOWN) {
            return answer(Verdict.RETRY, player);
        }
        if (retired.contains(quest)) {
            return answer(Verdict.UNKNOWN_QUEST, player);
        }
        if (!path.equals(account.active)) {
            return answer(Verdict.NOT_ACTIVE, player);
        }
        if (account.counted.add(quest)) {
            account.xp.merge(path, 50, Integer::sum);
        }
        return answer(Verdict.SETTLED, player);
    }

    @Override
    public CompletableFuture<Answer> tourDone(UUID player) {
        Account account = account(player);
        if (troubles.get(player) == Trouble.DOWN) {
            return answer(Verdict.RETRY, player);
        }
        if (account.counted.add(QuestOutbox.TOUR)) {
            if (account.active == null) {
                account.banked = TOUR_XP;
            } else {
                account.xp.merge(account.active, TOUR_XP, Integer::sum);
            }
        }
        return answer(Verdict.SETTLED, player);
    }

    private CompletableFuture<Answer> answer(Verdict verdict, UUID player) {
        boolean lost = troubles.get(player) == Trouble.ANSWER_LOST;
        return CompletableFuture.completedFuture(lost ? Answer.of(Verdict.RETRY) : verdict == Verdict.SETTLED ? new Answer(verdict, state(player)) : Answer.of(verdict));
    }
}
