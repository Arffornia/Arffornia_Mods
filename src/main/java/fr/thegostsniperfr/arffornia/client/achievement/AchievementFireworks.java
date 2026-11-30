package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementFireworkPacket;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.component.FireworkExplosion;

import java.util.List;

/** The achievement firework: client particles only, in the tier's colours (copper, white, gold, cyan). */
public final class AchievementFireworks {
    private AchievementFireworks() {
    }

    public static void burst(ClientboundAchievementFireworkPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Tier tier = Tier.of(packet.tier());
        IntList colours = new IntArrayList(tier.fireworkColours());
        FireworkExplosion.Shape shape = switch (tier) {
            case DIAMOND -> FireworkExplosion.Shape.STAR;
            case GOLD -> FireworkExplosion.Shape.LARGE_BALL;
            default -> FireworkExplosion.Shape.SMALL_BALL;
        };
        FireworkExplosion explosion = new FireworkExplosion(shape, colours, IntList.of(0xFFFFFF), tier.isHigh(), tier == Tier.DIAMOND);
        level.createFireworks(packet.x(), packet.y(), packet.z(), 0, 0, 0, List.of(explosion));
    }
}
