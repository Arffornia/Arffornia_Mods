package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** What a player reads when they give their team to a friend, with the real FTB Teams. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TeamTransferGameTests {
    private TeamTransferGameTests() {
    }

    private static List<TranslatableContents> notices(ServerPlayer player) {
        return ClientPackets.vanillaSentTo(player, ClientboundSystemChatPacket.class)
                .map(packet -> packet.content().getContents())
                .filter(TranslatableContents.class::isInstance).map(TranslatableContents.class::cast)
                .filter(contents -> contents.getKey().equals("chat.arffornia.team.given_away")).toList();
    }

    private static long cards(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundTeamNewsPacket.class).filter(card -> card.title().equals(Component.translatable("toast.arffornia.team_given_away.title"))).count();
    }

    private static void giveTeam(CommandSourceStack source, ServerPlayer owner, ServerPlayer friend) throws CommandSyntaxException {
        ((PartyTeam) FTBTeamsAPI.api().getManager().getTeamForPlayer(owner).orElseThrow()).transferOwnership(source, friend.getGameProfile());
    }

    @GameTest(template = "platform")
    public static void givingTheTeamAwayTellsOnlyTheFormerOwnerWhatStaysBehind(GameTestHelper helper) throws CommandSyntaxException {
        ServerPlayer owner = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        ServerPlayer friend = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        StageKeyGameTests.party(owner, friend);

        giveTeam(owner.createCommandSourceStack(), owner, friend);
        List<TranslatableContents> toOwner = notices(owner);
        List<TranslatableContents> toFriend = notices(friend);
        long ownerCards = cards(owner), friendCards = cards(friend);

        StageKeyGameTests.leave(owner);
        StageKeyGameTests.leave(friend);
        helper.assertTrue(toOwner.size() == 1 && toOwner.getFirst().getArgs()[0].equals(friend.getGameProfile().getName()), "one notice naming the new owner, got " + toOwner);
        helper.assertTrue(ownerCards == 1 && friendCards == 0, "one card above the team screen, for the former owner only: " + ownerCards + ", " + friendCards);
        helper.assertTrue(toFriend.isEmpty(), "the new owner reads nothing, got " + toFriend);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void anAdminWhoMovesATeamTheyAreNotInReadsNoNotice(GameTestHelper helper) throws CommandSyntaxException {
        ServerPlayer owner = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        ServerPlayer friend = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        ServerPlayer admin = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        StageKeyGameTests.party(owner, friend);

        giveTeam(admin.createCommandSourceStack(), owner, friend);
        giveTeam(helper.getLevel().getServer().createCommandSourceStack(), friend, owner);
        List<TranslatableContents> toAdmin = notices(admin);
        long adminCards = cards(admin);

        List.of(owner, friend, admin).forEach(StageKeyGameTests::leave);
        helper.assertTrue(toAdmin.isEmpty() && adminCards == 0, "an outsider reads nothing, got " + toAdmin + " and " + adminCards + " card(s)");
        helper.succeed();
    }
}
