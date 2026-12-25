package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.recap.RecapData.TeamLine;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The sequence itself, 14 seconds over the live world: one band across the whole screen, edged with the game's checker
 * strip. The logo stands at its left all the time while the right side tells the story: your team's place, the standings
 * sorting themselves, your own numbers. The band breathes with what it holds and finally folds into the results tab.
 */
final class RecapShow extends HudPiece {

    private static final long OPEN = 750, GROW = 750, FOLD = 700, LEAVE = 240;
    private static final long TITLE = 3700, STANDINGS = 6200, MINE = 3700;
    /** When the coins start running within the standings beat, and for how long. */
    private static final long COUNT_AT = 1100, COUNT = 3300;
    private static final int LOGO_W = 124, LOGO_H = 76, STRIP = 6;
    /** Clear of the server's boss bars above and the hotbar below. */
    private static final int TOP_ROOM = 42, BOTTOM_ROOM = 28;

    private enum Beat { TITLE, STANDINGS, MINE }

    private RecapData data;
    private Runnable after = () -> {};
    private Ladder ladder = new Ladder();
    private long startedAt;
    private long standingsAt, mineAt, foldAt;
    private int placeHeard;
    private int ticksHeard;
    private int cues;
    private boolean handedOver;

    RecapShow() {
        super("recap", "Results after a game");
    }

    void play(RecapData d, Runnable whenOver) {
        data = d;
        after = whenOver;
        ladder = new Ladder();
        startedAt = Motion.now();
        boolean scores = !d.covered();
        standingsAt = TITLE;
        mineAt = scores ? TITLE + STANDINGS : TITLE;
        foldAt = mineAt + (MyNumbers.worthShowing(d) ? MINE : 0);
        placeHeard = ticksHeard = cues = 0;
        handedOver = false;
    }

    void skip() {
        startedAt = Math.min(startedAt, Motion.now() - foldAt);
    }

    void stop() {
        data = null;
    }

    /** By the clock: with the HUD switched off nothing is drawn, and it must end all the same. */
    boolean playing() {
        return data != null && Motion.now() - startedAt <= foldAt + FOLD;
    }

    float covering() {
        if (data == null) return 0f;
        long now = Motion.now();
        return part(now, 0, 600) * (1f - Motion.inOut(Motion.progress(now, startedAt + foldAt + 250, 0, 450)));
    }

    // ---- HUD piece: it places itself ----

    @Override
    public int width() {
        return 0;
    }

    @Override
    public int height() {
        return 0;
    }

    @Override
    public boolean movable() {
        return false;
    }

    /** Not behind the pause menu or another page of ours, where it would shine through as a second table. */
    @Override
    public boolean wanted() {
        return data != null && !(Minecraft.getInstance().screen instanceof CrownScreen);
    }

