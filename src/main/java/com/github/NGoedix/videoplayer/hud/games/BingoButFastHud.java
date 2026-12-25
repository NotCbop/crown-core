package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Random;

/** Bingo But Fast: your team's card. */
public final class BingoButFastHud extends GameHud {

    /** Item, task and amount ("h" = a stack to collect) of a real card, for the demo. */
    private static final String[] DEMO_CARD = {
            "goat_horn|Obtain a Goat Horn", "cave_spider_spawn_egg|Kill a Cave Spider", "honey_bottle|1x Honey Bottle",
            "glow_ink_sac|1x Glow Ink Sac", "nautilus_shell|1x Nautilus Shell",
            "cobblestone|16x Cobblestone|16h", "drowned_spawn_egg|Kill a Drowned", "spyglass|Craft a Spyglass",
            "white_bed|Craft a Bed", "birch_log|1x Birch Log",
            "melon_slice|Eat a Melon Slice", "bow|Craft a Bow", "shield|Craft a Shield",
            "dirt|Place 32x Dirt|32", "trial_key|1x Trial Key",
            "fishing_rod|Catch a Fish with a Fishing Rod", "gravel|Break 16x Gravel|16", "creeper_spawn_egg|Kill a Creeper",
            "diamond_chestplate|1x Diamond Chestplate", "prismarine_shard|16x Prismarine Shards|16h",
            "bone_meal|Grow a Plant with Bone Meal", "sand|Break 16x Sand|16", "note_block|Craft a Note Block",
            "coal|16x Coal|16h", "zombie_spawn_egg|Kill 5 Zombies|5"};
    /** The order the demo team works in: a row, a diagonal, then the rest. */
    private static final int[] DEMO_ORDER = {12, 11, 6, 10, 14, 13, 0, 18, 24, 8, 16, 17, 5, 9, 7, 20, 2, 22, 1, 3};
    private static final float DEMO_DEAL = 2f, DEMO_STEP = 1.4f, DEMO_LOOP = 34f;

    /** Seconds the demo is ahead, so that a scene can start late in the game. */
    private static float demoAhead;

    public BingoButFastHud() {
        super("bbf");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Record());
        Scenes.add("hud.bbf.end", "Bingo But Fast, late in the game", () -> demo(24f, false));
        Scenes.add("hud.bbf.watch", "Bingo But Fast, as a spectator", () -> demo(14f, true));
        return List.of(new Card());
    }

    private final class Card extends Piece {

        private final BingoButFastPiece picture = new BingoButFastPiece();

        private Card() {
            super("card", "Bingo card");
        }

        @Override
        public int width() {
            return BingoButFastPiece.WIDTH;
        }

        @Override
        public int height() {
            return BingoButFastPiece.HEIGHT;
        }

        /** On narrow windows the card would reach the hotbar, so it moves up above the hunger bar there. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public boolean wanted() {
            return super.wanted() && !picture.blank(data());
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            picture.render(g, data(), alpha, now);
        }
    }

    /** Hands in your number of tiles once the game is over. */
    private final class Record implements CrownState.Listener {
        @Override
        public void onEvent(CrownState.Event was, CrownState.Event now) {
            if (Demo.active() || !game.equals(was.game()) || was.phase() != CrownState.Phase.LIVE || now.phase() != CrownState.Phase.RESULTS) return;
            GameData data = CrownState.game();
            int tiles = game.equals(data.id()) ? data.me().i("n", 0) : 0;
            if (tiles > 0) PersonalBests.report(game, "tiles", "Most tiles stamped", tiles, false);
        }
    }

    // ---- demo ----

    private static void demo(float ahead, boolean spectator) {
        Demo.start("bbf");
        demoAhead = ahead;
        if (spectator) {
            CrownState.Player me = CrownState.me();
            Demo.roster().removeIf(m -> me != null && m.id.equals(me.id()));
        }
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < 0.1f) demoAhead = 0f; // a scene that starts late sets it again right after its first push
        float time = demoAhead > 0f ? Math.min(DEMO_LOOP - 1f, t * 0.5f + demoAhead) : t % DEMO_LOOP;
        if (time < DEMO_DEAL) return;
        JsonArray card = new JsonArray();
        for (String line : DEMO_CARD) card.add(demoTile(line.split("\\|")));
        g.add("c", card);
        int steps = (int) ((time - DEMO_DEAL - 1f) / DEMO_STEP);
        for (String id : teams.keySet()) {
            List<Demo.Member> members = Demo.roster().stream().filter(m -> m.team.equals(id)).toList();
            int skip = id.equals("blue") ? 0 : 1 + random.nextInt(7);
            int done = Math.max(0, Math.min(DEMO_ORDER.length, steps - skip / 2));
            int mask = 0, last = -1;
            for (int i = 0; i < done; i++) {
                last = skip == 0 ? DEMO_ORDER[i] : (DEMO_ORDER[i] * 7 + skip) % 25;
                mask |= 1 << last;
            }
            JsonObject team = teams.getAsJsonObject(id);
            team.addProperty("m", mask);
            if (last < 0 || members.isEmpty()) continue;
            team.addProperty("b", last);
            team.addProperty("u", members.get(done % members.size()).id.toString());
        }
        demoWork(time);
    }

    private static JsonObject demoTile(String[] parts) {
        JsonObject o = new JsonObject();
        o.addProperty("i", parts[0]);
        o.addProperty("n", parts[1]);
        if (parts.length > 2) {
            o.addProperty("a", Integer.parseInt(parts[2].replace("h", "")));
            if (parts[2].endsWith("h")) o.addProperty("h", 1);
        }
        return o;
    }

    /** Two teammates in the middle of a counted task; that travels with their hearts. */
    private static void demoWork(float time) {
        JsonObject vitals = new JsonObject();
        int nth = 0;
        for (Demo.Member m : Demo.roster()) {
            if (!m.team.equals("blue")) continue;
            nth++;
            JsonArray v = new JsonArray();
            v.add("out".equals(m.status) ? 0f : m.health);
            v.add(20f);
            v.add(0f);
            v.add(nth == 2 ? Math.min(31, 4 + (int) (time * 2.4f)) + "/32 dirt" : nth == 3 && time > 12f ? 1 + (int) (time / 10f) + "/5 zombies" : "");
            vitals.add(m.id.toString(), v);
        }
        CrownState.accept("vitals", vitals.toString());
    }
}
