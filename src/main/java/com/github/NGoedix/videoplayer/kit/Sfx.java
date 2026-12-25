package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.Map;

/** The album's few sounds: one from the event's pack while that is loaded, the others Minecraft's own. */
public final class Sfx {

    private record Cue(String sound, float pitch, float volume) {}

    private static final Map<String, Cue> CUES = Map.of(
            "ui_open", new Cue("item.book.page_turn", 1f, 0.3f),
            "ui_close", new Cue("item.book.put", 1f, 0.24f),
            "sticker", new Cue("item.book.page_turn", 1.3f, 0.48f));
    private static final Cue PACK_STICKER = new Cue("mcc:event.sticker_place", 1f, 0.64f);

    private Sfx() {}

    public static void play(String name) {
        play(name, 1f);
    }

    public static void play(String name, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        Cue cue = CUES.get(name);
        if (name.equals("sticker") && mc.getSoundManager().getSoundEvent(Identifier.parse(PACK_STICKER.sound)) != null) cue = PACK_STICKER;
        SoundEvent sound = SoundEvent.createVariableRangeEvent(Identifier.parse(cue.sound));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch * cue.pitch, cue.volume));
    }
}
