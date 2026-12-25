package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Draws the Sky Battle arena. Everything that lasts between frames is a value on its way to a new one. */
final class SkyBattlePanel {

    static final int W = 156, H = 81;

    private static final Games.Game GAME = Games.of("skb");
    private static final int SURFACE = Ink.mix(GAME.rgb(), Ink.NIGHT, 0.74f);
    private static final int DANGER = 0xE02818, HURT = 0xFF9A8C;
    private static final int SKY_HIGH = 0x1C74DB, SKY_LOW = 0x7BDCFF;

    /** The picture: its box, and how much border shows around the sky before anything has moved. */
    private static final int FX = 4, FY = 12, FW = 148, FH = 43, RIM = 4;
    private static final int TEXT_Y = 60, ROUNDS = 3;
    /** How far apart two faces are at least. */
    private static final float ASIDE = 12f;

    private final Motion.Glide half = new Motion.Glide(500f), top = new Motion.Glide(500f), bottom = new Motion.Glide(500f);
    private final Motion.Glide wallsMove = new Motion.Glide(900f), ceilingMoves = new Motion.Glide(900f);
    private final Motion.Glide left = new Motion.Glide(400f), plateWidth = new Motion.Glide(300f);
    private final Motion.Glide place = new Motion.Glide(500f, 0f), winner = new Motion.Glide(600f, 0f);
    private final Map<UUID, Marker> markers = new HashMap<>();

    private Map<UUID, CrownState.Player> playersSeen;
    private int playersLeft;
    private int lastPlace;
    private String lastWinner = "";

    private static final class Marker {
        final Motion.Glide x = new Motion.Glide(260f), y = new Motion.Glide(260f), shown = new Motion.Glide(300f, 0f);
    }

    void render(GuiGraphics g, GameData data, float alpha) {
        count();
        GameData.Bag all = data.all();
        SkyBattleArena arena = SkyBattleArena.of(all);
        String stage = all.s("s", "live");
        boolean live = stage.equals("live");
        CrownState.Timer timer = CrownState.timer();
        float seconds = !live ? 240f : timer.shown() ? timer.left() / 1000f : 0f;
        UUID subject = Spectate.subject();

        Kit.panel(g, 0, 6, W, H - 8, SURFACE, alpha);
        drawSky(g, arena, seconds, live, alpha);
        Draw.clip(g, FX, FY, FW, FH);
        drawPlayers(g, arena, subject, alpha);
        Draw.unclip(g);
        drawPlace(g, data.player(subject), subject, stage, alpha);
        drawWinner(g, all, stage, alpha);

        drawPlate(g, all, stage, alpha);
        if (live) drawFight(g, arena, subject, seconds, timer, alpha);
        else drawPause(g, all, stage, timer, alpha);
    }

    private void count() {
        if (playersSeen == CrownState.players()) return;
        playersSeen = CrownState.players();
        playersLeft = 0;
        for (CrownState.Player p : playersSeen.values()) {
            if (p.status() == CrownState.Status.ALIVE && p.teamInfo() != null) playersLeft++;
        }
    }

    /** How many are left, or between rounds which one it is. */
    private void drawPlate(GuiGraphics g, GameData.Bag all, String stage, float alpha) {
        int n = Math.round(left.to(playersLeft)), round = Math.max(1, all.i("n", 1));
        String text = stage.equals("live") ? Type.count(n, "player left", "players left")
                : stage.equals("break") ? "Round " + round + " is over" : "Round " + round + " of " + ROUNDS;
        var title = Type.title(text);
        Kit.plate(g, 6, 0, Math.round(plateWidth.to(Type.width(title) + 18)), 15, alpha, Kit.BOTTOM, -1f);
        Kit.plateText(g, title, 15, 3, alpha, Type.LEFT);
    }

    // ---- the sky ----

    private void drawSky(GuiGraphics g, SkyBattleArena arena, float seconds, boolean live, float alpha) {
        float room = FW / 2f - RIM, tall = FH - 2 * RIM;
        float wide = half.to(room * SkyBattleArena.walls(seconds));
        float up = top.to(arena == null ? RIM : RIM + tall * (1f - arena.level(arena.ceiling(seconds))));
        float down = bottom.to(arena == null ? RIM : RIM + tall * arena.level(arena.floor(seconds)));
        float walls = wallsMove.to(live && seconds <= SkyBattleArena.WALLS ? 1f : 0f);
        float ceiling = ceilingMoves.to(live && seconds <= SkyBattleArena.CEILING ? 1f : 0f);

        int l = FX + FW / 2 - Math.round(wide), r = FX + FW / 2 + Math.round(wide);
        int t = FY + Math.round(up), b = FY + FH - Math.round(down);
        g.fill(FX - 1, FY - 1, FX + FW + 1, FY + FH + 1, Ink.a(alpha, Ink.dark(SURFACE, 0.6f)));
        GAME.drawChecker(g, FX, FY, FW, FH, 0f, alpha);
        redden(g, FX, FY, l, FY + FH, walls * alpha);
        redden(g, r, FY, FX + FW, FY + FH, walls * alpha);
        redden(g, l, FY, r, FY + FH, ceiling * alpha);

        if (r - l >= 2 && b - t >= 2) drawSafe(g, l, t, r, b, walls, alpha);
        // the balloon hangs where the last safe spot will be, until words need its place
        float end = arena == null ? 0.5f : arena.level((arena.ceilingTo() + arena.floorTo()) / 2);
        GAME.drawIcon(g, FX + FW / 2f - 8, Math.round(FY + FH - RIM - tall * end) - 8, 16, alpha * (1f - Math.max(winner.get(), place.get())));
    }

