package fr.thegostsniperfr.arffornia.client.model;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ConnectedModelTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{'tiles': []}",
            "{'tiles': [[], [], [], [], []]}",
            "{'tiles': [[{'parent': 'arffornia:block/machine_casing'}, {}, {}, {}], [], [], [], []]}",
            "{'tiles': [[null, null, null, null], [], [], [], []]}"})
    void malformedJsonIsRejectedWhenRead(String json) {
        assertThrows(JsonParseException.class, () -> ConnectedModel.read(JsonParser.parseString(json).getAsJsonObject(), null));
    }
}
