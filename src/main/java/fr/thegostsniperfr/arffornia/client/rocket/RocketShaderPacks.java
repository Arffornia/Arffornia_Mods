package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

/** Asks Iris, when it is installed, whether a shader pack is on; its public API is stable but it is not a dependency. */
public final class RocketShaderPacks {
    private RocketShaderPacks() {
    }

    private static final BooleanSupplier IN_USE = find();

    public static boolean inUse() {
        return IN_USE.getAsBoolean();
    }

    private static BooleanSupplier find() {
        if (!ModList.get().isLoaded("iris")) {
            return () -> false;
        }
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = type.getMethod("getInstance").invoke(null);
            Method inUse = type.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return (boolean) inUse.invoke(api);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Iris no longer answers isShaderPackInUse", e);
                }
            };
        } catch (ReflectiveOperationException e) {
            Arffornia.LOGGER.warn("Iris is installed but its API changed: a launch may not show under a shader pack", e);
            return () -> false;
        }
    }
}
