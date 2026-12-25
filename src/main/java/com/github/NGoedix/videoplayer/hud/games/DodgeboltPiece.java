package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The picture of the duel. Everybody at the event gets it, not only the finalists. */
final class DodgeboltPiece extends GameHud.Piece {

    private static final int W = 164, H = 97;
    private static final int MID = W / 2, COURT_Y = 50;
    private static final int PANEL = 0x8A2140, GONE = 0x7A84A2;
    private static final int FACE = 10, BENCH_STEP = 12, PODIUM_LEVEL = 2;
    /** Everything above the food bar, for windows so narrow that the corner reaches the hotbar. */
    private static final long WIPE_MS = 900, CAPTION_MS = 320;

    /** Where the server lines a side up before a round, in blocks from the middle ({@code teleportDBTeams}). */
    private static final float[][] HOMES = {{9, -9}, {12, -3}, {12, 3}, {9, 9}};
    private static final Identifier ARROW = Identifier.withDefaultNamespace("textures/item/arrow.png");

    /** One finalist's face, gliding to wherever it belongs now. */
    private static final class Face {
        CrownState.Player player;
        float x, y, size = 1f, grey;
        boolean placed, out, carries;
        long seenAt;
    }

    private final DodgeboltCourt court = new DodgeboltCourt();
    private final DodgeboltField field = new DodgeboltField();
    private final Map<UUID, Face> faces = new HashMap<>();
    private final List<Face> order = new ArrayList<>();
    private final float[] spot = new float[2];
    private final Motion.Glide crown = new Motion.Glide(700f, 0f);

    private GameData read = GameData.EMPTY;
    private DodgeboltDuel duel = DodgeboltDuel.of(GameData.EMPTY);
    private String line = "", lineBefore = "";
    private long lineAt, wipeAt, lastFrame;
    private String conqueror = "", plate = "";
    private long plateAt;
    private String leftTeam = "", rightTeam = "";
    private boolean turned;

    DodgeboltPiece(DodgeboltHud hud) {
        hud.super("court", "Dodgebolt court");
    }

    @Override
    public int width() {
        return W;
    }

    @Override
    public int height() {
        return H;
    }

    @Override
    public boolean wanted() {
        return super.wanted() && data().all().has("a") && data().all().has("b");
    }

