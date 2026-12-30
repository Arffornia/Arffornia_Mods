package fr.thegostsniperfr.arffornia.shop;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.crate.CrateDefinitions;
import fr.thegostsniperfr.arffornia.item.CrateKeyItem;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Maps each reward type to a fixed server-side action. Must run on the server thread. */
public final class RewardDelivery {
    private static final Set<Item> OPERATOR_ITEMS = Set.of(Items.BARRIER, Items.LIGHT, Items.DEBUG_STICK, Items.STRUCTURE_VOID,
            Items.SPAWNER, Items.TRIAL_SPAWNER, Items.VAULT, Items.KNOWLEDGE_BOOK, Items.BEDROCK, Items.END_PORTAL_FRAME, Items.REINFORCED_DEEPSLATE);

    private final MinecraftServer server;
    private final PermissionGrants permissions;

    public RewardDelivery(MinecraftServer server) {
        this(server, PermissionGrants.installed());
    }

    public RewardDelivery(MinecraftServer server, PermissionGrants permissions) {
        this.server = server;
        this.permissions = permissions;
    }

    /** @return why this server cannot deliver the entry, or {@code null} when it can. */
    @Nullable
    public String whyUndeliverable(RewardEntry entry) {
        return switch (entry) {
            case RewardEntry.Item item -> {
                Optional<Item> resolved = resolveItem(item.item());
                if (resolved.isEmpty()) yield "unknown item " + item.item();
                yield isOperatorItem(resolved.get()) ? "operator item " + item.item() + " cannot be a reward" : null;
            }
            case RewardEntry.LuckyBox box -> lootTable(box.box()) != LootTable.EMPTY ? null : "unknown lucky box " + box.box();
            case RewardEntry.Key key -> {
                ResourceLocation crate = ResourceLocation.tryParse(key.crate());
                yield crate != null && CrateDefinitions.server(crate) != null ? null : "unknown crate " + key.crate();
            }
            case RewardEntry.Permission permission -> {
                if (!permissions.isAvailable()) yield "LuckPerms is not installed";
                yield ShopConfig.ALLOWED_PERMISSION_PREFIXES.get().stream().anyMatch(prefix -> RewardEntry.isNodeUnder(permission.node(), prefix))
                        ? null : "permission " + permission.node() + " is not in rewards.allowedPermissionPrefixes";
            }
            case RewardEntry.Rank rank -> {
                if (!permissions.isAvailable()) yield "LuckPerms is not installed";
                if (!ShopConfig.ALLOWED_RANK_GROUPS.get().contains(rank.group())) yield "group " + rank.group() + " is not in rewards.allowedRankGroups";
                yield permissions.groupExists(rank.group()) ? null : "LuckPerms group " + rank.group() + " does not exist";
            }
            case RewardEntry.AppliedByWebsite ignored -> null;
            case RewardEntry.Unsupported unsupported -> "unsupported entry " + unsupported.type() + ": " + unsupported.reason();
        };
    }

