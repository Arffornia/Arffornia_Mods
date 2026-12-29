package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.shop.RewardClaims;
import fr.thegostsniperfr.arffornia.shop.StashedLoot;
import fr.thegostsniperfr.arffornia.stats.DailyPlaytime;
import net.minecraft.core.UUIDUtil;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public final class ModAttachments {
    public static final long NO_PROGRESSION = -1L;

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Arffornia.MODID);

    /** The player's active progression (solo or team) as last reported by the website. */
    public static final Supplier<AttachmentType<Long>> ACTIVE_PROGRESSION = ATTACHMENT_TYPES.register("active_progression",
            () -> AttachmentType.builder(() -> NO_PROGRESSION).serialize(Codec.LONG).copyOnDeath().build());

    private static final Codec<DailyPlaytime> PLAYTIME_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(LocalDate::parse, LocalDate::toString).fieldOf("day").forGetter(DailyPlaytime::day),
            Codec.LONG.fieldOf("seconds").forGetter(DailyPlaytime::seconds)
    ).apply(instance, DailyPlaytime::new));

    /** The player's playtime on the current UTC day, as last counted (spec 019 Q5). */
    public static final Supplier<AttachmentType<DailyPlaytime>> PLAYTIME = ATTACHMENT_TYPES.register("daily_playtime",
            () -> AttachmentType.builder(() -> DailyPlaytime.NONE).serialize(PLAYTIME_CODEC).copyOnDeath().build());

    /** Epoch millis up to which this session's playtime is counted; the value saved with the player is the end of their last session, read once at login. */
    public static final Supplier<AttachmentType<Long>> PLAYTIME_COUNTED_UNTIL = ATTACHMENT_TYPES.register("playtime_counted_until",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());

    /** Items won and not received yet, saved in the same file as the inventory they go to. */
    public static final Supplier<AttachmentType<StashedLoot>> STASHED_LOOT = ATTACHMENT_TYPES.register("stashed_loot",
            () -> AttachmentType.builder(() -> StashedLoot.NONE).serialize(StashedLoot.SERIALIZER).copyOnDeath().build());

    /** Stage Crate keys received, as {@code StageKeyLedger} names them, saved in the same file as the keys. */
    public static final Supplier<AttachmentType<Set<String>>> STAGE_KEYS_RECEIVED = ATTACHMENT_TYPES.register("stage_keys_received",
            () -> AttachmentType.<Set<String>>builder(() -> Set.of()).serialize(Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf)).copyOnDeath().build());

    /** The last stage this player was told of, saved so that a stage opened while they were away is told once they are back. */
    public static final Supplier<AttachmentType<StageNews.Told>> STAGE_TOLD = ATTACHMENT_TYPES.register("stage_told",
            () -> AttachmentType.builder(() -> StageNews.Told.NOTHING).serialize(StageNews.Told.CODEC).copyOnDeath().build());

    /** Milestone gifts received, by {@code MilestoneGiftLedger} grant id, saved in the same file as the items. */
    public static final Supplier<AttachmentType<Set<UUID>>> MILESTONE_GIFTS_RECEIVED = ATTACHMENT_TYPES.register("milestone_gifts_received",
            () -> AttachmentType.<Set<UUID>>builder(() -> Set.of()).serialize(UUIDUtil.CODEC.listOf().xmap(Set::copyOf, List::copyOf)).copyOnDeath().build());

    /** Website rewards being claimed, saved in the same file as the inventory they go to. */
    public static final Supplier<AttachmentType<RewardClaims>> REWARD_CLAIMS = ATTACHMENT_TYPES.register("reward_claims",
            () -> AttachmentType.builder(() -> RewardClaims.NONE).serialize(RewardClaims.CODEC).copyOnDeath().build());

    /** Spec 024: the player's unlocks, counters and toasted notices, a copy of the website record. */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.achievement.AchievementState>> ACHIEVEMENTS = ATTACHMENT_TYPES.register("achievements",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.achievement.AchievementState.EMPTY)
                    .serialize(fr.thegostsniperfr.arffornia.achievement.AchievementState.CODEC).copyOnDeath().build());

    /** Spec 027: the player's quest counters and finished quests, in the achievements' terms (a quest is one level). */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.achievement.AchievementState>> QUESTS = ATTACHMENT_TYPES.register("quests",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.achievement.AchievementState.EMPTY)
                    .serialize(fr.thegostsniperfr.arffornia.achievement.AchievementState.CODEC).copyOnDeath().build());

    /** Spec 027: the player's path and levels, a copy of the website's. */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.paths.PathState>> PATHS = ATTACHMENT_TYPES.register("paths",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.paths.PathState.EMPTY)
                    .serialize(fr.thegostsniperfr.arffornia.paths.PathState.CODEC).copyOnDeath().build());

    /** Spec 027: the hat and the pet worn, as the website last said; saved so that they show from the join on. */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.cosmetic.Outfit>> OUTFIT = ATTACHMENT_TYPES.register("outfit",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.cosmetic.Outfit.NONE)
                    .serialize(fr.thegostsniperfr.arffornia.cosmetic.Outfit.CODEC).copyOnDeath().build());

    /** Spec 023: the player's tutorials, tips and welcome choice. */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.tutorial.TutorialState>> TUTORIALS = ATTACHMENT_TYPES.register("tutorials",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.tutorial.TutorialState.EMPTY)
                    .serialize(fr.thegostsniperfr.arffornia.tutorial.TutorialState.CODEC).copyOnDeath().build());

    /** The station hub: first-join kit, the no-build notice, the first time the player left the station. */
    public static final Supplier<AttachmentType<fr.thegostsniperfr.arffornia.station.StationState>> STATION = ATTACHMENT_TYPES.register("station",
            () -> AttachmentType.builder(() -> fr.thegostsniperfr.arffornia.station.StationState.EMPTY)
                    .serialize(fr.thegostsniperfr.arffornia.station.StationState.CODEC).copyOnDeath().build());

    private ModAttachments() {
    }

    public static void register(IEventBus eventBus) {
        ATTACHMENT_TYPES.register(eventBus);
    }
}
