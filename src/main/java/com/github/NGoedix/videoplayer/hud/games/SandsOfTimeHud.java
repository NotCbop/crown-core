package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Player;
import com.github.NGoedix.videoplayer.state.CrownState.Status;
import com.github.NGoedix.videoplayer.state.CrownState.Team;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Sands of Time: the team's hourglass with one grain for every second, the four vaults of the dungeon opening one by
 * one, and the team below with what each of them carries, behind bars while they sit in a tomb.
 *
 * <p>Keys (see {@code SandsOfTimeCollector}): g {w, r}, team {s, v, d}, player {b, f}; {@link TeamSecrets} adds {c, k}.
 */
public final class SandsOfTimeHud extends GameHud {

    private static final String VAULTS = "rybg";
    private static final String[] VAULT_NAMES = {"red", "gold", "blue", "green"};
    private static final int[] VAULT_RGB = {0xE23B34, 0xF0AE18, 0x2F8BE8, 0x35A83C};
    private static final Identifier KEY = Identifier.withDefaultNamespace("textures/item/trial_key.png");

    /** Seconds the demo starts ahead, for the scene that shows the end of a run. */
    private float demoAhead;
    private float demoLast;

    public SandsOfTimeHud() {
        super("sot");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Outcome());
        Scenes.add("hud.sot.end", "Sands of Time HUD, the end of a run", () -> {
            Demo.start(game);
            demoAhead = 17f;
            Demo.push();
        });
        return List.of(new Dungeon());
    }

    // ---- the piece ----

    /** Everything that glides, for the team on show; a new one is made when that team changes. */
    private static final class Look {
        final String team;
        final Motion.Glide sand = new Motion.Glide(550f);
        final Motion.Glide danger = new Motion.Glide(900f);
        final Motion.Glide[] held = glides(4, 450f), open = glides(4, 700f);
        final Motion.Glide[] carried = glides(MOST_FACES, 600f), bars = glides(MOST_FACES, 450f), gone = glides(MOST_FACES, 450f);
        int lastSand = -1;
        int added;
        long addedAt;
        String line = "", oldLine = "";
        long lineAt;

        Look(String team) {
            this.team = team;
        }

        private static Motion.Glide[] glides(int n, float settle) {
            Motion.Glide[] out = new Motion.Glide[n];
            for (int i = 0; i < n; i++) out[i] = new Motion.Glide(settle);
            return out;
        }
    }

    private static final int MOST_FACES = 5;

    private final class Dungeon extends Piece {
        private static final int W = 164, H = 95;
        /** Beside the hotbar of a small screen: only the glass, the clock, the vaults and the faces. */
        private static final int SMALL_W = 141, SMALL_H = 79;
        private static final int PANEL_Y = 8, COLUMN = 55, LINE_W = W - COLUMN - 4, FACES_Y = 72;

        private Look look = new Look("");
        private final TeamSecrets secrets = new TeamSecrets();

        Dungeon() {
            super("hourglass", "Hourglass and vaults");
        }

        @Override
        public int width() {
            return small() ? SMALL_W : W;
        }

        @Override
        public int height() {
            return small() ? SMALL_H : H;
        }

        /** Too narrow even for the small one: above the hotbar and the hearts. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        private boolean small() {
            return besideHotbar() < W;
        }

        /** Room between the hotbar and the edge of the screen, in this piece's own pixels. */
        private float besideHotbar() {
            return (Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2f - 91 - 7) / Hud.scale(this);
        }

        @Override
        public boolean wanted() {
            return super.wanted() && team() != null;
        }

        @Override
        protected GameData data() {
            return secrets.with(super.data(), team());
        }

        private Team team() {
            Player subject = CrownState.player(Spectate.subject());
            return subject == null ? CrownState.myTeam() : CrownState.team(subject.team());
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            Team team = team();
            if (team == null) return;
            if (!look.team.equals(team.id())) look = new Look(team.id());
            GameData.Bag bag = data().team(team.id());
            List<Player> members = CrownState.members(team.id());
            int sand = bag.i("s", SandsOfTimeGlass.GRAINS);
            boolean done = bag.b("d", false);
            watchSand(sand, data().all().b("r", false), now);

            boolean small = small();
            int w = width(), h = height();
            Kit.panel(g, 0, PANEL_Y, w, h - PANEL_Y, Ink.NIGHT, alpha, 4, small ? Kit.TR : Kit.DIAGONAL, true);
            checker(g, small ? h - 2 : FACES_Y - 1, alpha);
            float danger = look.danger.to(done || sand > 30 ? 0f : sand > 10 ? 0.45f : 1f);
            float level = look.sand.to(sand);
            SandsOfTimeGlass.draw(g, 6, small ? 5 : 1, level, danger, data().all().b("r", false) && !done, alpha, now);

            int number = Ink.mix(Ink.GOLD, danger > 0.5f ? Ink.BAD : 0xFF9A3C, Math.min(1f, danger * 1.6f));
            Type.big(g, Type.title(Type.clock(Math.round(level) * 1000L)), COLUMN, small ? 13 : 7, small ? 3 : 4,
                    Ink.a(alpha, done ? Ink.quietOn(Ink.NIGHT) : number), Ink.GOLD_OUTLINE, Type.LEFT);
            if (!small) {
                poured(g, alpha, now);
                line(g, sentence(bag, members, sand, done), alpha, now);
            }
            for (int i = 0; i < 4; i++) {
                vault(g, COLUMN + i * (small ? 21 : 26), small ? 38 : 51, small ? 19 : 24, i, bag.s("v", ""), members, alpha);
            }
            if (small) smallFaces(g, team, members, alpha);
            else faces(g, team, members, alpha);
        }

        /** The game's checker behind the glass, cut off along a diagonal. */
        private void checker(GuiGraphics g, int b, float alpha) {
            int y = PANEL_Y + 2;
            Games.of(game).drawChecker(g, 1, y, 48, b - y, 0f, alpha);
            Draw.quad(g, Ink.a(alpha, Ink.light(Ink.NIGHT, 0.05f)), 49, y, 49, b, 41, b, 49, y);
            Draw.line(g, 49, y, 41, b, 1f, Ink.a(alpha, Ink.light(Games.of(game).rgb(), 0.45f)));
        }

        /** A full glass for the next game is no gift: only what comes in while the sand runs counts. */
        private void watchSand(int sand, boolean runs, long now) {
            if (runs && look.lastSand >= 0 && sand - look.lastSand >= 5) {
                // a block is always worth ten; the second that ran out in the same moment is not news
                look.added = (sand - look.lastSand + 9) / 10 * 10;
                look.addedAt = now;
            }
            look.lastSand = sand;
        }

        /** Right of the clock for a moment: the seconds that somebody just poured in. */
        private void poured(GuiGraphics g, float alpha, long now) {
            float p = look.addedAt == 0 ? 1f : Motion.progress(now, look.addedAt, 0, 2200);
            if (p >= 1f) return;
            float shown = alpha * Math.min(1f, (1f - p) * 5f);
            float y = 14 + Motion.slide(Math.min(1f, p * 5f), 6f);
            Type.draw(g, Type.title("+" + look.added), W - 7, y, 2f, Ink.a(shown, Ink.GOOD), Ink.shadowOn(Ink.NIGHT), Type.RIGHT);
        }

        // ---- the sentence ----

        private String sentence(GameData.Bag bag, List<Player> members, int sand, boolean done) {
            GameData.Bag all = data().all();
            boolean yours = Spectate.watching() == null;
            UUID subject = Spectate.subject();
            String fate = yours ? data().player(subject).s("f", "") : "";
            int inside = 0, tombs = 0;
            Player locked = null;
            for (Player p : members) {
                GameData.Bag bagOf = data().player(p.id());
                String f = bagOf.s("f", "");
                if (f.isEmpty()) inside++;
                if (f.equals("t")) {
                    tombs++;
                    locked = p;
                }
            }
            if (done) return fate.equals("x") ? "You got out" : sand <= 0 ? "Out of sand" : yours ? "Your run is over" : "Their run is over";
            if (all.b("w", false)) return "Sand falls in " + Type.clock(CrownState.timer().left());
            if (!all.b("r", false)) return "1 grain, 1 second";
            if (fate.equals("x") && inside > 0) return Type.count(inside, "teammate", "teammates") + " inside";
            if (fate.equals("t")) return "1 sand sets you free";
            if (sand <= 20) return "Feed the hourglass";
            if (tombs > 1) return tombs + " stuck in tombs";
            if (locked != null) return freeing(locked.shownName());
            String keys = yours ? data().player(subject).s("k", "") : "";
            if (!keys.isEmpty()) return "Use the " + VAULT_NAMES[Math.max(0, VAULTS.indexOf(keys.charAt(0)))] + " key";
            return "of sand left";
        }

        /** A name too long for the line is left out; the bars below show who it is. */
        private String freeing(String name) {
            String text = "1 sand frees " + name;
            return Type.width(Type.body(text)) <= LINE_W ? text : "1 sand opens a tomb";
        }

        /** A changed sentence slides up into place of the old one. */
        private void line(GuiGraphics g, String text, float alpha, long now) {
            // the seconds of a countdown change in place
            if (!text.equals(look.line)) {
                if (!sameWords(text, look.line)) {
                    look.oldLine = look.line;
                    look.lineAt = now;
                }
                look.line = text;
            }
            float p = Motion.progress(now, look.lineAt, 0, 320);
            int colour = Ink.quietOn(Ink.NIGHT);
            if (p < 0.5f && !look.oldLine.isEmpty()) {
                sentenceAt(g, look.oldLine, 39 - p * 6f, Ink.a(alpha * (1f - p * 2f), colour));
            } else {
                float q = look.oldLine.isEmpty() ? 1f : (p - 0.5f) * 2f;
                sentenceAt(g, look.line, 39 + Motion.slide(q, 4f), Ink.a(alpha * q, colour));
            }
        }

        private void sentenceAt(GuiGraphics g, String text, float y, int argb) {
            Component c = Type.fit(text, FontDescription.DEFAULT, LINE_W);
            Type.on(g, c, COLUMN, y, argb, Ink.NIGHT, Type.LEFT);
        }

        private boolean sameWords(String a, String b) {
            return a.startsWith("Sand falls in") && b.startsWith("Sand falls in");
        }

        // ---- vaults ----

        /** One vault: a dull door with a safe lock, lit with its key once the team holds it, slid open once it was used. */
        private void vault(GuiGraphics g, int x, int y, int w, int i, String opened, List<Player> members, float alpha) {
            char colour = VAULTS.charAt(i);
            boolean isOpen = opened.indexOf(colour) >= 0;
            boolean isHeld = false;
            for (Player p : members) isHeld |= data().player(p.id()).s("k", "").indexOf(colour) >= 0;
            float open = Motion.smooth(look.open[i].to(isOpen ? 1f : 0f));
            float held = look.held[i].to(isHeld || isOpen ? 1f : 0f);
            int h = 18, rgb = VAULT_RGB[i], inner = w - 2;

            Kit.cut(g, x, y, w, h, 2, Kit.TOP, Ink.a(alpha, Ink.dark(rgb, 0.68f)), Ink.a(alpha, Ink.dark(rgb, 0.68f)));
            Kit.cut(g, x + 1, y + 1, w - 2, h - 2, 1, Kit.TOP, Ink.a(alpha, 0x2A1608), Ink.a(alpha, 0x5B3312));
            if (open > 0.05f) Icon.large(g, "coins", x + (w - 16) / 2f, y + 1, alpha * open);
            int door = Ink.mix(Ink.mix(rgb, Ink.NIGHT, 0.62f), rgb, held);
            int leaf = Math.round(Motion.lerp(inner / 2f, 3f, open));
            leaf(g, x + 1, y + 1, leaf, h - 2, door, alpha, false);
            int right = open > 0.02f ? leaf : inner - leaf;
            leaf(g, x + w - 1 - right, y + 1, right, h - 2, door, alpha, true);
            if (open < 0.5f) {
                float shut = alpha * (1f - open * 2f);
                int px = x + (w - 16) / 2;
                if (held < 1f) Art.crisp(g, Icon.path("vault"), px, y + 1, 16, 16f, Ink.a(shut * (1f - held), Ink.mix(rgb, Ink.WHITE, 0.45f)));
                if (held > 0f) key(g, px, y + 1, shut * held);
            }
        }

        private void leaf(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha, boolean right) {
            Draw.begin();
            Draw.fill(g, x, y, x + w, y + h, Ink.a(alpha, rgb));
            Draw.fill(g, x, y, x + w, y + 1, Ink.a(alpha, Ink.light(rgb, 0.35f)));
            Draw.fill(g, x, y + h - 1, x + w, y + h, Ink.a(alpha, Ink.dark(rgb, 0.35f)));
            int seam = right ? x : x + w - 1;
            Draw.fill(g, seam, y, seam + 1, y + h, Ink.a(alpha, Ink.dark(rgb, 0.4f)));
            Draw.end(g);
        }

        /** The key with a hard shadow, so that it reads on a door of any colour. */
        private void key(GuiGraphics g, float x, float y, float alpha) {
            Art.crisp(g, KEY, x + 1, y + 1, 16, 16, 16, 16, Ink.a(alpha * 0.4f, 0x000000));
            Art.crisp(g, KEY, x, y, 16, 16, 16, 16, Ink.a(alpha, Ink.WHITE));
        }

        /** A held key next to its holder, on a tag in the vault's colour. */
        private void keyTag(GuiGraphics g, int x, int y, char colour, float alpha) {
            int i = VAULTS.indexOf(colour);
            if (i < 0) return;
            Kit.cut(g, x, y, 9, 10, 1, Kit.ALL, Ink.a(alpha, Ink.dark(VAULT_RGB[i], 0.7f)), Ink.a(alpha, Ink.dark(VAULT_RGB[i], 0.7f)));
            g.fill(x + 1, y + 1, x + 8, y + 9, Ink.a(alpha, VAULT_RGB[i]));
            g.fill(x + 1, y + 1, x + 8, y + 2, Ink.a(alpha, Ink.light(VAULT_RGB[i], 0.4f)));
            Art.crisp(g, KEY, x, y + 0.5f, 16, 16, 9, 9, Ink.a(alpha, Ink.WHITE));
        }

        // ---- the team ----

        private void faces(GuiGraphics g, Team team, List<Player> members, float alpha) {
            int rgb = Ink.dark(team.rgb(), 0.22f);
            Kit.cut(g, 1, FACES_Y - 1, W - 2, H - FACES_Y, 4, Kit.BL, Ink.a(alpha, rgb), Ink.a(alpha, Ink.dark(rgb, 0.18f)));
            g.fill(1, FACES_Y - 1, W - 1, FACES_Y, Ink.a(alpha, Ink.light(rgb, 0.35f)));
            int n = members.size();
            if (n > 4) {
                pinnedFaces(g, 7, FACES_Y + 2, 32, team, members, alpha);
                return;
            }
            int cell = 39;
            for (int i = 0; i < n; i++) face(g, 6 + i * cell, FACES_Y + 2, cell, i, team, rgb, members.get(i), alpha);
        }

        private void face(GuiGraphics g, int x, int y, int cell, int i, Team team, int surface, Player p, float alpha) {
            GameData.Bag bag = data().player(p.id());
            String fate = bag.s("f", "");
            head(g, x, y, i, team, p, fate, alpha);
            float gone = look.gone[i].to(fate.isEmpty() ? 0f : 1f);
            float here = alpha * (1f - Math.min(1f, gone * 2f)), after = alpha * Math.max(0f, gone * 2f - 1f);
            int tx = x + 21;
            if (after > 0.02f && !fate.equals("l")) {
                Icon.sized(g, fate.equals("x") ? "exit" : "tomb", tx, y + 1, 16, after);
            }
            if (here <= 0.02f) return;
            String keys = bag.s("k", "");
            // The server has one word for each: whoever holds a key comes without their coins.
            boolean scores = !CrownState.hideScores() && (keys.isEmpty() || bag.has("c"));
            float carried = look.carried[i].to(bag.i("c", 0));
            if (scores) {
                Type.on(g, Type.title(shortNumber(Math.round(carried))), tx, y,
                        Ink.a(here, Ink.textOn(surface)), surface, Type.LEFT);
                if (keys.isEmpty()) Icon.draw(g, "coin", tx, y + 9, here);
            }
            for (int k = 0; k < keys.length() && k * 9 + 9 <= cell - 20; k++) {
                keyTag(g, tx + k * 9, scores ? y + 9 : y + 4, keys.charAt(k), here);
            }
        }

        /** Four digits do not fit beside a face: 1265 becomes 1.2k. */
        private String shortNumber(int n) {
            return n < 1000 ? Integer.toString(n) : n / 1000 + "." + n / 100 % 10 + "k";
        }

        /** The face itself: gold edge for the one on show, bars in a tomb, a cross when the run took them. */
        private void head(GuiGraphics g, int x, int y, int i, Team team, Player p, String fate, float alpha) {
            boolean lost = fate.equals("l");
            if (p.id().equals(Spectate.subject())) {
                Kit.cut(g, x - 1, y - 1, 20, 20, 2, Kit.ALL, Ink.a(alpha, Ink.GOLD), Ink.a(alpha, Ink.GOLD_WARM));
            }
            Heads.framed(g, p.id(), p.name(), x, y, 16, team.rgb(), lost, alpha);
            if (p.status() == Status.OFFLINE && !lost) g.fill(x + 1, y + 1, x + 17, y + 17, Ink.a(alpha * 0.6f, Ink.INK));
            float bars = look.bars[i].to(fate.equals("t") ? 1f : 0f);
            if (bars > 0.02f) bars(g, x + 1, y + 1, bars, alpha);
        }

        private void smallFaces(GuiGraphics g, Team team, List<Player> members, float alpha) {
            int x = COLUMN - 5, y = 57, rgb = Ink.dark(team.rgb(), 0.22f);
            Kit.stripLeft(g, x, y, SMALL_W - 1 - x, SMALL_H - 1 - y, rgb, alpha, 0);
            int cell = Math.min(21, (SMALL_W - COLUMN - 1) / Math.max(1, Math.min(MOST_FACES, members.size())));
            pinnedFaces(g, COLUMN, y + 2, cell, team, members, alpha);
        }

        /** The faces alone, with what matters most pinned to their lower corner. */
        private void pinnedFaces(GuiGraphics g, int x, int y, int cell, Team team, List<Player> members, float alpha) {
            for (int i = 0; i < Math.min(MOST_FACES, members.size()); i++) {
                Player p = members.get(i);
                GameData.Bag bag = data().player(p.id());
                String fate = bag.s("f", ""), keys = bag.s("k", "");
                int fx = x + i * cell;
                head(g, fx, y, i, team, p, fate, alpha);
                float gone = look.gone[i].to(fate.equals("x") ? 1f : 0f);
                if (gone > 0.02f) Icon.sized(g, "exit", fx + 8, y + 7, 11, alpha * gone);
                if (!keys.isEmpty()) keyTag(g, fx + 10, y + 8, keys.charAt(0), alpha);
            }
        }

        /** Tomb bars dropping in front of a darkened face. */
        private void bars(GuiGraphics g, int x, int y, float p, float alpha) {
            g.fill(x, y, x + 16, y + 16, Ink.a(alpha * 0.3f * p, 0x2A1200));
            int drop = Math.round(16 * p);
            for (int i = 0; i < 3; i++) {
                int bx = x + 1 + i * 6;
                g.fill(bx, y, bx + 1, y + drop, Ink.a(alpha, 0xE8B868));
                g.fill(bx + 1, y, bx + 2, y + drop, Ink.a(alpha, 0x5B3312));
            }
        }
    }

    // ---- when it is over ----

    /** Hands in your haul when your run ends and marks a whole team getting out. */
    private final class Outcome implements CrownState.Listener {

        @Override
        public void onGame(GameData was, GameData now) {
            if (!game.equals(was.id()) || !game.equals(now.id())) return;
            // Coins banked are told once, when the game is over.
            if (!was.me().has("b") && now.me().has("b")) report(now);
            Team team = CrownState.myTeam();
            if (team != null && now.team(team.id()).b("d", false) && !was.team(team.id()).b("d", false) && everyoneOut(now, team)) {
                Moments.show("flawless", "Everyone got out", "The whole team left before the sand ran out", team);
            }
        }

        private boolean everyoneOut(GameData data, Team team) {
            List<Player> members = CrownState.members(team.id());
            for (Player p : members) if (!data.player(p.id()).s("f", "").equals("x")) return false;
            return !members.isEmpty();
        }

        private void report(GameData data) {
            int banked = data.me().i("b", 0);
            if (banked > 0 && !Demo.active()) PersonalBests.report(game, "banked", "Most coins banked", banked, false);
        }
    }

    // ---- demo ----

    /** A whole run in 28 seconds: the grace, keys and vaults, a tomb, two refills, and the way out. */
    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < demoLast) demoAhead = 0f;
        demoLast = t;
        float at = (t + demoAhead) % 28f;
        g.addProperty(at < 3f ? "w" : "r", 1);
        for (String id : teams.keySet()) {
            boolean mine = id.equals("blue");
            JsonObject o = teams.getAsJsonObject(id);
            int start = mine ? 120 : 80 + random.nextInt(40);
            o.addProperty("s", Math.max(0, Math.round(start - Math.max(0f, at - 3f) * 5f) + (at > 9f ? 10 : 0) + (at > 13f ? 10 : 0)));
            o.addProperty("v", (at > 9f ? "r" : "") + (at > 15f ? "b" : "") + (at > 20f ? "g" : ""));
            if (at > 26.5f) o.addProperty("d", 1);
        }
        int i = 0;
        for (Demo.Member m : Demo.roster()) {
            if (players.has(m.id.toString())) demoPlayer(players.getAsJsonObject(m.id.toString()), i++ % 4, at);
        }
    }

    private static void demoPlayer(JsonObject p, int slot, float at) {
        int run = Math.round(Math.max(0f, at - 1f) * (34 + slot * 13));
        String fate = switch (slot) {
            case 0 -> at > 25f ? "x" : "";
            case 1 -> at > 10f && at < 16f ? "t" : at > 26.5f ? "l" : "";
            case 2 -> at > 23f ? "x" : "";
            default -> at > 18f ? "t" : "";
        };
        if (!fate.isEmpty()) {
            p.addProperty("f", fate);
            return;
        }
        String keys = slot == 0 && at > 6f && at < 9f ? "r" : slot == 2 && at > 11f && at < 15f ? "b"
                : slot == 0 && at > 17f && at < 20f ? "g" : slot == 1 && at > 21f ? "y" : "";
        if (!keys.isEmpty()) p.addProperty("k", keys);
        p.addProperty("c", slot == 0 && at > 12f ? Math.round((at - 12f) * 31) : slot == 1 && at >= 16f ? Math.round((at - 16f) * 24) : run);
    }
}