    @Override
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        // A full-width band would cover everything else in the editor, and there is nothing to place.
    }

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        if (data == null) return;
        // The tab slides in under the last of the band, so one becomes the other.
        if (now - startedAt > foldAt + FOLD - 260 && !handedOver) {
            handedOver = true;
            after.run();
        }
        if (now - startedAt > foldAt + FOLD) {
            data = null;
            return;
        }
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().identity();
        float k = zoom();
        g.pose().scale(k, k);
        try {
            band(g, now, new Stage((int) Math.ceil(g.guiWidth() / k), (int) Math.ceil(g.guiHeight() / k), data), k);
        } finally {
            g.pose().popMatrix();
        }
    }

    /** On a small GUI scale the band is drawn in larger whole pixels, or its story would huddle in the middle of the screen. */
    private static float zoom() {
        var window = Minecraft.getInstance().getWindow();
        int gui = window.getGuiScale();
        int fits = Math.min(Math.round(window.getHeight() / 360f), window.getWidth() / 560);
        return (float) Math.max(gui, fits) / gui;
    }

    // ---- layout ----

    /** Where things stand; the same for all beats except the band's height. */
    private record Stage(int w, int h, int left, int logoW, int right, int rightW, int titleH, int standingsH, int mineH, int middle, int pitch) {
        Stage(int w, int h, RecapData d) {
            this(w, h, Math.min(w - 32, 500), h - TOP_ROOM - BOTTOM_ROOM, Math.max(1, d.teams().size()));
        }

        private Stage(int w, int h, int content, int room, int rows) {
            this(w, h, content, room, content >= 330 ? LOGO_W + 14 : 0, Math.max(11, Math.min(16, (room - 2 * STRIP - 12) / rows)), rows);
        }

        private Stage(int w, int h, int content, int room, int logo, int pitch, int rows) {
            this(w, h, (w - content) / 2, logo, (w - content) / 2 + logo, content - logo, 92, Math.max(96, Math.min(room, rows * pitch + 2 * STRIP + 12)),
                    Math.min(room, 134), middle(h, room, rows * pitch), pitch);
        }

        /** A little above the centre of the screen, as long as the tallest beat stays under the boss bars. */
        private static int middle(int h, int room, int rows) {
            int tallest = Math.max(96, Math.min(room, rows + 2 * STRIP + 12));
            return Math.max(TOP_ROOM + tallest / 2, Math.round(h * 0.43f));
        }

        int wedge() {
            return right + rightW - Math.min(118, rightW * 2 / 5);
        }

        /** Narrower than {@link #wedge()}: a player's coins are a shorter word than a team's place. */
        int numberWedge() {
            return right + rightW - Math.min(104, rightW * 3 / 10);
        }
    }

    /** Eased 0..1 of something that starts {@code at} ms into the sequence. */
    private float part(long now, long at, long duration) {
        return Motion.out(Motion.progress(now, startedAt + at, 0, duration));
    }

    /** The same for the n-th of a row of things. */
    private float part(long now, long at, long duration, int n) {
        return part(now, at + (Motion.reduced() ? 0 : n * 55L), duration);
    }

    /** How present a beat is: fades out just before the next one. */
    private float beat(long now, long from, long until) {
        if (now - startedAt < from) return 0f;
        return 1f - Motion.smooth(Motion.progress(now, startedAt + until - LEAVE, 0, LEAVE));
    }

    private float bandHeight(Stage s, long now) {
        float h = s.titleH;
        if (mineAt > standingsAt) h = Motion.lerp(h, s.standingsH, Motion.inOut(Motion.progress(now, startedAt + standingsAt - 200, 0, GROW)));
        if (foldAt > mineAt) h = Motion.lerp(h, s.mineH, Motion.inOut(Motion.progress(now, startedAt + mineAt - 200, 0, GROW)));
        return h;
    }

    // ---- drawing ----

    /** @param k size of the band's units in GUI pixels; the tab it folds into is placed in GUI pixels */
    private void band(GuiGraphics g, long now, Stage s, float k) {
        float open = part(now, 0, OPEN);
        float fold = Motion.inOut(Motion.progress(now, startedAt + foldAt, 0, FOLD));
        RecapTab tab = Recap.tab();
        float h = bandHeight(s, now), y = s.middle - h / 2f;
        float tabScale = Hud.scale(tab) / k;
        y = Motion.lerp(y, Hud.top(tab, g.guiHeight()) / k, fold);
        h = Motion.lerp(h, tab.height() * tabScale, fold);
        float x0 = Hud.left(tab, g.guiWidth()) / k * fold;
        float x1 = Motion.reduced() ? s.w : (s.w + s.standingsH) * open;
        x1 = Motion.lerp(x1, x0 + tab.width() * tabScale, fold);
        float fade = Motion.reduced() ? open * (1f - fold) : 1f - Motion.progress(now, startedAt + foldAt + FOLD - 120, 0, 120);
        surface(g, now, s.w, x0, x1, y, h, fade, fold);
        if (fold > 0f) {
            if (data.info() != null) data.info().drawIcon(g, x0 + 5f * tabScale, y + h / 2f - 8f * tabScale, 16 * tabScale, fade * fold);
            return;
        }

        Draw.clip(g, 0, 0, Math.round(Math.min(s.w, x1)), s.h);
        float right = part(now, 250, 900);
        if (now - startedAt < standingsAt) title(g, now, s, y, h, beat(now, 0, standingsAt));
        if (mineAt > standingsAt && now - startedAt >= standingsAt && now - startedAt < mineAt) standings(g, now, s, y, h);
        if (foldAt > mineAt && now - startedAt >= mineAt) {
            float a = beat(now, mineAt, foldAt);
            MyNumbers.draw(g, data, new MyNumbers.Box(s.right, s.rightW, s.numberWedge(), s.w, y, h), a, n -> part(now, mineAt + 150, 650, n),
                    count(now, mineAt + 500, 1000));
            cue(now, 3, mineAt + 500, data.me() != null && !data.me().best().isEmpty() ? "moment_personal_best" : "coins_land");
        }
        logo(g, now, s, y, h, right * beat(now, 0, foldAt));
        Draw.unclip(g);
        hint(g, now, s, y + h);
    }

    /** Night enamel with the game's checker along both long edges; the leading edge leans like every cut of the kit. */
    private void surface(GuiGraphics g, long now, int w, float x0, float x1, float y, float h, float alpha, float fold) {
        float lean = Motion.reduced() ? 0f : h * 0.5f * (1f - fold);
        int top = Ink.a(alpha, Ink.light(Ink.NIGHT, 0.05f)), bottom = Ink.a(alpha, Ink.INK);
        Draw.quad(g, x0, y, top, x0, y + h, bottom, x1 - lean, y + h, bottom, x1, y, top);
        if (x1 > w * 0.9f && fold == 0f) Kit.facets(g, 0, y, w, h, Ink.NIGHT, alpha * 0.55f, 0, Kit.NONE);
        Games.Game game = data.info();
        if (game == null) return;
        int strip = Math.round(STRIP * (1f - fold * 0.8f));
        int from = Math.round(x0), width = Math.round(Math.min(w, x1)) - from;
        float scroll = Motion.reduced() ? 0f : (now - startedAt) / 160f;
        g.pose().pushMatrix();
        g.pose().translate(0f, y);
        game.drawChecker(g, from, 0, width, strip, scroll, alpha);
        g.pose().translate(0f, h - strip);
        game.drawChecker(g, from, 0, Math.max(0, Math.round(Math.min(w, x1 - lean)) - from), strip, -scroll, alpha);
        g.pose().popMatrix();
    }

    private void logo(GuiGraphics g, long now, Stage s, float y, float h, float alpha) {
        Games.Game game = data.info();
        if (s.logoW == 0 || game == null) return;
        // From the second beat on the logo makes room for the lines under it.
        float notes = Motion.inOut(Motion.progress(now, startedAt + standingsAt - 200, 0, GROW));
        String below = data.multiplier();
        float block = below.isEmpty() ? 14f : 25f;
        float ly = Math.round((y + (h - LOGO_H - block * notes) / 2f) * 2f) / 2f;
        g.pose().pushMatrix();
        g.pose().translate(s.left - (Motion.reduced() ? 0f : (1f - part(now, 250, 1000)) * 30f), ly);
        game.drawLogo(g, 0, 0, LOGO_W, LOGO_H, alpha);
        float a = alpha * notes;
        if (data.num() > 0 && data.of() > 0) {
            Type.on(g, Type.title("Game " + data.num() + " of " + data.of()), LOGO_W / 2f, LOGO_H + 5, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.CENTER);
        }
        Type.on(g, Type.body(below), LOGO_W / 2f, LOGO_H + 16, Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.CENTER);
        g.pose().popMatrix();
    }

    /** A leaning field in a team's colour that holds the one big number at the right. */
    static void wedge(GuiGraphics g, float x, float screenW, float y, float h, int rgb, float in, float alpha) {
        float top = y + STRIP, bottom = y + h - STRIP, lean = (bottom - top) * 0.45f;
        float dx = Motion.reduced() ? 0f : (1f - in) * 60f;
        int a = Ink.a(alpha, Ink.light(rgb, 0.04f)), b = Ink.a(alpha, Ink.dark(rgb, 0.22f));
        Draw.quad(g, x + lean + dx, top, a, x + dx, bottom, b, screenW, bottom, b, screenW, top, a);
        int glint = Ink.a(alpha * 0.20f, Ink.light(rgb, 0.7f));
        Draw.quad(g, glint, x + lean + dx + 8, top, x + dx + 8, bottom, x + dx + 22, bottom, x + lean + dx + 22, top);
    }

    private void title(GuiGraphics g, long now, Stage s, float y, float h, float alpha) {
        TeamLine mine = data.myTeam();
        boolean covered = data.covered();
        TeamLine shown = covered ? null : mine != null ? mine : data.winner();
        float in = part(now, 700, 800), a = alpha * in;
        float x = s.right - (Motion.reduced() ? 0f : (1f - in) * 18f);
        if (shown == null) {
            int room = s.rightW;
            String head = data.hold() ? "Scores are hidden" : data.gameName();
            heading(g, head, x, y + h / 2f - 17, room, a);
            Type.on(g, Type.body(data.hold() ? "until the final" : "is over"), x, y + h / 2f + 8, Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
            cue(now, 1, 700, "title");
            return;
        }
        int place = data.gamePlace(shown);
        float big = part(now, 1100, 700);
        wedge(g, s.wedge(), s.w, y, h, shown.rgb(), part(now, 900, 900), alpha * part(now, 900, 500));
        float middle = (s.wedge() + (h - 12) * 0.22f + Math.min(s.w, s.right + s.rightW + 16)) / 2f;
        Type.gold(g, Type.ordinal(place), middle + (Motion.reduced() ? 0f : (1f - big) * 24f), y + h / 2f - 17, 4, alpha * big, Type.CENTER);
        cue(now, 1, 1100, place == 1 ? "place_first" : "place_reveal");

        int room = Math.round(s.wedge() - s.right - 4);
        shown.emblem(g, x, y + h / 2f - 34, 32, a);
        heading(g, shown.name(), x, y + h / 2f + 1, room, a);
        float ly = y + h / 2f + 22;
        if (mine == null) {
            Type.on(g, Type.body("won " + data.gameName()), x, ly, Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
            return;
        }
        long coins = Math.round(shown.coins() * (double) count(now, 1200, 1100));
        Icon.draw(g, "coin", x, ly - 1, a);
        Component got = Type.title(Type.number(coins));
        Type.on(g, got, x + 12, ly, Ink.a(a, Ink.GOLD), Ink.NIGHT, Type.LEFT);
        TeamLine winner = data.winner();
        if (place > 1 && winner != null) {
            int used = 12 + Type.width(Type.title(Type.number(shown.coins()))) + 8;
            float w = part(now, 2000, 500) * alpha;
            Component by = Type.fit("won by " + winner.name(), net.minecraft.network.chat.FontDescription.DEFAULT, room - used);
            Type.on(g, by, x + used, ly, Ink.a(w, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        }
    }

    /** Twice the size when it fits, so long seasonal team names still stay whole. */
    static void heading(GuiGraphics g, String text, float x, float y, int room, float alpha) {
        Component c = Type.title(text);
        if (Type.width(c) * 2 <= room) Type.draw(g, c, x, y, 2f, Ink.a(alpha, Ink.WHITE), Ink.shadowOn(Ink.NIGHT), Type.LEFT);
        else Type.on(g, Type.fit(text, Type.TITLE, room), x, y + 5, Ink.a(alpha, Ink.WHITE), Ink.NIGHT, Type.LEFT);
    }

    private void standings(GuiGraphics g, long now, Stage s, float y, float h) {
        float alpha = beat(now, standingsAt, mineAt);
        float p = count(now, standingsAt + COUNT_AT, COUNT);
        double max = 1;
        for (TeamLine t : data.teams()) max = Math.max(max, t.total());
        int rowH = s.pitch - 2;
        int rows = data.teams().size() * s.pitch - 2;
        String mine = data.me() == null ? "" : data.me().team();
        // The band is still growing while the first rows arrive.
        Draw.clip(g, 0, Math.round(y) + STRIP, s.w, Math.round(h) - 2 * STRIP);
        g.pose().pushMatrix();
        g.pose().translate(0f, Math.round(y + (h - rows) / 2f));
        ladder.draw(g, data.teams(), mine, t -> t.before() + t.coins() * (double) p, max, s.right, 0, s.rightW, rowH, s.pitch, alpha,
                i -> part(now, standingsAt + 150, 600, i), true);
        g.pose().popMatrix();
        Draw.unclip(g);
        listen(now, p);
    }

    /** 0..1 with a soft start and end; numbers are simply there in reduced motion. */
    private float count(long now, long at, long duration) {
        return Motion.reduced() ? 1f : Motion.smooth(Motion.progress(now, startedAt + at, 0, duration));
    }

    // ---- sound ----

    /** The race is audible: a tick while the coins run, a chime whenever your team passes another or is passed. */
    private void listen(long now, float p) {
        int step = p <= 0f || p >= 1f ? 0 : (int) ((now - startedAt) / 110);
        if (step != 0 && step != ticksHeard) Sfx.event("coin_tick", 0.9f + p * 0.4f);
        ticksHeard = step;
        int place = ladder.myPlace();
        if (placeHeard > 0 && place != placeHeard && p > 0f) Sfx.event(place < placeHeard ? "overtake" : "overtaken");
        placeHeard = place;
        cue(now, 2, standingsAt + COUNT_AT + COUNT, "coins_land");
    }

    /** Plays a sound once when its moment comes. */
    private void cue(long now, int n, long at, String sound) {
        if ((cues & 1 << n) != 0 || now - startedAt < at) return;
        cues |= 1 << n;
        Sfx.event(sound);
    }

    /** Hangs from the band's lower edge; which key skips is the player's own choice. */
    private void hint(GuiGraphics g, long now, Stage s, float bottom) {
        float in = part(now, 1500, 500) * beat(now, 0, foldAt);
        if (in <= 0.02f) return;
        Component text = Type.body(Recap.key.getTranslatedKeyMessage().getString() + " to skip");
        int w = Type.width(text) + 16;
        g.pose().pushMatrix();
        g.pose().translate(s.right + s.rightW - w, bottom - (Motion.reduced() ? 0f : (1f - in) * 8f));
        Kit.cut(g, 0, 0, w, 14, 3, Kit.BOTTOM, Ink.a(in, Ink.INK), Ink.a(in, Ink.INK));
        Type.on(g, text, 8, 3, Ink.a(in, Ink.quietOn(Ink.NIGHT)), Ink.INK, Type.LEFT);
        g.pose().popMatrix();
    }
}