    @Override
    public int bottomMargin() {
        return clearOfHotbar();
    }

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        update(now);
        if (!duel.ready()) return;
        int left = DodgeboltDuel.rgb(leftTeam), right = DodgeboltDuel.rgb(rightTeam);
        Kit.panel(g, 0, 6, W, H - 7, PANEL, alpha, 3, Kit.DIAGONAL, false);
        DodgeboltCourt.pit(g, 2, 16, W - 4, 68, alpha);
        court.draw(g, MID, COURT_Y, left, right, alpha, now);
        wipe(g, alpha, now);
        for (Face face : order) if (face.out) draw(g, face, alpha);
        arrows(g, alpha);
        for (Face face : order) if (!face.out) draw(g, face, alpha);
        header(g, alpha, now);
        caption(g, alpha, now);
    }

    // ---- what is going on ----

    private void update(long now) {
        GameData data = data();
        if (now - lastFrame > 2000) forget();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;
        if (data != read && data.id().equals(game())) {
            read = data;
            duel = DodgeboltDuel.of(data);
            sides();
            String holds = duel.part() == DodgeboltDuel.Part.OVER || duel.part() == DodgeboltDuel.Part.WON ? duel.winner() : "";
            if (!holds.equals(conqueror)) {
                conqueror = holds;
                wipeAt = now;
            }
        }
        if (!duel.ready()) return;
        // The winners need room to stand on, however little floor the last round left.
        court.follow(duel.part() == DodgeboltDuel.Part.WON ? Math.min(PODIUM_LEVEL, duel.level()) : duel.level(), now);
        field.look(now);
        say(duel.caption(read, leftTeam, CrownState.player(Spectate.subject())), now);
        collect(now);
        arrange(leftTeam, false, dt);
        arrange(rightTeam, true, dt);
        order.sort(Comparator.comparingDouble(f -> f.y));
    }

    private void forget() {
        court.forget();
        field.forget();
        faces.clear();
        order.clear();
        conqueror = "";
        line = lineBefore = "";
        read = GameData.EMPTY;
    }

    /**
     * The picture is turned the way the stands see the court (they all face north, so team a's half is on the right).
     * A finalist's own half is always on the left.
     */
    private void sides() {
        CrownState.Player me = CrownState.me();
        turned = me != null && duel.a().equals(me.team());
        leftTeam = turned ? duel.a() : duel.b();
        rightTeam = turned ? duel.b() : duel.a();
    }

    private void say(String text, long now) {
        if (text.equals(line)) return;
        lineBefore = line;
        line = text;
        lineAt = now;
    }

    /** Keeps one face per finalist, in the server's order. */
    private void collect(long now) {
        order.clear();
        for (CrownState.Player p : CrownState.players().values()) {
            if (!duel.plays(p.team())) continue;
            Face face = faces.computeIfAbsent(p.id(), k -> new Face());
            face.player = p;
            face.seenAt = now;
            // At the very end the winners stand together, the ones who were hit included.
            face.out = duel.part() == DodgeboltDuel.Part.WON && !duel.winner().isEmpty() ? !p.team().equals(duel.winner())
                    : p.status() == CrownState.Status.OFFLINE || read.player(p.id()).b("o", false);
            face.carries = !face.out && duel.part() == DodgeboltDuel.Part.LIVE && field.carries(p.id());
            order.add(face);
        }
        faces.values().removeIf(f -> f.seenAt != now);
    }

    /** Sends every face of one side to its place: the court, the bench beside it, or the winners' row. */
    private void arrange(String team, boolean right, float dt) {
        int total = 0, seat = 0, n = 0;
        for (Face f : order) if (f.player.team().equals(team)) total++;
        boolean winners = duel.part() == DodgeboltDuel.Part.WON && team.equals(duel.winner());
        // While you play, everybody keeps to their starting place: no map of where the others are behind your back.
        boolean blind = CrownState.me() != null && duel.plays(CrownState.me().team()) && !read.me().b("o", false);
        for (Face f : order) {
            if (!f.player.team().equals(team)) continue;
            float x, y, size = 1f, tau = 110f;
            if (winners) {
                float step = Math.min(26f, 112f / Math.max(1, total));
                x = MID + (n - (total - 1) / 2f) * step;
                y = 66f;
                size = total > 5 ? 1f : 2f;
                tau = 160f;
            } else if (f.out) {
                x = right ? W - 9f : 9f;
                y = 77f - seat++ * Math.min(BENCH_STEP, 60f / Math.max(1, total));
                tau = 150f;
            } else {
                boolean seen = !blind && duel.part() == DodgeboltDuel.Part.LIVE && field.locate(f.player.id(), spot);
                if (seen) {
                    if (turned) {
                        spot[0] = -spot[0];
                        spot[1] = -spot[1];
                    }
                } else {
                    float[] home = HOMES[n % HOMES.length];
                    spot[0] = right ? home[0] : -home[0];
                    spot[1] = home[1];
                }
                x = MID + court.keepX(spot[0]) * DodgeboltCourt.CELL_W;
                y = COURT_Y + court.keepZ(spot[1]) * DodgeboltCourt.CELL_H - 2f;
                if (seen) tau = 45f;
            }
            glide(f, x, y, size, f.placed ? dt : Float.MAX_VALUE, tau);
            n++;
        }
    }

    private static void glide(Face f, float x, float y, float size, float dt, float tau) {
        float k = Motion.reduced() ? 1f : 1f - (float) Math.exp(-dt / tau);
        f.x += (x - f.x) * k;
        f.y += (y - f.y) * k;
        f.size += (size - f.size) * k;
        f.grey += ((f.out ? 1f : 0f) - f.grey) * k;
        f.placed = true;
    }

    // ---- drawing ----

    private void draw(GuiGraphics g, Face f, float alpha) {
        int rgb = DodgeboltDuel.rgb(f.player.team());
        boolean subject = f.player.id().equals(Spectate.subject()) || f.player.isMe() && Spectate.watching() == null;
        float px = Art.screenPixels(g);
        g.pose().pushMatrix();
        g.pose().translate(Math.round((f.x - FACE / 2f * f.size) * px) / px, Math.round((f.y - FACE / 2f * f.size) * px) / px);
        g.pose().scale(f.size, f.size);
        if (f.grey < 0.98f && f.size < 1.5f) {
            int shade = Ink.a(alpha * 0.35f * (1f - f.grey), 0x1A0A14);
            g.fill(1, FACE, FACE + 1, FACE + 1, shade);
        }
        if (subject) Kit.cut(g, -1, -1, FACE + 2, FACE + 2, 1, Kit.ALL, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.a(alpha, Ink.GOLD_OUTLINE));
        int edge = subject ? Ink.GOLD : Ink.mix(Ink.dark(rgb, 0.5f), Ink.dark(PANEL, 0.6f), f.grey);
        Kit.cut(g, 0, 0, FACE, FACE, subject ? 0 : 1, Kit.ALL, Ink.a(alpha, edge), Ink.a(alpha, edge));
        Heads.draw(g, f.player.id(), f.player.name(), 1, 1, 8, Ink.a(alpha, Ink.mix(Ink.WHITE, GONE, f.grey)));
        if (f.carries) Art.crisp(g, ARROW, 4, -6, 16, 16, 11, 11, Ink.a(alpha, Ink.WHITE));
        g.pose().popMatrix();
    }

    private void arrows(GuiGraphics g, float alpha) {
        if (duel.part() != DodgeboltDuel.Part.LIVE) return;
        int turn = turned ? -1 : 1;
        for (DodgeboltField.Arrow a : field.arrows()) {
            float x = MID + a.x * turn * DodgeboltCourt.CELL_W, y = COURT_Y + a.z * turn * DodgeboltCourt.CELL_H;
            if (Math.abs(x - MID) > 72 || Math.abs(y - COURT_Y) > 32) continue;
            if (a.flying()) {
                float vx = a.vx * turn * DodgeboltCourt.CELL_W, vy = a.vz * turn * DodgeboltCourt.CELL_H;
                float k = 1f / Math.max(0.01f, (float) Math.sqrt(vx * vx + vy * vy));
                Draw.line(g, x - vx * k * 16, y - 3 - vy * k * 16, x, y - 3, 1f, Ink.a(alpha * 0.45f, Ink.GOLD_UNDER));
                Draw.line(g, x - vx * k * 9, y - 3 - vy * k * 9, x, y - 3, 2f, Ink.a(alpha, Ink.GOLD_OUTLINE));
                Draw.line(g, x - vx * k * 8, y - 3 - vy * k * 8, x - vx * k, y - 3 - vy * k, 1f, Ink.a(alpha, Ink.GOLD_LIGHT));
            } else {
                Art.crisp(g, ARROW, Math.round(x) - 5, Math.round(y) - 6, 16, 16, 11, 11, Ink.a(alpha, Ink.WHITE));
            }
        }
    }

    /** A won round paints the ice in the winner's colour, from their side across. */
    private void wipe(GuiGraphics g, float alpha, long now) {
        if (conqueror.isEmpty()) {
            crown.to(0f);
            return;
        }
        float p = Motion.out(Motion.progress(now, wipeAt, 250, WIPE_MS));
        boolean won = duel.part() == DodgeboltDuel.Part.WON;
        int w = court.halfWidth(), h = court.halfHeight(), rgb = DodgeboltDuel.rgb(conqueror);
        float run = 2 * w * p;
        float x = conqueror.equals(leftTeam) ? MID - w : MID + w - run;
        Draw.rect(g, x, COURT_Y - h, run, 2 * h, Ink.a(alpha * (won ? 0.92f : 0.66f), Ink.light(rgb, 0.08f)), Ink.a(alpha * (won ? 0.92f : 0.66f), Ink.dark(rgb, 0.10f)));
        Draw.rect(g, x, COURT_Y + h, run, DodgeboltCourt.THICK, Ink.a(alpha, Ink.dark(rgb, 0.42f)), Ink.a(alpha, Ink.dark(rgb, 0.55f)));
        if (p < 0.985f) Draw.rect(g, conqueror.equals(leftTeam) ? x + run - 2 : x, COURT_Y - h, 2, 2 * h, Ink.a(alpha, Ink.light(rgb, 0.7f)));
        float c = crown.to(won && p > 0.6f ? 1f : 0f);
        if (c > 0.02f) Art.crisp(g, Icon.path("crown"), MID - 16, 22 - Motion.slide(c, 10f), 16, 32, Ink.a(alpha * c, Ink.WHITE));
    }

    /** The round on a gold plate between the two animals. The score itself is on the server's boss bar. */
    private void header(GuiGraphics g, float alpha, long now) {
        boolean won = duel.part() == DodgeboltDuel.Part.WON;
        String title = won ? "The final" : "Round " + duel.round();
        if (!title.equals(plate)) {
            plate = title;
            plateAt = now;
        }
        float glint = Motion.reduced() ? 1f : Motion.progress(now, plateAt, 300, 700);
        int w = Type.width(Type.title(title)) + 18, x = MID - w / 2;
        Kit.titlePlate(g, title, x, 0, alpha, glint < 1f ? glint : -1f);
        Teams.emblem(g, CrownState.team(leftTeam), x - 21, 0, 16, won && !leftTeam.equals(duel.winner()), alpha);
        Teams.emblem(g, CrownState.team(rightTeam), x + w + 5, 0, 16, won && !rightTeam.equals(duel.winner()), alpha);
    }

    private void caption(GuiGraphics g, float alpha, long now) {
        float p = Motion.progress(now, lineAt, 0, CAPTION_MS);
        Draw.clip(g, 2, 85, W - 4, 10);
        if (p < 1f) captionLine(g, lineBefore, 86f - Motion.out(p) * (Motion.reduced() ? 0f : 9f), alpha * (1f - p));
        captionLine(g, line, 86f + Motion.slide(p, 9f), alpha * p);
        Draw.unclip(g);
    }

    private static void captionLine(GuiGraphics g, String text, float y, float alpha) {
        if (text.isEmpty()) return;
        Component c = Type.fit(text, FontDescription.DEFAULT, DodgeboltDuel.LINE);
        Type.on(g, c, MID, y, Ink.a(alpha, Ink.CREAM), PANEL, Type.CENTER);
    }
}
