package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.github.NGoedix.videoplayer.settings.CrownConfig.Group;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A small copy of the game screen that shows what the setting in focus does. Every part of it is there or not, big or
 * small, left or right because of the real option values, and glides when one of them changes.
 */
final class SettingsPicture {

    private static final String[] NAMES = {"Marlow", "tinyfern", "OskarPlays", "junebug_", "Kestrel9", "Nixie"};
    private static final UUID[] FACES = new UUID[NAMES.length];
    private static final String[] TEAMS = {"red", "blue", "orange", "lime", "pink", "cyan"};

    static {
        // Name-based ids: they get one of Minecraft's default faces and are never looked up.
        for (int i = 0; i < FACES.length; i++) FACES[i] = UUID.nameUUIDFromBytes(("crown-settings:" + NAMES[i]).getBytes());
    }

    private enum Scene { HUD, KILLS, PAUSE, TAB, LOADING, RECAP, MEDIA, UPDATE, MOTION, SPECTATE, STREAM, REPLAYS, SOUND }

    private final Map<String, Motion.Glide> glides = new HashMap<>();
    private final KillSample kills = new KillSample();
    private Scene scene;
    private long sceneAt;
    private long pokedAt;
    private String focus = "";
    private int w, h;

    /** A value was just changed: replay whatever only moves once. */
    void poke() {
        pokedAt = Motion.now();
    }

    void draw(GuiGraphics g, int x, int y, int pw, int ph, Line line, long now) {
        Scene next = sceneOf(line);
        if (next != scene) {
            scene = next;
            sceneAt = pokedAt = now;
        }
        focus = line.key.startsWith("teamHud") ? "teamHud" : line.key;
        int screen = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        // A little smaller than life, but always whole screen pixels per texel.
        float s = Math.max(1, Math.round(Math.max(0.5f, pw / 290f) * screen)) / (float) screen;
        w = Math.round(pw / s);
        h = Math.round(ph / s);
        float a = Motion.out(Motion.progress(now, sceneAt, 0, 340));
        Draw.clip(g, x, y, pw, ph);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        if (scene != Scene.HUD && scene != Scene.KILLS) Draw.rect(g, 0, 0, w, h, Ink.a(0.30f, Ink.INK), Ink.a(0.45f, Ink.INK));
        switch (scene) {
            case HUD -> hud(g, a);
            case KILLS -> kills.draw(g, w, h, a, g.guiHeight());
            case PAUSE -> pause(g, a);
            case TAB -> tab(g, a);
            case LOADING -> loading(g, a, now);
            case RECAP -> recap(g, a);
            case MEDIA -> media(g, a);
            case UPDATE -> update(g, a);
            case MOTION -> motion(g, a, now);
            case SPECTATE -> spectate(g, a, now);
            case STREAM -> stream(g, a);
            case REPLAYS -> replays(g, a);
            case SOUND -> sound(g, a, now);
        }
        g.pose().popMatrix();
        Draw.unclip(g);
    }

    private static Scene sceneOf(Line line) {
        return switch (line.key) {
            case "pauseMenu" -> Scene.PAUSE;
            case "loadingInfo" -> Scene.LOADING;
            case "recap" -> Scene.RECAP;
            case "serverMedia" -> Scene.MEDIA;
            case "updateNotice" -> Scene.UPDATE;
            case "reducedMotion" -> Scene.MOTION;
            default -> switch (line.group) {
                case INTERFACE -> Scene.TAB;
                case HUD -> Scene.HUD;
                case KILL_FEED -> Scene.KILLS;
                case SPECTATING -> Scene.SPECTATE;
                case STREAMING -> Scene.STREAM;
                case REPLAYS -> Scene.REPLAYS;
                case SOUND -> Scene.SOUND;
            };
        };
    }

    // ---- values that glide ----

    private float glide(String key, float target) {
        return glides.computeIfAbsent(key, k -> new Motion.Glide(420f, target)).to(target);
    }

