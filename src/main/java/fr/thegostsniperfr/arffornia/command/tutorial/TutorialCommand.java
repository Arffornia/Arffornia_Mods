package fr.thegostsniperfr.arffornia.command.tutorial;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import fr.thegostsniperfr.arffornia.tutorial.TutorialBot;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialProgress;
import fr.thegostsniperfr.arffornia.tutorial.TutorialRegistry;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSpace;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.tutorial.gate.TutorialGateBlockEntity;
import fr.thegostsniperfr.arffornia.util.Permissions;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** {@code /tutorial} (spec 023 Commands and permissions). */
public final class TutorialCommand {
    static final ResourceLocation DEFAULT = PlotAllocator.WARM_TUTORIAL;
    private static final long INVITE_MILLIS = 60_000;

    /** Pending invites: friend to (owner, expiry). Server thread only. */
    private static final Map<UUID, Map.Entry<UUID, Long>> INVITES = new HashMap<>();

    private TutorialCommand() {
    }

    private static boolean allowed(CommandSourceStack source, PermissionNode<Boolean> node) {
        ServerPlayer player = source.getPlayer();
        return player == null ? source.hasPermission(2) : PermissionAPI.getPermission(player, node);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("tutorial")
                .requires(source -> allowed(source, Permissions.TUTORIAL_PLAY))
                .executes(ctx -> menu(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("begin")
                        .executes(ctx -> begin(ctx.getSource().getPlayerOrException(), DEFAULT, "command"))
                        .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                .executes(ctx -> begin(ctx.getSource().getPlayerOrException(), id(ctx), "command"))))
                .then(Commands.literal("leave").executes(ctx -> leave(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("skip").executes(ctx -> skip(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("invite").requires(source -> allowed(source, Permissions.TUTORIAL_INVITE))
                        .then(Commands.argument("player", EntityArgument.player()).executes(TutorialCommand::invite)))
                .then(Commands.literal("join")
                        .then(Commands.argument("player", EntityArgument.player()).executes(TutorialCommand::join)))
                .then(Commands.literal("tips")
                        .then(Commands.argument("category", StringArgumentType.word()).suggests(TutorialCommand::suggestCategories)
                                .then(Commands.literal("on").executes(ctx -> tips(ctx, true)))
                                .then(Commands.literal("off").executes(ctx -> tips(ctx, false)))))
                .then(Commands.literal("queue")
                        .then(Commands.literal("go").executes(ctx -> queueGo(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("later").executes(ctx -> queueLater(ctx.getSource().getPlayerOrException()))))
                .then(admin())
                .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                        .executes(ctx -> begin(ctx.getSource().getPlayerOrException(), id(ctx), "command")));
        dispatcher.register(root);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin() {
        return Commands.literal("admin")
                .requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN) || allowed(source, Permissions.TUTORIAL_AUTHOR))
                .then(Commands.literal("start").requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN))
                        .then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                        .executes(TutorialCommand::adminStart))))
                .then(Commands.literal("reset").requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> adminReset(ctx, null, false))
                                .then(Commands.literal("--rewards").executes(ctx -> adminReset(ctx, null, true)))
                                .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                        .executes(ctx -> adminReset(ctx, id(ctx), false))
                                        .then(Commands.literal("--rewards").executes(ctx -> adminReset(ctx, id(ctx), true))))))
                .then(Commands.literal("status").requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN))
                        .then(Commands.argument("player", EntityArgument.player()).executes(TutorialCommand::adminStatus)))
                .then(Commands.literal("plots").requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN))
                        .executes(TutorialCommand::adminPlots)
                        .then(Commands.literal("free").then(Commands.argument("index", IntegerArgumentType.integer(0))
                                .executes(TutorialCommand::adminFree))))
                .then(Commands.literal("gate").requires(source -> allowed(source, Permissions.TUTORIAL_ADMIN))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                        .executes(TutorialCommand::adminGate))))
                .then(Commands.literal("goto").requires(source -> allowed(source, Permissions.TUTORIAL_AUTHOR))
                        .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                .then(Commands.argument("step", StringArgumentType.word()).suggests(TutorialCommand::suggestSteps)
                                        .executes(TutorialCommand::adminGoto))))
                .then(Commands.literal("template").requires(source -> allowed(source, Permissions.TUTORIAL_AUTHOR))
                        .then(Commands.literal("save").then(Commands.argument("id", ResourceLocationArgument.id())
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(TutorialCommand::adminTemplateSave))))))
                .then(Commands.literal("test").requires(source -> allowed(source, Permissions.TUTORIAL_AUTHOR))
                        .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(TutorialCommand::suggestTutorials)
                                .executes(TutorialCommand::adminTest)));
    }

    // ------------------------------------------------------------------ arguments

    /** {@code new_player} means {@code arffornia:new_player}: players type ids without the namespace. */
    static ResourceLocation id(CommandContext<CommandSourceStack> ctx) {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "id");
        if ("minecraft".equals(id.getNamespace()) && TutorialRegistry.get(id).isEmpty()) {
            return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, id.getPath());
        }
        return id;
    }

    private static CompletableFuture<Suggestions> suggestTutorials(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggestResource(TutorialRegistry.all().stream()
                .filter(def -> def.space().type() != TutorialSpace.Type.TIPS).map(TutorialDef::id), builder);
    }

    private static CompletableFuture<Suggestions> suggestCategories(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(TutorialRegistry.all().stream().filter(def -> def.space().type() == TutorialSpace.Type.TIPS)
                .flatMap(def -> def.steps().stream()).map(step -> step.category()).distinct(), builder);
    }

    private static CompletableFuture<Suggestions> suggestSteps(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(TutorialRegistry.get(id(ctx)).stream().flatMap(def -> def.steps().stream()).map(step -> step.id()), builder);
    }

    private static MutableComponent title(TutorialDef def, ServerPlayer player) {
        return def.title().render(player.clientInformation().language()).copy();
    }

    private static MutableComponent button(String key, String command) {
        return ServerLang.translatable(key).withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    // ------------------------------------------------------------------ player commands

    /** The menu is drawn by the client UI when one is installed; otherwise a chat list with the same buttons. */
    static int menu(ServerPlayer player) {
        for (TutorialHooks hooks : Tutorials.hooks()) {
            if (hooks.openMenu(player)) {
                return 1;
            }
        }
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.menu.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        for (TutorialDef def : TutorialRegistry.all()) {
            if (def.space().type() == TutorialSpace.Type.TIPS) {
                continue;
            }
            TutorialProgress progress = state.progress(def.key());
            String action = switch (progress.status()) {
                case PAUSED, IN_PROGRESS -> "resume";
                case COMPLETED -> "replay";
                default -> "start";
            };
            MutableComponent line = ServerLang.translatable("chat.arffornia.tutorial.menu.line", title(def, player), (int) Math.ceil(def.minutes()),
                    ServerLang.translatable("chat.arffornia.tutorial.status." + progress.status().getSerializedName()));
            if (progress.status() == TutorialStatus.COMPLETED && progress.version() < def.version()) {
                line.append(" ").append(ServerLang.translatable("chat.arffornia.tutorial.menu.new").withStyle(ChatFormatting.YELLOW));
            }
            line.append(" ").append(button("chat.arffornia.tutorial.menu." + action, "/tutorial begin " + def.id()));
            player.sendSystemMessage(line.withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    /** Starts a tutorial and says what happened, for the command, the gate and admin starts. */
    public static int begin(ServerPlayer player, ResourceLocation id, String entry) {
        Tutorials.Begin begin = Tutorials.begin(player, id, entry);
        Optional<TutorialDef> def = TutorialRegistry.get(id);
        Component name = def.map(d -> (Component) title(d, player)).orElse(ServerLang.translatable("chat.arffornia.tutorial.unknown_name", id.toString()));
        MutableComponent message = switch (begin.outcome()) {
            case STARTED -> ServerLang.translatable("chat.arffornia.tutorial.started", name).withStyle(ChatFormatting.GREEN);
            case RESUMED -> ServerLang.translatable("chat.arffornia.tutorial.resumed", name).withStyle(ChatFormatting.GREEN);
            case QUEUED -> "0".equals(begin.detail()) || "1".equals(begin.detail())
                    ? ServerLang.translatable("chat.arffornia.tutorial.preparing").withStyle(ChatFormatting.AQUA)
                    : ServerLang.translatable("chat.arffornia.tutorial.queued", begin.detail()).withStyle(ChatFormatting.YELLOW);
            case ALREADY_IN -> ServerLang.translatable("chat.arffornia.tutorial.already_in", name).withStyle(ChatFormatting.YELLOW);
            case UNKNOWN, TIPS -> ServerLang.translatable("chat.arffornia.tutorial.unknown", id.toString()).withStyle(ChatFormatting.RED);
            case NOT_ALLOWED -> ServerLang.translatable("chat.arffornia.tutorial.not_allowed", name).withStyle(ChatFormatting.RED);
            case NO_SPACE -> ServerLang.translatable("chat.arffornia.tutorial.no_space").withStyle(ChatFormatting.RED);
        };
        player.sendSystemMessage(message);
        return begin.outcome() == Tutorials.Outcome.STARTED || begin.outcome() == Tutorials.Outcome.RESUMED || begin.outcome() == Tutorials.Outcome.QUEUED ? 1 : 0;
    }

    private static int leave(ServerPlayer player) {
        if (Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE)) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.left").withStyle(ChatFormatting.GRAY));
            return 1;
        }
        if (PlotAllocator.current().map(plots -> plots.leaveQueue(player.getUUID())).orElse(false)) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.queue_left").withStyle(ChatFormatting.GRAY));
            return 1;
        }
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.not_in").withStyle(ChatFormatting.RED));
        return 0;
    }

    private static int skip(ServerPlayer player) {
        if (Tutorials.skipStep(player)) {
            return 1;
        }
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.not_in").withStyle(ChatFormatting.RED));
        return 0;
    }

    private static int invite(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer owner = ctx.getSource().getPlayerOrException();
        ServerPlayer friend = EntityArgument.getPlayer(ctx, "player");
        Optional<TutorialSession> session = Tutorials.sessionOf(owner.getUUID()).filter(s -> s.def().space().isInstanced());
        if (session.isEmpty() || friend == owner) {
            owner.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.no_plot").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (session.get().partySize() >= session.get().def().space().partyMax()) {
            owner.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.full").withStyle(ChatFormatting.RED));
            return 0;
        }
        INVITES.put(friend.getUUID(), Map.entry(owner.getUUID(), System.currentTimeMillis() + INVITE_MILLIS));
        friend.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.received", owner.getName(), title(session.get().def(), friend))
                .append(" ").append(button("chat.arffornia.tutorial.invite.join", "/tutorial join " + owner.getGameProfile().getName())));
        owner.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.sent", friend.getName()).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer friend = ctx.getSource().getPlayerOrException();
        ServerPlayer owner = EntityArgument.getPlayer(ctx, "player");
        Map.Entry<UUID, Long> invite = INVITES.get(friend.getUUID());
        Optional<TutorialSession> session = Tutorials.sessionOf(owner.getUUID());
        if (invite == null || !invite.getKey().equals(owner.getUUID()) || invite.getValue() < System.currentTimeMillis() || session.isEmpty()) {
            friend.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.expired").withStyle(ChatFormatting.RED));
            return 0;
        }
        INVITES.remove(friend.getUUID());
        PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(friend.getUUID()));
        if (!Tutorials.join(friend, session.get())) {
            friend.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.invite.full").withStyle(ChatFormatting.RED));
            return 0;
        }
        return 1;
    }

    private static int tips(CommandContext<CommandSourceStack> ctx, boolean on) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String category = StringArgumentType.getString(ctx, "category");
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withCategory(category, on));
        player.sendSystemMessage(ServerLang.translatable(on ? "chat.arffornia.tutorial.tips.on" : "chat.arffornia.tutorial.tips.off", category)
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int queueGo(ServerPlayer player) {
        if (PlotAllocator.current().map(plots -> plots.accept(player)).orElse(false)) {
            return 1;
        }
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.room_gone").withStyle(ChatFormatting.RED));
        return 0;
    }

    private static int queueLater(ServerPlayer player) {
        PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(player.getUUID()));
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.queue_left").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    // ------------------------------------------------------------------ admin

    private static int adminStart(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(ctx, "players");
        ResourceLocation id = id(ctx);
        int started = 0;
        for (ServerPlayer player : players) {
            started += begin(player, id, "admin");
        }
        int count = started;
        ctx.getSource().sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.started", count, players.size(), id.toString()), true);
        return started;
    }

    private static int adminReset(CommandContext<CommandSourceStack> ctx, ResourceLocation id, boolean clearRewards) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Tutorials.sessionOf(player.getUUID()).filter(s -> id == null || s.def().id().equals(id))
                .ifPresent(s -> Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE));
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).reset(id == null ? null : id.toString(), clearRewards));
        ctx.getSource().sendSuccess(() -> ServerLang.translatable(clearRewards ? "command.arffornia.tutorial.admin.reset_rewards" : "command.arffornia.tutorial.admin.reset",
                player.getName(), id == null ? "*" : id.toString()), true);
        return 1;
    }

    private static int adminStatus(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        CommandSourceStack source = ctx.getSource();
        source.sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.status", player.getName(),
                state.savedInventory().map(s -> s.itemStacks()).orElse(0), state.tipsSeen().size(),
                Tutorials.sessionOf(player.getUUID()).map(s -> s.def().id() + " / " + s.step().id()).orElse("-")), false);
        state.tutorials().forEach((id, progress) -> source.sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.status_line",
                id, progress.status().getSerializedName(), progress.step(), progress.version(), progress.attempts(), String.valueOf(progress.rewarded())), false));
        return 1;
    }

    private static int adminPlots(CommandContext<CommandSourceStack> ctx) {
        Optional<PlotAllocator> allocator = PlotAllocator.current();
        if (allocator.isEmpty()) {
            return 0;
        }
        CommandSourceStack source = ctx.getSource();
        source.sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.plots", allocator.get().plots().size(), allocator.get().queueLength()), false);
        for (PlotAllocator.Plot plot : allocator.get().plots()) {
            String session = plot.session() == null ? "-" : plot.session().def().id() + " x" + plot.session().partySize();
            source.sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.plot_line", plot.index(), plot.state().name().toLowerCase(java.util.Locale.ROOT),
                    plot.origin().toShortString(), String.valueOf(plot.template()), session), false);
        }
        return 1;
    }

    private static int adminFree(CommandContext<CommandSourceStack> ctx) {
        int index = IntegerArgumentType.getInteger(ctx, "index");
        boolean freed = PlotAllocator.current().map(plots -> plots.free(index)).orElse(false);
        ctx.getSource().sendSuccess(() -> ServerLang.translatable(freed ? "command.arffornia.tutorial.admin.freed" : "command.arffornia.tutorial.admin.no_plot", index), true);
        return freed ? 1 : 0;
    }

    private static int adminGate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ResourceLocation id = id(ctx);
        if (!(ctx.getSource().getLevel().getBlockEntity(pos) instanceof TutorialGateBlockEntity gate)) {
            ctx.getSource().sendFailure(ServerLang.translatable("command.arffornia.tutorial.admin.not_a_gate", pos.toShortString()));
            return 0;
        }
        gate.bind(id);
        ctx.getSource().sendSuccess(() -> ServerLang.translatable("command.arffornia.tutorial.admin.gate", pos.toShortString(), id.toString()), true);
        return 1;
    }

    private static int adminGoto(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ResourceLocation id = id(ctx);
        String step = StringArgumentType.getString(ctx, "step");
        if (Tutorials.sessionOf(player.getUUID()).filter(s -> s.def().id().equals(id)).isEmpty()) {
            begin(player, id, "admin");
        }
        boolean moved = Tutorials.goTo(player, step);
        ctx.getSource().sendSuccess(() -> ServerLang.translatable(moved ? "command.arffornia.tutorial.admin.goto" : "command.arffornia.tutorial.admin.goto_failed",
                id.toString(), step), false);
        return moved ? 1 : 0;
    }

    private static int adminTemplateSave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos from = BlockPosArgument.getLoadedBlockPos(ctx, "from");
        BlockPos to = BlockPosArgument.getLoadedBlockPos(ctx, "to");
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "id");
        BlockPos min = new BlockPos(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()));
        net.minecraft.core.Vec3i size = new net.minecraft.core.Vec3i(Math.abs(from.getX() - to.getX()) + 1, Math.abs(from.getY() - to.getY()) + 1,
                Math.abs(from.getZ() - to.getZ()) + 1);
        if (size.getX() > PlotAllocator.MAX_SIZE.getX() || size.getY() > PlotAllocator.MAX_SIZE.getY() || size.getZ() > PlotAllocator.MAX_SIZE.getZ()) {
            ctx.getSource().sendFailure(ServerLang.translatable("command.arffornia.tutorial.admin.template_too_big", size.toShortString(),
                    PlotAllocator.MAX_SIZE.toShortString()));
            return 0;
        }
        StructureTemplate template = ctx.getSource().getServer().getStructureManager().getOrCreate(id);
        template.fillFromWorld(ctx.getSource().getLevel(), min, size, true, null);
        boolean saved = ctx.getSource().getServer().getStructureManager().save(id);
        ctx.getSource().sendSuccess(() -> ServerLang.translatable(saved ? "command.arffornia.tutorial.admin.template_saved" : "command.arffornia.tutorial.admin.template_failed",
                id.toString(), size.toShortString()), true);
        return saved ? 1 : 0;
    }

    /** Plays the tutorial with its solution bot as the author, who watches it and gets their inventory back after. */
    private static int adminTest(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer author = ctx.getSource().getPlayerOrException();
        ResourceLocation id = id(ctx);
        Tutorials.sessionOf(author.getUUID()).ifPresent(s -> Tutorials.leave(author, TutorialHooks.LeaveReason.LEAVE));
        TutorialBot.start(author, id, result -> author.sendSystemMessage(result.passed()
                ? ServerLang.translatable("command.arffornia.tutorial.admin.test_passed", id.toString()).withStyle(ChatFormatting.GREEN)
                : ServerLang.translatable("command.arffornia.tutorial.admin.test_failed", id.toString(), result.step(), result.reason()).withStyle(ChatFormatting.RED)));
        return 1;
    }

    /** Forgets the invites of a player who left the server. */
    public static void forget(UUID player) {
        INVITES.remove(player);
    }
}
