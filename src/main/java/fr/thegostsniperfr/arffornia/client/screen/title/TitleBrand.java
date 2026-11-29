package fr.thegostsniperfr.arffornia.client.screen.title;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/** Build-time brand values, from {@code arffornia_season} in gradle.properties. */
public final class TitleBrand {
    public static final String SEASON = load().getProperty("season");

    private TitleBrand() {}

    private static Properties load() {
        try (InputStream in = TitleBrand.class.getResourceAsStream("/arffornia/brand.properties")) {
            Properties props = new Properties();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return props;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
