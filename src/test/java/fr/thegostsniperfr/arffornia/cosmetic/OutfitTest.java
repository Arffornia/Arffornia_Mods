package fr.thegostsniperfr.arffornia.cosmetic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.network.ClientboundOutfitPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutfitTest {
    private static final Outfit BOTH = Outfit.NONE.with(Outfit.HARD_HAT).with(Outfit.ROBOT_FOX);

    private static Optional<Outfit> parse(String json) {
        return Outfit.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    static List<ResourceLocation> modelled() {
        return Outfit.MODELLED;
    }

    @Test
    void readsTheHatAndThePetFromTheWebsite() {
        assertEquals(Optional.of(BOTH), parse("""
                {"owned":[{"key":"arffornia:hat\\/hard_hat","source":"shop","granted_at":"2026-12-29T16:19:30+00:00"}],
                 "equipped":{"hat":"arffornia:hat\\/hard_hat","pet":"arffornia:pet\\/robot_fox","title":"arffornia:title\\/scout"}}"""));
    }

    @Test
    void anEmptyLoadoutIsAnAnswer() {
        assertEquals(Optional.of(Outfit.NONE), parse("{\"equipped\": {}}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"message\": \"not found\"}", "{\"equipped\": null}", "{\"equipped\": []}"})
    void anAnswerWithoutALoadoutIsNoAnswer(String json) {
        assertEquals(Optional.empty(), parse(json));
        assertEquals(Optional.empty(), Outfit.parse((JsonObject) null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"arffornia:hat/satellite_ring\"", "\"arffornia:pet/robot_fox\"", "\"arffornia:back/cape\"", "\"Not A Key\"", "\"\"", "null", "7", "{}"})
    void aHatWithoutAModelOrOfAnotherSlotIsLeftOut(String hat) {
        assertEquals(Optional.of(Outfit.NONE), parse("{\"equipped\": {\"hat\": " + hat + "}}"));
    }

    @Test
    void crossesTheNetworkUnchanged() {
        ClientboundOutfitPacket packet = new ClientboundOutfitPacket(UUID.randomUUID(), BOTH);
        ByteBuf buffer = Unpooled.buffer();

        ClientboundOutfitPacket.STREAM_CODEC.encode(buffer, packet);

        assertEquals(packet, ClientboundOutfitPacket.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @ParameterizedTest
    @MethodSource("modelled")
    void everyModelledCosmeticShipsItsModelItsTextureAndItsAnimations(ResourceLocation key) throws IOException {
        String name = key.getPath().substring(key.getPath().indexOf('/') + 1);

        String animations = read("animations/cosmetic/" + key.getPath() + ".animation.json");

        assertTrue(animations.contains("\"animation." + name + ".idle\""), "idle");
        assertTrue(Outfit.slotOf(key).equals(Outfit.HAT) || animations.contains("\"animation." + name + ".walk\""), "a pet walks");
        read("geo/cosmetic/" + key.getPath() + ".geo.json");
        read("textures/cosmetic/" + key.getPath() + ".png");
    }

    private static String read(String asset) throws IOException {
        try (InputStream in = OutfitTest.class.getResourceAsStream("/assets/arffornia/" + asset)) {
            assertNotNull(in, asset);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