    private static void drawSafe(GuiGraphics g, int l, int t, int r, int b, float walls, float alpha) {
        int cut = Math.min(4, (r - l) / 4);
        int line = Ink.a(alpha, Ink.mix(Ink.dark(GAME.rgb(), 0.62f), Ink.dark(DANGER, 0.66f), walls));
        int edge = Ink.a(alpha, Ink.WHITE);
        Kit.cut(g, l - 2, t - 2, r - l + 4, b - t + 4, cut + 1, Kit.ALL, line, line);
        Kit.cut(g, l - 1, t - 1, r - l + 2, b - t + 2, cut, Kit.ALL, edge, edge);
        Kit.cut(g, l, t, r - l, b - t, cut, Kit.ALL, Ink.a(alpha, SKY_HIGH), Ink.a(alpha, SKY_LOW));
    }

    /** Lays the closing border's red over the game's checker, so its squares still show through. */
    private static void redden(GuiGraphics g, int x0, int y0, int x1, int y1, float amount) {
        if (x1 > x0 && y1 > y0) g.fill(x0, y0, x1, y1, Ink.a(amount * 0.87f, DANGER));
    }

    // ---- who is where ----

    /** The watched player and the teammates the client can see. Never anyone else: that would be an unfair map. */
    private void drawPlayers(GuiGraphics g, SkyBattleArena arena, UUID subject, float alpha) {
        CrownState.Player self = CrownState.player(subject);
        if (arena == null || self == null) return;
        Vec3 centre = position(subject);
        for (CrownState.Player p : CrownState.members(self.team())) if (!p.id().equals(self.id())) drawPlayer(g, arena, p, centre, self.id(), alpha);
        drawPlayer(g, arena, self, centre, self.id(), alpha);
    }

    /**
     * The picture is the slice of the arena through the watched player, who is always on its right half. That keeps
     * their distance to the wall exact; teammates go left or right of the middle depending on which side they are on.
     */
    private void drawPlayer(GuiGraphics g, SkyBattleArena arena, CrownState.Player p, Vec3 watched, UUID self, float alpha) {
        boolean main = p.id().equals(self);
        Vec3 at = p.status() == CrownState.Status.ALIVE ? position(p.id()) : null;
        Marker m = markers.computeIfAbsent(p.id(), k -> new Marker());
        float shown = m.shown.to(at == null ? 0f : 1f);
        if (at != null) {
            double dot = watched == null || main ? 1
                    : (at.x - arena.x()) * (watched.x - arena.x()) + (at.z - arena.z()) * (watched.z - arena.z());
            float far = Ink.clamp01((float) (arena.fromMiddle(at) / arena.radius()));
            float x = FX + FW / 2f + (dot < 0 ? -1 : 1) * far * (FW / 2f - RIM);
            float y = FY + FH - RIM - (FH - 2 * RIM) * arena.level(at.y);
            m.x.to(Math.max(FX + 6, Math.min(FX + FW - 6, x)));
            m.y.to(Math.max(FY + 6, Math.min(FY + FH - 6, y)));
        }
        if (shown < 0.02f) return;
        CrownState.Team team = p.teamInfo();
        int rgb = team == null ? Ink.ROYAL : team.rgb();
        g.pose().pushMatrix();
        float x = m.x.get(), y = m.y.get();
        Marker front = main ? null : markers.get(self);
        if (front != null && front.shown.get() > 0.5f) {
            // a teammate right next to them stands aside instead of behind their face
            float dx = x - front.x.get(), dy = y - front.y.get(), gap = (float) Math.hypot(dx, dy);
            if (gap < ASIDE) {
                x = front.x.get() + (gap < 0.1f ? -ASIDE : dx / gap * ASIDE);
                y = front.y.get() + (gap < 0.1f ? 0f : dy / gap * ASIDE);
            }
        }
        g.pose().translate(x, y);
        if (main) {
            int line = Ink.a(alpha * shown, Ink.GOLD_OUTLINE), gold = Ink.a(alpha * shown, Ink.GOLD);
            Kit.cut(g, -7, -7, 14, 14, 2, Kit.ALL, line, line);
            Kit.cut(g, -6, -6, 12, 12, 1, Kit.ALL, gold, gold);
            Heads.draw(g, p.id(), p.name(), -4, -4, 8, alpha * shown);
        } else {
            Heads.framed(g, p.id(), p.name(), -5, -5, 8, rgb, false, alpha * shown);
        }
        g.pose().popMatrix();
    }

