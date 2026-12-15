package fr.thegostsniperfr.arffornia.config;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server-only configuration: service-account credentials and admin switches clients must not see.
 * <p>
 * Registered only on a dedicated server ({@link #shouldRegister(Dist)}), as a COMMON-type file, so it is never
 * created on, written to or synced to game clients. Do not move these values to a SERVER-type config: those are
 * sent to clients when they join.
 * <p>
 * On a client (including singleplayer) the spec is never loaded and every accessor returns its empty/default value,
 * so features that need these values stay disabled instead of crashing.
 */
public final class ServerSecretsConfig {
    public static final String FILE_NAME = "arffornia-server.toml";

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.ConfigValue<String> API_CLIENT_ID;
    private static final ModConfigSpec.ConfigValue<String> API_CLIENT_SECRET;
    private static final ModConfigSpec.ConfigValue<String> ALLOW_ACCOUNT_RESET;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Arffornia API service account (dedicated server only)").push("api");
        API_CLIENT_ID = builder
                .comment("The service account Client ID for API authentication.")
                .define("clientId", "");
        API_CLIENT_SECRET = builder
                .comment("The service account Client Secret for API authentication. Keep this file private.")
                .define("clientSecret", "");
        builder.pop();

        builder.comment("Admin tools for test servers (dedicated server only)").push("admin");
        // A string, not a boolean: provisioning fills it from ${CFG_ALLOW_ACCOUNT_RESET}, and a server without that
        // variable keeps the placeholder text, which must still parse and must mean off.
        ALLOW_ACCOUNT_RESET = builder
                .comment("\"true\" lets admins run /arffornia admin reset <player> (back to a first join). Staging and the playtest slot only, never production.")
                .define("allowAccountReset", "false");
        builder.pop();

        SPEC = builder.build();
    }

    private ServerSecretsConfig() {
    }

    /** Whether the server-only config is registered on this side. */
    public static boolean shouldRegister(Dist dist) {
        return dist == Dist.DEDICATED_SERVER;
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static String apiClientId() {
        return isLoaded() ? API_CLIENT_ID.get() : "";
    }

    public static String apiClientSecret() {
        return isLoaded() ? API_CLIENT_SECRET.get() : "";
    }

    /** True only when the server config says exactly {@code "true"}; off on clients and when the value is missing. */
    public static boolean allowAccountReset() {
        return isLoaded() && "true".equalsIgnoreCase(ALLOW_ACCOUNT_RESET.get().trim());
    }

    /** For GameTests: switches the account reset on or off in the loaded config, without saving the file. */
    public static void setAllowAccountReset(boolean allowed) {
        ALLOW_ACCOUNT_RESET.set(allowed ? "true" : "false");
    }

    /** True when both service-account values are set. */
    public static boolean hasServiceCredentials() {
        return !apiClientId().isBlank() && !apiClientSecret().isBlank();
    }
}
