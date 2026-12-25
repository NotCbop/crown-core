package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.Reference;
import net.fabricmc.loader.api.FabricLoader;

/** Iris, asked through its public API by name so that CrownCore does not need it. */
final class Shaders {

    private static final String API = "net.irisshaders.iris.api.v0.IrisApi";

    private Shaders() {}

    /** A shader pack is drawing the world right now. */
    static boolean on() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
        try {
            Class<?> api = Class.forName(API);
            return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            Reference.LOGGER.debug("Could not ask Iris about shaders", e);
            return false;
        }
    }

    static void turnOff() {
        try {
            Class<?> api = Class.forName(API);
            Object config = api.getMethod("getConfig").invoke(api.getMethod("getInstance").invoke(null));
            Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig")
                    .getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, false);
        } catch (ReflectiveOperationException | LinkageError e) {
            Reference.LOGGER.warn("Could not turn shaders off", e);
        }
    }
}