    private float on(String key, boolean value) {
        return glide(key, value ? 1f : 0f);
    }

    /** Parts the pointer is not on step back while one of their neighbours is in focus. */
    private float light(String key, boolean anyFocused) {
        return glide("light." + key, !anyFocused || focus.equals(key) ? 1f : 0.45f);
    }

    // ---- the HUD ----

    private void hud(GuiGraphics g, float a) {
        float all = on("hud", CrownConfig.hud.get());
        float size = glide("hudScale", CrownConfig.hudScale.get() / 100f);
        boolean picked = List.of("teamHud", "gameHud", "moments", "personalBests", "scoreboard").contains(focus);
        hotbar(g, a);
        piece(g, "scoreboard", on("scoreboard", BroadcastBoard.userEnabled) * a * light("scoreboard", picked), 1f, 1f, 0.5f, 66, 65, this::board);
        piece(g, "teamHud", all * on("teamHud", CrownConfig.teamHud.get()) * a * light("teamHud", picked), size, 0f, 0.35f, 58, 54, this::team);
        piece(g, "gameHud", all * on("gameHud", CrownConfig.gameHud.get()) * a * light("gameHud", picked), size, 1f, 1f, 78, 34, this::gamePanel);
        piece(g, "moments", all * on("moments", CrownConfig.moments.get()) * a * light("moments", picked), size, 0.5f, 0f, 92, 20, this::moment);
        piece(g, "personalBests", all * on("personalBests", CrownConfig.personalBests.get()) * a * light("personalBests", picked), size, 0f, 1f, 84, 18, this::best);
    }

    private interface Part {
        void draw(GuiGraphics g, float alpha);
    }

    /** One HUD part at an anchor (0..1 of the free room), sliding in from its edge. */
    private void piece(GuiGraphics g, String key, float alpha, float size, float ax, float ay, int pw, int ph, Part part) {
        if (alpha <= 0.02f) return;
        float slide = Motion.reduced() ? 0f : (1f - Math.min(1f, alpha * 2f)) * 12f;
        g.pose().pushMatrix();
        g.pose().translate(5 + (w - 10 - pw * size) * ax + (ax < 0.4f ? -slide : ax > 0.6f ? slide : 0f),
                5 + (h - 10 - ph * size) * ay + (ax == 0.5f ? -slide : 0f));
        g.pose().scale(size, size);
        part.draw(g, alpha);
        g.pose().popMatrix();
    }

    private void hotbar(GuiGraphics g, float a) {
        g.pose().pushMatrix();
        g.pose().translate(w / 2f - 45.5f, h - 11);
        g.pose().scale(0.5f, 0.5f);
        Draw.sprite(g, Identifier.withDefaultNamespace("hud/hotbar"), 0, 0, 182, 22, Ink.a(a, Ink.WHITE));
        g.pose().popMatrix();
    }

    private void team(GuiGraphics g, float a) {
        float me = on("teamHudMe", CrownConfig.teamHudMe.get()), line = glide("teamHudStyle", CrownConfig.teamHudStyle.get());
        for (int i = 0; i < 4; i++) mate(g, i, i == 0 ? a * me : a, line, me);
    }

