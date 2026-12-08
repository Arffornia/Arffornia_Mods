package fr.thegostsniperfr.arffornia.compat;

/**
 * Catnip (inside Ponder) loads its services with {@code ServiceLoader.load(Class)}, i.e. the thread context loader,
 * in Ponder's common setup on a {@code Worker-Main-*} thread. Those threads inherit the context loader of whichever
 * thread spawned them, sometimes the system loader ("NeoForgePlatformHelper not a subtype" in dev), so the
 * class is initialised here first, during mod construction, with the game layer's loader as context loader.
 */
public final class CatnipServicesInit {
    private static final String CATNIP_SERVICES = "net.createmod.catnip.platform.CatnipServices";

    private CatnipServicesInit() {
    }

    public static void initialise() {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        ClassLoader gameLoader = CatnipServicesInit.class.getClassLoader();
        thread.setContextClassLoader(gameLoader);
        try {
            Class.forName(CATNIP_SERVICES, true, gameLoader);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("ponder is loaded but " + CATNIP_SERVICES + " is missing", e);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }
}
