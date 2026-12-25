package com.github.NGoedix.videoplayer.kit;

import com.github.NGoedix.videoplayer.settings.CrownConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Sounds by meaning. Each one is a sound of the event's pack, with one of Minecraft's as the stand-in while that pack
 * is not loaded (title screen, replays).
 */
public final class Sfx {

    private record Cue(Identifier pack, float packPitch, float packVolume, Identifier vanilla, float pitch, float volume) {}

    private static final Map<String, Cue> CUES = new HashMap<>();

    static {
        cue("ui_click", "event.click", 1f, 0.5f, "ui.button.click", 1.1f, 0.25f);
        cue("ui_back", "event.click", 0.85f, 0.5f, "ui.button.click", 0.9f, 0.25f);
        cue("ui_toggle_on", "event.click", 1.2f, 0.5f, "ui.button.click", 1.3f, 0.25f);
        cue("ui_toggle_off", "event.click", 0.9f, 0.5f, "ui.button.click", 0.8f, 0.25f);
        cue("ui_slider_tick", "event.sectortick", 1f, 0.3f, "block.note_block.hat", 1.4f, 0.2f);
        cue("ui_open", "", 1f, 0.5f, "item.book.page_turn", 1f, 0.5f);
        cue("ui_close", "", 1f, 0.5f, "item.book.put", 1f, 0.4f);
        cue("ui_error", "", 1f, 0.5f, "block.note_block.bass", 0.7f, 0.5f);
        cue("coin", "event.key_pickup", 1f, 0.6f, "entity.experience_orb.pickup", 1.2f, 0.4f);
        cue("coin_tick", "event.sectortick", 1.2f, 0.4f, "block.note_block.hat", 1.6f, 0.25f);
        cue("coins_land", "event.key_pickup", 0.9f, 0.8f, "entity.experience_orb.pickup", 0.9f, 0.5f);
        cue("place_reveal", "event.target_hit", 1f, 0.7f, "block.note_block.bell", 1f, 0.6f);
        cue("place_first", "event.ar_course_record", 1f, 0.9f, "ui.toast.challenge_complete", 1.1f, 0.5f);
        cue("overtake", "event.ar_checkpoint_pass", 1.1f, 0.6f, "block.note_block.chime", 1.2f, 0.5f);
        cue("overtaken", "event.hunter_deactivate_stereo", 1f, 0.5f, "block.note_block.bass", 0.8f, 0.5f);
        cue("moment_team_wipe", "event.hunterkill", 1f, 0.8f, "entity.lightning_bolt.impact", 1.2f, 0.4f);
        cue("moment_last_standing", "event.alert1", 1f, 0.35f, "block.bell.use", 0.8f, 0.7f);
        cue("moment_clutch", "event.hunter_unlock", 1f, 0.8f, "item.totem.use", 1.3f, 0.3f);
        cue("moment_personal_best", "event.ar_course_record", 1f, 0.9f, "ui.toast.challenge_complete", 1f, 0.5f);
        cue("moment_flawless", "event.blockpush_solve", 1f, 0.9f, "block.amethyst_block.resonate", 1f, 0.8f);
        cue("moment_overtake", "event.ar_checkpoint_pass", 1f, 0.8f, "block.note_block.chime", 1f, 0.6f);
        cue("countdown_tick", "event.sectortick", 1f, 0.7f, "block.note_block.hat", 1f, 0.5f);
        cue("countdown_go", "event.gate_open_short", 1f, 0.7f, "block.note_block.pling", 1.5f, 0.5f);
        cue("elimination", "event.elimination_pop", 1f, 0.6f, "entity.item.pickup", 0.7f, 0.5f);
        cue("teammate_out", "event.dunked", 1f, 0.5f, "block.note_block.didgeridoo", 0.8f, 0.5f);
        cue("round_win", "event.blockpush_solve", 1f, 0.8f, "block.note_block.chime", 1.3f, 0.6f);
        cue("round_loss", "event.hunter_deactivate_stereo", 1f, 0.5f, "block.note_block.bass", 0.7f, 0.5f);
        cue("ready_ok", "event.key_pickup", 1.1f, 0.6f, "block.note_block.pling", 1.4f, 0.4f);
        cue("ready_fail", "", 1f, 0.5f, "block.note_block.bass", 0.7f, 0.5f);
        cue("replay_scrub", "event.sectortick", 1.3f, 0.25f, "block.note_block.hat", 1.8f, 0.15f);
        cue("replay_play", "event.click", 1f, 0.5f, "ui.button.click", 1.1f, 0.25f);
        cue("update_available", "event.key_pickup", 1f, 0.6f, "block.note_block.bell", 1f, 0.5f);
        cue("record_split_good", "event.ar_checkpoint_pass", 1.2f, 0.5f, "block.note_block.chime", 1.4f, 0.5f);
        cue("record_split_bad", "event.ar_slow_field", 1f, 0.4f, "block.note_block.bass", 1f, 0.4f);
        cue("sticker", "mcc:event.sticker_place", 1f, 0.8f, "item.book.page_turn", 1.3f, 0.6f);
        cue("title", "mcc:games.parkour_warrior.obstacle_title", 1f, 0.7f, "block.note_block.bell", 0.8f, 0.5f);
    }

    private Sfx() {}

    private static void cue(String name, String pack, float packPitch, float packVolume, String vanilla, float pitch, float volume) {
        CUES.put(name, new Cue(pack.isEmpty() ? null : Identifier.parse(pack), packPitch, packVolume, Identifier.parse(vanilla), pitch, volume));
    }

    /** Interface sounds: clicks, toggles, menus. */
    public static void ui(String name) {
        play(name, 1f, CrownConfig.uiVolume.get());
    }

    /** Event sounds: moments, results, countdowns. */
    public static void event(String name) {
        play(name, 1f, CrownConfig.eventVolume.get());
    }

    public static void event(String name, float pitch) {
        play(name, pitch, CrownConfig.eventVolume.get());
    }

    public static void play(String name, float pitch, float volume) {
        Cue cue = CUES.get(name);
        if (cue == null || volume <= 0.01f) return;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            boolean pack = cue.pack != null && mc.getSoundManager().getSoundEvent(cue.pack) != null;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvent.createVariableRangeEvent(pack ? cue.pack : cue.vanilla),
                    pitch * (pack ? cue.packPitch : cue.pitch), volume * (pack ? cue.packVolume : cue.volume)));
        });
    }
}
