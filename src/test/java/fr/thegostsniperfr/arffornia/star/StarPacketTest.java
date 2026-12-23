package fr.thegostsniperfr.arffornia.star;

import fr.thegostsniperfr.arffornia.network.ClientboundStarPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.VarInt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StarPacketTest {
    @Test
    void valuesOutOfRangeAreBoundedWhenDecoded() {
        ByteBuf buf = Unpooled.buffer();
        VarInt.write(buf, -5);
        VarInt.write(buf, 2_000_000_000);
        buf.writeBoolean(true);

        ClientboundStarPacket packet = ClientboundStarPacket.STREAM_CODEC.decode(buf);

        assertEquals(new ClientboundStarPacket(0, StarState.MAX_TEAMS, true), packet);
    }
}
