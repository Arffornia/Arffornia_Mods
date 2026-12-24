package fr.thegostsniperfr.arffornia.client.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LogRedactorTest {
    @ParameterizedTest
    @CsvSource(delimiter = '#', value = {
            "login eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl failed#c2lnbmF0dXJl",
            "token 12|abcdefghijklmnopqrstuvwxyz0123 refused#abcdefghijklmnop",
            "Authorization: Bearer abc.def-123#abc.def-123",
            "args --accessToken 0123456789abcdef0123 --version 1.21.1#0123456789abcdef0123",
            "Authorization: Basic amVhbjpodW50ZXIyMjIy#amVhbjpodW50",
            "args [--username, Steve, --accessToken, abcdef0123456789abcdef0123456789, --version]#abcdef0123456789",
            "{\\\"accessToken\\\":\\\"abcdefghij0123456789\\\"}#abcdefghij0123456789",
            "db password=hunter2, retry#hunter2",
            "no account for jean.dupont@example.com#jean.dupont",
            "Connection refused: /192.168.1.20:25565#192.168.1.20",
            "Connection refused: 2001:db8::8a2e:370:7334 closed#8a2e",
            "Connection refused: 2001:db8:0:1:2:3:4:5 closed#2001",
            "/home/jean/.local/share/arffornia/mods#jean",
            "C:\\Users\\Jean Dupont\\AppData\\Local#Dupont",
            "cannot read C:\\Users\\Jean#Jean",
            "FileNotFoundException: C:\\Users\\Jean Dupont (Access is denied)#Dupont",
            "key 9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822c#9f86d081884c"})
    void removesWhatIdentifiesOrUnlocks(String line, String secret) {
        assertFalse(LogRedactor.redact(line).contains(secret), LogRedactor.redact(line));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[24Dec2026 21:00:01.123] [Render thread/ERROR] [arffornia/]: boom",
            "at net.minecraft.client.renderer.LevelRenderer.renderLevel(LevelRenderer.java:1042)",
            "Missing texture arffornia:textures/block/smelter_front.png", "NeoForge 21.1.172 for Minecraft 1.21.1"})
    void keepsWhatHelpsToDebug(String line) {
        assertEquals(line, LogRedactor.redact(line));
    }

    @Test
    void keepsTheRestOfTheLine() {
        assertEquals("Kicked from [address]: timeout", LogRedactor.redact("Kicked from 203.0.113.7: timeout"));
    }
}