    /** One teammate: a row of its own, or a face in the short line. The first is you. */
    private void mate(GuiGraphics g, int i, float a, float line, float me) {
        int rgb = Teams.look("blue").rgb();
        boolean out = i == 2;
        int skin = out ? 0x4A5470 : Ink.WHITE;
        float at = i - 1 + me;
        if (line < 0.98f) {
            float p = a * (1f - line);
            g.pose().pushMatrix();
            g.pose().translate(0f, at * 14);
            if (i == 0) Kit.strip(g, 0, -1, 60, 14, Ink.GOLD, p, 6);
            Kit.strip(g, 0, 0, 58, 12, out ? Ink.dark(rgb, 0.45f) : rgb, p, 5);
            Heads.draw(g, FACES[i], NAMES[i], 2, 2, 8, Ink.a(p, skin));
            for (int k = 0; k < 4; k++) Icon.draw(g, out || k > 3 - i ? "heart_empty" : "heart", 13 + k * 9, 1.5f, p);
            g.pose().popMatrix();
        }
        if (line > 0.02f) {
            g.pose().pushMatrix();
            g.pose().translate(at * 13, 0f);
            Heads.framed(g, FACES[i], NAMES[i], 0, 0, 10, i == 0 ? Ink.GOLD : rgb, false, a * line);
            Kit.gauge(g, 0, 13, 12, 3, out ? 0f : 1f - i * 0.25f, Ink.GOOD, Ink.NIGHT, a * line);
            g.pose().popMatrix();
        }
    }

