package com.github.NGoedix.videoplayer;

import com.github.NGoedix.videoplayer.cutscene.CutsceneMessage;
import com.github.NGoedix.videoplayer.network.ArrowMessage;
import com.github.NGoedix.videoplayer.network.PacketHandler;
import net.fabricmc.api.ModInitializer;

public class VideoPlayer implements ModInitializer {

    @Override
    public void onInitialize() {
        Reference.LOGGER.info("Initializing CrownCore");

        // Register payload types on both sides.
        PacketHandler.registerPayloads();
        ArrowMessage.register();
        CutsceneMessage.register();
    }
}