    private static Vec3 position(UUID id) {
        if (Demo.active()) return SkyBattleDemo.place(id);
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.level == null || id == null ? null : mc.level.getPlayerByUUID(id);
        return p == null ? null : p.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    // ---- notes inside the picture ----

    /** "You came 12th", from the moment you are out until the round is over. */
    private void drawPlace(GuiGraphics g, GameData.Bag player, UUID subject, String stage, float alpha) {
        CrownState.Player p = CrownState.player(subject);
        int now = player.i("pl", 0);
        boolean show = stage.equals("live") && now > 0 && p != null && p.status() != CrownState.Status.ALIVE && !CrownState.hideScores();
        if (show) lastPlace = now;
        float in = place.to(show ? 1f : 0f);
        if (in < 0.02f || lastPlace == 0 || p == null) return;
        CrownState.Team team = p.teamInfo();
        int rgb = team == null ? Ink.ROYAL : team.rgb();
        var text = Type.title(p.isMe() ? "You came " + Type.ordinal(lastPlace) : "Came " + Type.ordinal(lastPlace));
        Draw.clip(g, FX, FY, FW, FH);
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (in - 1f) * 20f, 0f);
        Kit.strip(g, FX, FY + FH - 13, Type.width(text) + 16, 13, rgb, alpha * in, 6);
        Type.on(g, text, FX + 5, FY + FH - 10, Ink.a(alpha * in, Ink.textOn(rgb)), rgb, Type.LEFT);
        g.pose().popMatrix();
        Draw.unclip(g);
    }

    private void drawWinner(GuiGraphics g, GameData.Bag all, String stage, float alpha) {
        List<String> winners = all.strings("w");
        String last = winners.isEmpty() ? "" : winners.getLast();
        boolean show = stage.equals("break") && CrownState.team(last) != null;
        if (show) lastWinner = last;
        float in = winner.to(show ? 1f : 0f);
        CrownState.Team team = CrownState.team(lastWinner);
        if (in < 0.02f || team == null) return;
        var text = Type.fit(team.name() + " won it", Type.TITLE, FW - 60);
        int w = Type.width(text) + 38, x = FX + (FW - w - 14) / 2, y = FY + FH / 2;
        Draw.clip(g, FX, FY, FW, FH);
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (in - 1f) * 24f, 0f);
        Kit.strip(g, x + 14, y - 8, w, 17, Ink.dark(team.rgb(), 0.6f), alpha * in, 8);
        Kit.strip(g, x + 14, y - 8, w - 1, 16, team.rgb(), alpha * in, 8);
        Teams.emblem(g, team, x, y - 17, 32, false, alpha * in);
        Type.on(g, text, x + 37, y - 4, Ink.a(alpha * in, Ink.textOn(team.rgb())), team.rgb(), Type.LEFT);
        g.pose().popMatrix();
        Draw.unclip(g);
    }

    // ---- the words under it ----

    private void drawFight(GuiGraphics g, SkyBattleArena arena, UUID subject, float seconds, CrownState.Timer timer, float alpha) {
        CrownState.Player p = CrownState.player(subject);
        Vec3 at = arena != null && p != null && p.status() == CrownState.Status.ALIVE ? position(subject) : null;
        double past = at == null ? -1 : arena.outside(at, seconds);
        if (!timer.shown()) {
            line(g, "Overtime, nowhere is safe", "", Ink.WARN, alpha);
        } else if (past > 0) {
            line(g, "Blocks to safety", Type.number((long) Math.ceil(past)), HURT, alpha);
        } else {
            int next = seconds > SkyBattleArena.WALLS ? SkyBattleArena.WALLS : seconds > SkyBattleArena.CEILING ? SkyBattleArena.CEILING : 0;
            String words = next == SkyBattleArena.WALLS ? "Border shrinks in" : next > 0 ? "Ceiling drops in" : "Fully closed in";
            line(g, words, Type.clock((long) ((seconds - next) * 1000)), seconds - next <= 10f ? Ink.WARN : Ink.CREAM, alpha);
        }
    }

    /** Between rounds: when it goes on. */
    private void drawPause(GuiGraphics g, GameData.Bag all, String stage, CrownState.Timer timer, float alpha) {
        boolean over = stage.equals("break");
        if (over && all.i("n", 1) >= ROUNDS) line(g, "That was the last round", "", Ink.CREAM, alpha);
        else if (!timer.shown()) line(g, over ? "Next round soon" : "Starts soon", "", Ink.CREAM, alpha);
        else line(g, over ? "Next round in" : "Starts in", Type.clock(timer.left()), Ink.CREAM, alpha);
    }

    /** What is coming, and large at the right how long or how far. Words that stand alone take the colour. */
    private static void line(GuiGraphics g, String words, String value, int rgb, float alpha) {
        int colour = value.isEmpty() ? rgb : Ink.CREAM;
        Type.on(g, Type.body(words), FX + 4, TEXT_Y + 4, Ink.a(alpha, colour), SURFACE, Type.LEFT);
        if (!value.isEmpty()) {
            BigClock.draw(g, value, FX + FW - 3 - BigClock.width(value), TEXT_Y, rgb, Ink.dark(SURFACE, 0.7f), alpha);
        }
    }
}