    private void gamePanel(GuiGraphics g, float a) {
        Kit.panel(g, 0, 0, 78, 34, Ink.NIGHT, a);
        Games.of("skb").drawIcon(g, 5, 5, 16, a);
        Type.gold(g, "7", 27, 6, 2, a, Type.LEFT);
        Type.on(g, Type.title("left"), 43, 13, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        Kit.gauge(g, 5, 25, 68, 5, 0.6f, Games.of("skb").rgb(), Ink.NIGHT, a);
    }

    private void board(GuiGraphics g, float a) {
        Kit.plate(g, 0, 0, 66, 13, a, Kit.TOP, -1f);
        Kit.plateText(g, Type.title("Crown 9"), 33, 2, a, Type.CENTER);
        for (int i = 0; i < 5; i++) {
            Teams.Look t = Teams.look(TEAMS[i]);
            Draw.rect(g, 0, 13 + i * 10, 66, 10, Ink.a(a * 0.9f, i % 2 == 0 ? Ink.NIGHT : Ink.dark(Ink.NIGHT, 0.2f)));
            Teams.emblem(g, t.id(), "", 3, 14 + i * 10, 8, false, a);
            Type.on(g, Type.title(Type.number(5400 - i * 417L)), 63, 14 + i * 10, Ink.a(a, Ink.light(t.rgb(), 0.35f)), Ink.NIGHT, Type.RIGHT);
        }
    }

    private void moment(GuiGraphics g, float a) {
        int rgb = Teams.look("red").rgb();
        Kit.panel(g, 0, 2, 92, 16, rgb, a, 4, Kit.DIAGONAL, true);
        Icon.large(g, "skull", 4, 0, a);
        Type.on(g, Type.title("Team wipe"), 24, 6, Ink.a(a, Ink.CREAM), rgb, Type.LEFT);
    }

    private void best(GuiGraphics g, float a) {
        Kit.plate(g, 0, 0, 84, 18, a, Kit.DIAGONAL, -1f);
        Icon.large(g, "star", 3, 1, a);
        Kit.plateText(g, Type.title("New best"), 23, 5, a, Type.LEFT);
    }

    // ---- menus ----

    private void pause(GuiGraphics g, float a) {
        float crown = on("pauseMenu", CrownConfig.pauseMenu.get());
        float plain = a * (1f - crown), ours = a * crown;
        if (plain > 0.02f) {
            String[] words = {"Back to Game", "Options...", "Disconnect"};
            for (int i = 0; i < 3; i++) {
                Draw.sprite(g, Identifier.withDefaultNamespace("widget/button"), w / 2f - 60, h / 2f - 34 + i * 24, 120, 20, Ink.a(plain, Ink.WHITE));
                Type.draw(g, Type.body(words[i]), w / 2f, h / 2f - 28 + i * 24, 1f, Ink.a(plain, Ink.WHITE), 0x3F3F3F, Type.CENTER);
            }
        }
        if (ours <= 0.02f) return;
        float slide = Motion.reduced() ? 0f : (1f - crown) * 16f;
        g.pose().pushMatrix();
        g.pose().translate(-slide, 0f);
        Kit.plate(g, 12, -2, 74, 20, ours, Kit.BOTTOM, -1f);
        Kit.plateText(g, Type.title("Crown 9"), 49, 5, ours, Type.CENTER);
        String[] pages = {"Back to game", "Events", "Replays"};
        String[] icons = {"play", "trophy", "film"};
        for (int i = 0; i < 3; i++) {
            int y = 30 + i * 25;
            if (i == 0) Kit.plate(g, 12, y, 104, 20, ours, Kit.DIAGONAL, -1f);
            else Kit.panel(g, 12, y, 104, 20, Ink.ROYAL, ours);
            Icon.large(g, icons[i], 16, y + 2, ours);
            if (i == 0) Kit.plateText(g, Type.title(pages[i]), 36, y + 6, ours, Type.LEFT);
            else Type.on(g, Type.title(pages[i]), 36, y + 6, Ink.a(ours, Ink.CREAM), Ink.ROYAL, Type.LEFT);
        }
        g.pose().popMatrix();
        g.pose().pushMatrix();
        g.pose().translate(slide, 0f);
        standings(g, w - 116, 18, 104, 6, ours, false);
        g.pose().popMatrix();
    }

    /** Team rows with a head, a name and coins. */
    private void standings(GuiGraphics g, int x, int y, int rowW, int n, float a, boolean covered) {
        for (int i = 0; i < n; i++) {
            Teams.Look t = Teams.look(TEAMS[i]);
            int ry = y + i * 15;
            Kit.strip(g, x, ry, rowW, 13, t.rgb(), a, 6);
            Teams.emblem(g, t.id(), "", x + 2, ry + 2, 9, false, a);
            int ink = Ink.textOn(t.rgb());
            Type.on(g, Type.fit(t.name().substring(t.name().indexOf(' ') + 1), Type.TITLE, rowW - 50), x + 14, ry + 3, Ink.a(a, ink), t.rgb(), Type.LEFT);
            if (!covered) Type.on(g, Type.title(Type.number(5400 - i * 417L)), x + rowW - 9, ry + 3, Ink.a(a, ink), t.rgb(), Type.RIGHT);
        }
    }

    private void tab(GuiGraphics g, float a) {
        float crown = on("tabList", CrownConfig.tabList.get());
        float plain = a * (1f - crown), ours = a * crown;
        if (plain > 0.02f) {
            int x = w / 2 - 52;
            Draw.rect(g, x, 10, 104, 6 * 10 + 1, Ink.a(plain * 0.5f, 0));
            for (int i = 0; i < 6; i++) {
                Draw.rect(g, x + 1, 11 + i * 10, 102, 9, Ink.a(plain * 0.13f, Ink.WHITE));
                Heads.draw(g, FACES[i], NAMES[i], x + 1, 11 + i * 10, 8, plain);
                Type.draw(g, Type.body(NAMES[i]), x + 11, 11 + i * 10, 1f, Ink.a(plain, Ink.WHITE), 0x3F3F3F, Type.LEFT);
                Icon.draw(g, "ping_5", x + 92, 11 + i * 10, plain);
            }
        }
        if (ours <= 0.02f) return;
        int col = Math.min(118, (w - 26) / 2), x = w / 2 - col - 3;
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (crown - 1f) * 14f);
        for (int i = 0; i < 6; i++) {
            Teams.Look t = Teams.look(TEAMS[i]);
            int tx = x + i % 2 * (col + 6), ty = 14 + i / 2 * 38;
            Kit.strip(g, tx, ty, col, 13, t.rgb(), ours, 6);
            Teams.emblem(g, t.id(), "", tx + 2, ty + 2, 9, false, ours);
            Type.on(g, Type.fit(t.name(), Type.TITLE, col - 52), tx + 14, ty + 3, Ink.a(ours, Ink.textOn(t.rgb())), t.rgb(), Type.LEFT);
            Type.on(g, Type.title(Type.number(5400 - i * 417L)), tx + col - 9, ty + 3, Ink.a(ours, Ink.textOn(t.rgb())), t.rgb(), Type.RIGHT);
            for (int k = 0; k < 4; k++)
                Heads.framed(g, FACES[(i + k) % 6], NAMES[(i + k) % 6], tx + 2 + k * 21, ty + 15, 16, t.rgb(), (i + k * 3) % 5 == 0, ours);
        }
        g.pose().popMatrix();
    }

