package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.client.CrownKeys;
import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Results after each game: the server's {@code recap} shot plays as a short broadcast ({@link RecapShow}), folds into a
 * tab at the edge ({@link RecapTab}) and stays readable as a page ({@link RecapScreen}, id "results") for the evening.
 */
public final class Recap {

    private static final int KEEP = 16;
    private static final List<RecapData> HISTORY = new ArrayList<>();
    private static final RecapShow SHOW = new RecapShow();
    private static final RecapTab TAB = new RecapTab();

    /** One key for both: skips the sequence while it plays, opens the page afterwards. */
    static KeyMapping key;

    private static String event = "";
    /** The real results while a demo fills the page with its own; null when none runs. */
    private static List<RecapData> aside;
    private static String asideEvent = "";
    private static long killsBefore = -1;
    private static long coinsBefore = -1;

    private Recap() {}

    public static void register() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.crown.results", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_BACKSPACE, CrownKeys.EVENTS.getCategory()));
        Hud.add(TAB);
        Hud.add(SHOW);
        Pages.add("results", "Results", "Every game so far, all teams and players", "medal", true, RecapScreen::new);
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                follow(was, now);
            }

            @Override
            public void onShot(String topic, JsonObject data) {
                if (!topic.equals("recap")) return;
                RecapData d = RecapData.parse(data);
                if (aside == null) receive(d);
                else file(aside, d);
            }

            @Override
            public void onClear() {
                SHOW.stop();
                TAB.hide();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(Recap::tick);
        RecapSamples.scenes(Scenes::add);
    }

    /** The newest results, or null when no game has finished yet. */
    public static RecapData last() {
        return HISTORY.isEmpty() ? null : HISTORY.getLast();
    }

    public static boolean available() {
        return !HISTORY.isEmpty();
    }

    /** The sequence is on screen: other announcements had better wait. */
    public static boolean playing() {
        return SHOW.playing();
    }

    /** How far the sidebar has to make room for the band, 0..1. */
    public static float covering() {
        return SHOW.covering();
    }

    static List<RecapData> history() {
        return HISTORY;
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;
        while (key.consumeClick()) {
            if (SHOW.playing()) SHOW.skip();
            else if (TAB.wanted()) Pages.open("results");
        }
    }

    private static void follow(CrownState.Event was, CrownState.Event now) {
        if (Demo.active() && aside == null) {
            aside = new ArrayList<>(HISTORY);
            asideEvent = event;
        } else if (!Demo.active() && aside != null) {
            HISTORY.clear();
            HISTORY.addAll(aside);
            event = asideEvent;
            aside = null;
        }
        String name = now.id() + "/" + now.name();
        if (!name.equals(event)) {
            HISTORY.clear();
            event = name;
        }
        if (now.game().equals(was.game())) return;
        if (now.game().isEmpty()) return;
        // The records are updated when a game ends, before its results arrive: remember what there was to beat.
        killsBefore = PersonalBests.best(now.game(), now.game().equals("pkt") ? "tags" : "kills");
        coinsBefore = PersonalBests.best(now.game(), "coins");
        TAB.hide();
    }

    static void receive(RecapData data) {
        RecapData d = marked(data);
        file(HISTORY, d);
        if (!CrownConfig.recap.get()) return;
        if (d.quiet()) {
            TAB.show(d);
        } else {
            TAB.hide();
            SHOW.play(d, () -> TAB.show(d));
        }
    }

    /** The final game comes twice, first without its scores. */
    private static void file(List<RecapData> games, RecapData d) {
        games.removeIf(old -> old.num() == d.num() && old.game().equals(d.game()));
        games.add(d);
        while (games.size() > KEEP) games.removeFirst();
    }

    private static RecapData marked(RecapData d) {
        if (d.me() == null || !d.game().equals(CrownState.event().game())) return d;
        Set<String> best = new HashSet<>(d.me().best());
        if (killsBefore >= 0 && d.me().kills() > killsBefore) best.add("kills");
        if (coinsBefore >= 0 && !d.hold() && d.me().coins() > coinsBefore) best.add("coins");
        return d.withBests(best);
    }

    static RecapTab tab() {
        return TAB;
    }
}