    /** @return why this reward must wait on the website, empty when it can be claimed and given */
    public List<String> blockers(PendingReward reward) {
        if (reward.contents().isEmpty()) {
            return List.of("no contents");
        }
        List<String> absent = absentKitItems(reward);
        return reward.contents().stream()
                .filter(entry -> !(entry instanceof RewardEntry.Item item && absent.contains(item.item())))
                .map(this::whyUndeliverable).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * Items absent from this pack that a kit is given without (spec 027), as the website writes one kit for every pack.
     * None for any other reward, which is given whole or waits, nor when the kit would give nothing at all here.
     */
    private List<String> absentKitItems(PendingReward reward) {
        boolean givesSomething = reward.contents().stream()
                .anyMatch(entry -> !(entry instanceof RewardEntry.AppliedByWebsite) && whyUndeliverable(entry) == null);
        if (!reward.isEarnedKit() || !givesSomething) {
            return List.of();
        }
        return reward.contents().stream()
                .filter(entry -> entry instanceof RewardEntry.Item item && resolveItem(item.item()).isEmpty())
                .map(entry -> ((RewardEntry.Item) entry).item()).distinct().toList();
    }

    /** What a reward gives, worked out before it is claimed: item stacks (lucky boxes already rolled) and other actions. */
    public record Prepared(List<ItemStack> stacks, List<RewardEntry> actions) {
    }

    /**
     * Rolls lucky boxes and builds the stacks of a deliverable reward. Rolling first lets the caller check the room. The
     * same reward always rolls the same items, so refusing it with a full inventory does not give another try.
     */
    public Prepared prepare(ServerPlayer player, PendingReward reward) {
        RandomSource random = RandomSource.create(HashCommon.mix(player.server.overworld().getSeed() ^ HashCommon.mix(reward.id()))
                ^ player.getUUID().getLeastSignificantBits() ^ reward.source().hashCode());
        List<ItemStack> stacks = new ArrayList<>();
        List<RewardEntry> actions = new ArrayList<>();
        for (RewardEntry entry : reward.contents()) {
            switch (entry) {
                case RewardEntry.Item item -> resolveItem(item.item()).ifPresent(i -> stacks.addAll(split(new ItemStack(i), item.count())));
                case RewardEntry.LuckyBox box -> stacks.addAll(rollLuckyBox(player, box, reward.id(), random));
                case RewardEntry.Key key -> {
                    ResourceLocation crate = ResourceLocation.tryParse(key.crate());
                    if (crate != null) {
                        stacks.addAll(CrateKeyItem.stacks(crate, player, key.count()));
                    }
                }
                case RewardEntry.Permission permission -> actions.add(permission);
                case RewardEntry.Rank rank -> actions.add(rank);
                case RewardEntry.AppliedByWebsite ignored -> {
                }
                case RewardEntry.Unsupported unsupported -> actions.add(unsupported);
            }
        }
        return new Prepared(List.copyOf(stacks), List.copyOf(actions));
    }

    public void deliver(ServerPlayer player, PendingReward reward) {
        deliver(player, reward, prepare(player, reward));
    }

    /**
     * Gives a reward decided on this server, such as a tutorial's; a website reward goes through {@link RewardHandler}.
     * What does not fit, or would be thrown away with a borrowed inventory, goes to the {@link LootStash}, never to the ground.
     */
    public void deliver(ServerPlayer player, PendingReward reward, Prepared prepared) {
        boolean isKept = LootStash.keepsWhatTheyAreGiven(player);
        List<ItemStack> leftovers = isKept ? InventoryRoom.give(player.getInventory(), prepared.stacks()) : prepared.stacks();
        if (!isKept && !leftovers.isEmpty()) {
            LootStash.add(player, leftovers);
            Arffornia.LOGGER.info("Reward {} for {}: {} wait in the stash until their own inventory is back", reward.id(), player.getName().getString(), leftovers);
        } else if (!leftovers.isEmpty()) {
            LootStash.add(player, leftovers);
            Arffornia.LOGGER.warn("Reward {} for {}: {} did not fit and wait in the stash", reward.id(), player.getName().getString(), leftovers);
            player.sendSystemMessage(Component.translatable("chat.arffornia.rewards.stashed", InventoryRoom.slotsFor(leftovers),
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.YELLOW));
        }
        grantPermissions(player.getUUID(), prepared).thenRunAsync(() -> tellGranted(player, reward, prepared), server).exceptionally(error -> {
            Arffornia.LOGGER.error("Reward {} for {}: a rank or permission was not granted", reward.id(), player.getUUID(), error);
            return null;
        });
        logDelivered(player, reward, prepared);
    }

    /** Grants the ranks and permissions of a reward; completes once they are stored, exceptionally if one is not. */
    public CompletableFuture<Void> grantPermissions(UUID player, Prepared prepared) {
        return CompletableFuture.allOf(prepared.actions().stream().map(action -> switch (action) {
            case RewardEntry.Permission permission -> permissions.setPermission(player, permission.node(), permission.value());
            case RewardEntry.Rank rank -> permissions.addGroup(player, rank.group());
            default -> CompletableFuture.failedFuture(new IllegalStateException("not a rank or permission: " + action));
        }).toArray(CompletableFuture[]::new));
    }

    /** Items show in the inventory; a rank or a permission is only seen if the chat names it. */
    void tellGranted(ServerPlayer player, PendingReward reward, Prepared prepared) {
        String label = ShopLabel.resolve(reward.label(), player.clientInformation().language());
        Stream<Component> ranks = prepared.actions().stream().filter(RewardEntry.Rank.class::isInstance).map(RewardEntry.Rank.class::cast)
                .map(rank -> Component.translatable("chat.arffornia.rewards.rank", permissions.groupName(rank.group())));
        Stream<Component> granted = prepared.actions().stream().filter(RewardEntry.Permission.class::isInstance).map(RewardEntry.Permission.class::cast)
                .filter(RewardEntry.Permission::value).map(permission -> label.isEmpty() ? permission.node() : label).distinct()
                .map(name -> Component.translatable("chat.arffornia.rewards.permission", name));
        Stream.concat(ranks, granted).forEach(line -> player.sendSystemMessage(line.copy().withStyle(ChatFormatting.GREEN)));
    }

    public void logDelivered(ServerPlayer player, PendingReward reward, Prepared prepared) {
        List<String> absent = absentKitItems(reward);
        if (!absent.isEmpty()) {
            Arffornia.LOGGER.warn("Reward {} ({}) for {} was given without items absent from this pack: {}", reward.id(), reward.source(),
                    player.getName().getString(), absent);
        }
        Arffornia.LOGGER.info("Delivered reward {} ({}) to {}: {} -> {}", reward.id(), reward.source(), player.getName().getString(),
                reward.contents(), prepared.stacks());
    }

    private static List<ItemStack> split(ItemStack prototype, int count) {
        List<ItemStack> stacks = new ArrayList<>();
        int maxStack = prototype.getMaxStackSize();
        for (int remaining = count; remaining > 0; remaining -= maxStack) {
            stacks.add(prototype.copyWithCount(Math.min(maxStack, remaining)));
        }
        return stacks;
    }

    private List<ItemStack> rollLuckyBox(ServerPlayer player, RewardEntry.LuckyBox box, long rewardId, RandomSource random) {
        LootTable table = lootTable(box.box());
        LootParams params = new LootParams.Builder(player.serverLevel())
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withLuck(player.getLuck())
                .create(LootContextParamSets.GIFT);
        List<ItemStack> all = new ArrayList<>();
        for (int roll = 0; roll < box.count(); roll++) {
            List<ItemStack> loot = table.getRandomItems(params, random);
            Arffornia.LOGGER.info("Reward {}: lucky box {} roll {} for {} gave {}", rewardId, box.box(), roll + 1, player.getName().getString(), loot);
            all.addAll(loot);
        }
        return all;
    }

    private static boolean isOperatorItem(Item item) {
        return item instanceof GameMasterBlockItem || OPERATOR_ITEMS.contains(item);
    }

    private static Optional<Item> resolveItem(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) {
            return Optional.empty();
        }
        return BuiltInRegistries.ITEM.getOptional(location).filter(item -> item != Items.AIR);
    }

    private LootTable lootTable(String boxId) {
        ResourceLocation box = ResourceLocation.tryParse(boxId);
        if (box == null) {
            return LootTable.EMPTY;
        }
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(box.getNamespace(), "lucky_box/" + box.getPath()));
        return server.reloadableRegistries().getLootTable(key);
    }
}