    private void loading(GuiGraphics g, float a, long now) {
        float info = on("loadingInfo", CrownConfig.loadingInfo.get()) * a;
        Draw.rect(g, 0, 0, w, h, Ink.a(a * 0.92f, Ink.NIGHT), Ink.a(a * 0.96f, Ink.INK));
        float slide = Motion.reduced() ? 0f : (1f - info) * 10f;
        Games.Game game = Games.of("sg");
        game.drawLogo(g, w / 2f - 62, h / 2f - 56 - info * 8f, 124, 76, a);
        int bar = Math.min(150, w - 40);
        Kit.gauge(g, (w - bar) / 2, h - 16, bar, 5, now % 6000 / 6000f, Ink.GOLD, Ink.NIGHT, a);
        if (info <= 0.02f) return;
        g.pose().pushMatrix();
        g.pose().translate(0f, slide);
        Icon.large(g, "medal_bronze", 10, h / 2f - 20, info);
        Type.on(g, Type.title("3rd place"), 30, h / 2f - 16, Ink.a(info, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        Icon.large(g, "map", w - 72, h / 2f - 20, info);
        Type.on(g, Type.title("Medieval"), w - 52, h / 2f - 16, Ink.a(info, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        Type.on(g, Type.body("Chests refill after two minutes."), w / 2f, h - 32, Ink.a(info, Ink.quietOn(Ink.ROYAL)), Ink.NIGHT, Type.CENTER);
        g.pose().popMatrix();
    }

    private void recap(GuiGraphics g, float a) {
        float p = on("recap", CrownConfig.recap.get()) * a;
        if (p <= 0.02f) return;
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (1f - p) * 16f);
        int x = w / 2 - 104;
        Kit.panel(g, x, 20, 208, 98, Ink.ROYAL, p, 4, Kit.DIAGONAL, true);
        Kit.titlePlate(g, "Sky Battle", x + 10, 14, p, -1f);
        Icon.sized(g, "medal_silver", x + 14, 40, 32, p);
        Type.gold(g, "2nd", x + 52, 44, 2, p, Type.LEFT);
        Icon.draw(g, "up", x + 14, 82, p);
        Type.on(g, Type.body("Up two places"), x + 26, 83, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        Icon.draw(g, "kills", x + 14, 96, p);
        Type.on(g, Type.body("You got 6 kills"), x + 26, 97, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        standings(g, x + 116, 34, 84, 5, p, false);
        g.pose().popMatrix();
    }

    private void media(GuiGraphics g, float a) {
        float p = on("serverMedia", CrownConfig.serverMedia.get()) * a;
        if (p <= 0.02f) return;
        Games.Game game = Games.of("bb");
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (1f - p) * 26f, 0f);
        int x = w / 2 - 72, y = h / 2 - 46;
        Kit.panel(g, x - 3, y - 3, 150, 98, game.rgb(), p, 4, Kit.DIAGONAL, false);
        game.drawChecker(g, x, y, 144, 92, 0f, p);
        game.drawLogo(g, x + 10, y + 8, 124, 76, p);
        g.pose().popMatrix();
    }

    private void update(GuiGraphics g, float a) {
        float p = on("updateNotice", CrownConfig.updateNotice.get()) * a;
        String[] words = {"Singleplayer", "Multiplayer", "Options..."};
        for (int i = 0; i < 3; i++) {
            Draw.sprite(g, Identifier.withDefaultNamespace("widget/button"), w / 2f - 60, h / 2f - 20 + i * 24, 120, 20, Ink.a(a, Ink.WHITE));
            Type.draw(g, Type.body(words[i]), w / 2f, h / 2f - 14 + i * 24, 1f, Ink.a(a, Ink.WHITE), 0x3F3F3F, Type.CENTER);
        }
        if (p <= 0.02f) return;
        g.pose().pushMatrix();
        g.pose().translate(w - 152 + (Motion.reduced() ? 0f : (1f - p) * 30f), 8);
        Kit.panel(g, 0, 0, 144, 30, Ink.ROYAL, p);
        Kit.plate(g, -4, 4, 26, 22, p, Kit.DIAGONAL, -1f);
        Icon.large(g, "refresh", 1, 7, p);
        Type.on(g, Type.title("CrownCore 2.1"), 29, 6, Ink.a(p, Ink.CREAM), Ink.ROYAL, Type.LEFT);
        Type.on(g, Type.body("is ready to download"), 29, 17, Ink.a(p, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        g.pose().popMatrix();
    }

    /** The same arrival over and over, the way things arrive with the setting as it is. */
    private void motion(GuiGraphics g, float a, long now) {
        long loop = (now - pokedAt) % 3400;
        long began = now - loop;
        for (int i = 0; i < 3; i++) {
            Teams.Look t = Teams.look(TEAMS[i]);
            float in = Motion.out(Motion.progress(now, began, 200 + i * 90L, 560)), gone = Motion.in(Motion.progress(now, began, 3000, 260));
            float p = a * in * (1f - gone);
            if (p <= 0.02f) continue;
            int x = w / 2 - 80, y = h / 2 - 32 + i * 23;
            g.pose().pushMatrix();
            g.pose().translate(Motion.reduced() ? 0f : (in - 1f) * 60f, 0f);
            Kit.strip(g, x, y, 160, 19, t.rgb(), p, 9);
            Teams.emblem(g, t.id(), "", x + 3, y + 1, 16, false, p);
            Type.on(g, Type.title(t.name()), x + 23, y + 6, Ink.a(p, Ink.textOn(t.rgb())), t.rgb(), Type.LEFT);
            long coins = Math.round((1842 - i * 230) * (Motion.reduced() ? 1f : Motion.out(Motion.progress(now, began, 500 + i * 90L, 1100))));
            Type.on(g, Type.title(Type.number(coins)), x + 146, y + 6, Ink.a(p, Ink.textOn(t.rgb())), t.rgb(), Type.RIGHT);
            g.pose().popMatrix();
        }
    }

    // ---- spectating, streaming, replays, sound ----

    /** Who comes next, per order: index into the row of six, which stands in order of teams (two teammates first). */
    private static final int[][] ORDER = {{1, 4, 0, 2, 3, 5}, {0, 1, 2, 3, 4, 5}, {3, 0, 5, 1, 4, 2}};
    private static final int[] PLACES = {2, 4, 6, 1, 5, 3};
    private static final String[] SIDES = {"red", "blue", "lime", "orange", "blue", "pink"};

    private void spectate(GuiGraphics g, float a, long now) {
        float bar = on("spectatorBar", CrownConfig.spectatorBar.get()) * a;
        int step = (int) ((now - sceneAt) / 1500 % 6);
        int at = ORDER[Math.floorMod(CrownConfig.spectateOrder.get(), ORDER.length)][step];
        int gap = 36, x = w / 2 - gap * 3 + 5;
        float pointer = glide("pointer", at);
        for (int i = 0; i < 6; i++) {
            int rgb = Teams.look(SIDES[i]).rgb();
            float near = Ink.clamp01(1f - Math.abs(pointer - i));
            g.pose().pushMatrix();
            g.pose().translate(0f, Motion.reduced() ? 0f : -4f * near);
            Heads.framed(g, FACES[i], NAMES[i], x + i * gap, 34, 24, rgb, false, a * (0.6f + 0.4f * near));
            Type.on(g, Type.title(Type.ordinal(PLACES[i])), x + i * gap + 13, 64, Ink.a(a * (0.6f + 0.4f * near), Ink.CREAM), Ink.NIGHT, Type.CENTER);
            g.pose().popMatrix();
        }
        g.pose().pushMatrix();
        g.pose().translate(x + pointer * gap + 7, 18);
        Kit.diamond(g, 0, 0, 13, a);
        g.pose().popMatrix();
        if (bar <= 0.02f) return;
        int rgb = Teams.look(SIDES[at]).rgb();
        g.pose().pushMatrix();
        g.pose().translate(w / 2f - 78, h - 38 + (Motion.reduced() ? 0f : (1f - bar) * 14f));
        Kit.panel(g, 0, 0, 156, 28, rgb, bar, 4, Kit.DIAGONAL, true);
        Icon.large(g, "arrow_left", 5, 6, bar);
        Icon.large(g, "arrow_right", 135, 6, bar);
        Heads.framed(g, FACES[at], NAMES[at], 28, 5, 16, rgb, false, bar);
        Type.on(g, Type.title(NAMES[at]), 52, 6, Ink.a(bar, Ink.textOn(rgb)), rgb, Type.LEFT);
        Type.on(g, Type.body("6 still in"), 52, 16, Ink.a(bar, Ink.textOn(rgb)), rgb, Type.LEFT);
        g.pose().popMatrix();
    }

    private void stream(GuiGraphics g, float a) {
        boolean mode = CrownConfig.streamer.get();
        float names = on("names", mode && CrownConfig.streamerNames.get());
        float scores = on("scores", mode && CrownConfig.streamerScores.get());
        float server = on("server", mode && CrownConfig.streamerServer.get());
        int x = w / 2 - 92;
        for (int i = 0; i < 4; i++) {
            Teams.Look t = Teams.look(TEAMS[i]);
            int y = 12 + i * 22, ink = Ink.textOn(t.rgb());
            Kit.strip(g, x, y, 184, 19, t.rgb(), a, 9);
            Heads.framed(g, FACES[i], NAMES[i], x + 2, y + 1, 16, t.rgb(), false, a);
            swap(g, Type.title(NAMES[i]), Type.title(Character.toUpperCase(TEAMS[i].charAt(0)) + TEAMS[i].substring(1) + " 1"), names, x + 24, y + 6, ink, t.rgb(), a, Type.LEFT);
            cover(g, Type.number(1842 - i * 230L), x + 168, y + 5, 46, t.rgb(), scores, a, ink);
        }
        Kit.panel(g, x, 104, 184, 22, Ink.NIGHT, a);
        Icon.draw(g, "website", x + 6, 110, a);
        Type.on(g, Type.body("Address"), x + 19, 111, Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        cover(g, "play.example.net", x + 176, 110, 112, Ink.NIGHT, server, a, Ink.CREAM);
    }

    private static void swap(GuiGraphics g, net.minecraft.network.chat.Component from, net.minecraft.network.chat.Component to, float t,
                             int x, int y, int ink, int surface, float a, int align) {
        Type.on(g, from, x, y, Ink.a(a * Ink.clamp01(1f - 2f * t), ink), surface, align);
        Type.on(g, to, x, y, Ink.a(a * Ink.clamp01(2f * t - 1f), ink), surface, align);
    }

    /** Right-aligned words with a lid that slides over them. */
    private static void cover(GuiGraphics g, String words, int right, int y, int lid, int surface, float covered, float a, int ink) {
        Type.on(g, Type.title(words), right, y + 1, Ink.a(a * (1f - covered), ink), surface, Type.RIGHT);
        int lw = Math.round(lid * covered);
        if (lw > 3) Kit.cut(g, right - lw + 2, y - 1, lw, 11, 2, Kit.DIAGONAL, Ink.a(a, Ink.dark(surface, 0.55f)), Ink.a(a, Ink.dark(surface, 0.45f)));
    }

    /** A shelf with one tile per kept replay. */
    private void replays(GuiGraphics g, float a) {
        float recording = on("recordReplays", CrownConfig.recordReplays.get());
        float keep = glide("replayKeep", CrownConfig.replayKeep.get());
        float dense = on("dense", CrownConfig.replayKeep.get() > 40);
        shelf(g, 10, 26, Math.min(40f, keep), recording, a * (1f - dense), true);
        shelf(g, 20, 10, keep, recording, a * dense, false);
        Icon.sized(g, "film", 10, h - 27, 16, a);
        if (recording > 0.5f) {
            String n = Integer.toString(Math.round(keep));
            Type.gold(g, n, 32, h - 28, 2, a, Type.LEFT);
            Type.on(g, Type.title("replays on this computer"), 38 + Type.width(Type.title(n)) * 2, h - 21, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        } else {
            Type.on(g, Type.title("Not recording"), 32, h - 22, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        }
    }

    private void shelf(GuiGraphics g, int cols, int th, float count, float recording, float a, boolean icons) {
        if (a <= 0.02f) return;
        int tw = (w - 20) / cols, left = (w - cols * tw) / 2;
        for (int i = 0; i < Math.ceil(count); i++) {
            Games.Game game = Games.ALL.get(i * 7 % Games.ALL.size());
            float p = a * Ink.clamp01(count - i);
            int x = left + i % cols * tw, y = 10 + i / cols * th;
            int rgb = Ink.mix(Ink.dark(Ink.NIGHT, 0.2f), game.rgb(), recording);
            Draw.rect(g, x, y, tw - 1, th - 1, Ink.a(p, Ink.light(rgb, 0.12f)), Ink.a(p, Ink.dark(rgb, 0.15f)));
            Draw.rect(g, x, y, tw - 1, 1, Ink.a(p, Ink.light(rgb, 0.4f)));
            if (icons) game.drawIcon(g, x + (tw - 1 - 16) / 2f, y + (th - 1 - 16) / 2f, 16, p * (0.3f + 0.7f * recording));
        }
    }

    private void sound(GuiGraphics g, float a, long now) {
        bars(g, w / 2 - 104, "gear", "Menus", glide("uiVolume", CrownConfig.uiVolume.get()), focus.equals("uiVolume"), Ink.BRIGHT, a, now);
        bars(g, w / 2 + 8, "trophy", "Event", glide("eventVolume", CrownConfig.eventVolume.get()), focus.equals("eventVolume"), Ink.GOLD, a, now);
    }

    /** Ten rising bars; the lit ones hop once when the volume was just changed. */
    private void bars(GuiGraphics g, int x, String icon, String word, float volume, boolean picked, int colour, float a, long now) {
        float hop = picked && !Motion.reduced() ? 1f - Motion.progress(now, pokedAt, 0, 420) : 0f;
        int base = h - 38;
        for (int i = 0; i < 10; i++) {
            float lit = Ink.clamp01(volume * 10f - i);
            float tall = 10 + i * 6 + hop * lit * 4f;
            int rgb = Ink.mix(Ink.dark(Ink.NIGHT, 0.1f), Ink.dark(colour, 0.3f - i * 0.033f), lit);
            Draw.rect(g, x + i * 10, base - tall, 8, tall, Ink.a(a, Ink.light(rgb, 0.12f)), Ink.a(a, Ink.dark(rgb, 0.12f)));
        }
        Icon.large(g, icon, x, base + 8, a);
        Type.on(g, Type.title(word), x + 21, base + 12, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        Type.on(g, Type.title(Math.round(volume * 100) + "%"), x + 98, base + 12, Ink.a(a, Ink.GOLD), Ink.NIGHT, Type.RIGHT);
    }
}
