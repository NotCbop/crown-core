package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Random;

/**
 * Rocket Spleef Rush: the chain of islands you flee along, seen from the side, and how many are still flying. The keys
 * are described in the plugin's {@code RocketSpleefCollector}. Rockets and wings are not here: the server's action bar
 * has them.
 */
public final class RocketSpleefHud extends GameHud {

    /** The purple of the game's logo; the pink islands stand out on it. */
    private static final int SKY = 0x3C2067;
    private static final int GROUND = Ink.dark(SKY, 0.34f);

    private float demoBefore = Float.MAX_VALUE;
    private float demoSkip;
    private boolean demoAtEnd;

    public RocketSpleefHud() {
        super("rsr");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Record());
        Scenes.add("hud.rsr.end", "Rocket Spleef Rush between rounds", () -> {
            demoAtEnd = true;
            Demo.start("rsr");
        });
        return List.of(new Islands());
    }

    /** Hands in how far along the chain you got, once you are out or the round is over. */
    private final class Record implements CrownState.Listener {
        private int reached;

        @Override
        public void onGame(GameData was, GameData now) {
            if (!game.equals(now.id()) || Demo.active()) {
                reached = 0;
                return;
            }
            CrownState.Player me = CrownState.me();
            boolean flying = now.all().s("s", "").equals("live") && me != null && me.status() == CrownState.Status.ALIVE;
            if (flying) {
                reached = now.all().i("n", reached);
            } else if (reached > 0) {
                PersonalBests.report(game, "islands", "Furthest island", reached, false);
                reached = 0;
            }
        }

        @Override
        public void onClear() {
            reached = 0;
        }
    }

    private final class Islands extends Piece {
        private static final int W = 170, H = 85, SKY_TOP = 5, BAND = 62;

        private final RocketSpleefCourse course = new RocketSpleefCourse();
        private final RocketSpleefCrowd crowd = new RocketSpleefCrowd();
        private final RocketSpleefRounds rounds = new RocketSpleefRounds();
        private final Motion.Glide flying = new Motion.Glide(600f);
        private final Motion.Glide plate = new Motion.Glide(420f);
        private final Motion.Glide warned = new Motion.Glide(300f, 0f);
        private GameData seen = GameData.EMPTY;
        private boolean live;
        private String title = "";
        private long titleAt;

        Islands() {
            super("islands", "Islands");
        }

        @Override
        public int width() {
            return W;
        }

        @Override
        public int height() {
            return H;
        }

        /** The server's rocket and wing meters are 285 wide above the hotbar; in a small window the panel goes above them. */
        @Override
        public int bottomMargin() {
            return clearOf(143, 74, W);
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            if (seen != data() && game.equals(data().id())) read(data(), now);
            // One picture leaves before the other arrives; on top of each other they are a mess.
            float turn = flying.to(live ? 1f : 0f), f = Ink.clamp01(turn * 2f - 1f), r = Ink.clamp01(1f - turn * 2f);
            Kit.panel(g, 0, SKY_TOP, W, H - SKY_TOP, SKY, alpha);
            Draw.clip(g, 1, SKY_TOP + 1, W - 2, BAND - SKY_TOP - 1);
            if (f > 0.02f) course.draw(g, W, alpha * f, SKY, now);
            if (r > 0.02f) rounds.draw(g, W, alpha * r, SKY, now);
            Draw.unclip(g);
            Kit.cut(g, 1, BAND, W - 2, H - BAND - 2, 2, Kit.BL, Ink.a(alpha, GROUND), Ink.a(alpha, GROUND));
            if (f > 0.02f) crowd.draw(g, 8, BAND + 3, W - 16, alpha * f, GROUND);
            if (r > 0.02f) rounds.line(g, W, BAND + 2, alpha * r, GROUND);
            head(g, alpha, f, now);
        }

        private void read(GameData data, long now) {
            boolean flies = data.all().s("s", "").equals("live");
            if (flies && !live) {
                course.clear();
                crowd.clear();
            }
            seen = data;
            live = flies;
            if (live) course.update(data, now);
            rounds.update(data, now);
            String t = !live || course.newest() == 0 ? "Round " + rounds.round() + " of 3" : course.last() ? "Last island" : "Island " + course.newest();
            if (!t.equals(title)) {
                title = t;
                titleAt = now;
            }
        }

        private void head(GuiGraphics g, float alpha, float f, long now) {
            int w = Math.round(plate.to(Type.width(Type.title(title)) + 18));
            float glint = now - titleAt < 700 && !Motion.reduced() ? (now - titleAt) / 700f : -1f;
            Kit.plate(g, 7, 0, w, 15, alpha, Kit.BOTTOM, glint);
            Draw.clip(g, 9, 0, w - 4, 15);
            Kit.plateText(g, Type.title(title), 16, 3, alpha, Type.LEFT);
            Draw.unclip(g);
            Games.of(game).drawIcon(g, W - 16, 0, 16, alpha);
            float warn = alpha * f * warned.to(live && course.leftBehind() ? 1f : 0f);
            if (warn > 0.02f) Type.on(g, Type.title("Time to fly"), W - 20, 10, Ink.a(warn, Ink.WARN), SKY, Type.RIGHT);
        }
    }

    // ---- demo ----

    private static final float FLIGHT = 7f, LIVE = 3 * FLIGHT, BREAK = LIVE + 5f, LOOP = BREAK + 5f;

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < demoBefore) {
            demoSkip = demoAtEnd ? LIVE : 0f;
            demoAtEnd = false;
        }
        demoBefore = t;
        float u = (t + demoSkip) % LOOP;
        String stage = u < LIVE ? "live" : u < BREAK ? "break" : "wait";
        g.addProperty("s", stage);
        g.addProperty("tot", 40);
        JsonArray maps = new JsonArray();
        maps.add("Classic");
        maps.add("Construction");
        if (stage.equals("wait")) maps.add("Santorini");
        g.add("m", maps);
        for (int i = 0; i < Demo.roster().size(); i++) {
            Demo.Member m = Demo.roster().get(i);
            JsonObject own = players.getAsJsonObject(m.id.toString());
            if (own == null) continue;
            demoPlayer(own, m, i, u);
        }
        if (stage.equals("live")) demoIslands(g, u, t);
    }

    /** Players go out in a mixed order; you and one teammate stay to the end. */
    private static void demoPlayer(JsonObject own, Demo.Member m, int i, float u) {
        boolean mine = m.team.equals("blue");
        int seat = i % 4, rank = mine && seat < 2 ? seat : 2 + (i * 17 + 5) % 40;
        m.status = u > LIVE || rank < Math.max(4, 40 - u * 2f) ? "alive" : "out";
        JsonArray places = new JsonArray();
        places.add(1 + (rank * 7 + 13) % 40);
        places.add(Math.min(40, 1 + rank));
        own.add("pl", places);
        if (!mine) return;
        int island = 4 + (int) (Math.min(u, LIVE - 0.1f) / FLIGHT);
        float v = u % FLIGHT, leave = 0.9f + seat * 0.5f;
        float flight = Motion.smooth(Ink.clamp01((v - leave) / 1.6f));
        double stroll = Math.sin(u * 0.9 + seat * 1.7) * 0.12 + (seat - 1.5) * 0.09;
        own.addProperty("at", island - 1 + flight + stroll);
    }

    private static void demoIslands(JsonObject g, float u, float t) {
        int n = 4 + (int) (u / FLIGHT);
        float v = u % FLIGHT;
        boolean last = n == 6;
        long clock = 120_000L - (long) (t * 1000f) % 120_000L;
        g.addProperty("n", n);
        if (last) g.addProperty("last", true);
        else if (v < FLIGHT - 3.5f) g.addProperty("due", clock - Math.round((FLIGHT - 3.5f - v) * 1000f));
        JsonArray list = new JsonArray();
        list.add(demoIsland(n - 1, Math.round(9 - Math.max(0f, v - 2.5f) * 5f), false));
        list.add(demoIsland(n, Math.round(20 - v * 1.55f), false));
        if (!last && v >= FLIGHT - 3.5f) list.add(demoIsland(n + 1, 20, true));
        g.add("is", list);
    }

    private static JsonObject demoIsland(int id, int left, boolean outline) {
        JsonObject o = new JsonObject();
        o.addProperty("i", id);
        if (outline) o.addProperty("p", true);
        if (left < 20) o.addProperty("r", Math.max(0, left));
        JsonArray box = new JsonArray();
        for (int v : new int[]{id * 60, 140, 0, id * 60 + 30, 155, 30}) box.add(v);
        o.add("b", box);
        return o;
    }
}
