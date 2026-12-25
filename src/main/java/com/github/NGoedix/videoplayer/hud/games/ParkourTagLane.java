package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Chase;
import com.github.NGoedix.videoplayer.hud.games.ParkourTagRound.Runner;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One chase, drawn as what it is: the hunter on the left, the runners fleeing ahead of them along a course that takes
 * 60 seconds to the flag. Whoever is tagged drops off the course at that second and stays there. Both lanes of the
 * card share the same course, so the two hunts can be compared at a glance.
 */
final class ParkourTagLane {

    /** Where the front runner starts and where the course ends; the same in both lanes. */
    private static final int START = 84, FINISH = 150;
    private static final int LEG_MS = 10_000;
    private static final int LEGS = ParkourTagRound.LENGTH_MS / LEG_MS;

    private final int head;
    private final int step;
    private final int floorH;
    /** The main lane also says how long each runner lasted. */
    private final boolean main;

    private final Map<UUID, Motion.Glide> slots = new HashMap<>();
    private final Map<UUID, Long> fellAt = new HashMap<>();
    private final Map<UUID, Motion.Glide> resting = new HashMap<>();
    private Chase known;
    private String owner = "";

    ParkourTagLane(boolean main) {
        this.main = main;
        head = main ? 16 : 8;
        step = main ? 17 : 9;
        floorH = main ? 5 : 3;
    }

    private int box() {
        return head + 2;
    }

    private static float front(float ms) {
        return Motion.lerp(START, FINISH, Ink.clamp01(ms / ParkourTagRound.LENGTH_MS));
    }

    /** The hunter keeps the same distance to the front runner's place, so only tags let them close in. */
    private float hunterX(float ms) {
        return front(ms) - box() * 2 - step * 2 - (main ? 6 : 5);
    }

    /** Whose hunt the small lane is, in a word: it has no plate of its own. */
    void owner(String word) {
        owner = word;
    }

    void draw(GuiGraphics g, Chase chase, UUID subject, int y, float elapsed, boolean over, int surface, float alpha, long now) {
        follow(chase, now);
        int floorY = y + box();
        floor(g, floorY, elapsed, surface, alpha);
        Icon.sized(g, "flag", FINISH + 3, floorY - (main ? 16 : 9), main ? 16f : 9f, alpha * (chase.done() ? 0.45f : 1f));
        int restY = floorY + floorH + (main ? 2 : 0);
        fallen(g, chase, y, restY, false, alpha, now);
        runners(g, chase, subject, y, elapsed, alpha);
        float hx = hunterX(chase.done() && chase.lastTagMs() >= 0 ? Math.min(elapsed, chase.lastTagMs()) : elapsed);
        hunter(g, chase, subject, hx, y - hop(elapsed, 3, chase.done()), alpha);
        fallen(g, chase, y, restY, true, alpha, now);
        if (chase.done() && chase.timed()) finished(g, chase, hx + box(), y, surface, alpha, now);
        if (main) caption(g, chase, floorY + floorH + 4, over, surface, alpha);
        else Type.on(g, Type.title(owner), 7, floorY + floorH + 1, Ink.a(alpha, Ink.quietOn(surface)), surface, Type.LEFT);
    }

    /** Starts the drop of everybody caught since the last frame; those already out when we arrived just lie there. */
    private void follow(Chase chase, long now) {
        if (chase == known) return;
        boolean same = known != null && known.prey().id().equals(chase.prey().id()) && known.caught() <= chase.caught();
        if (!same) {
            slots.clear();
            fellAt.clear();
            resting.clear();
        }
        for (Runner r : chase.runners()) {
            if (!r.running()) fellAt.putIfAbsent(r.player().id(), same ? now : 0L);
        }
        known = chase;
    }

    // ---- the course ----

    /** Six blocks, one for every ten seconds a runner is paid for, lit as far as the front runner has come. */
    private void floor(GuiGraphics g, int y, float elapsed, int surface, float alpha) {
        block(g, 6, START - 6, y, 1f, surface, alpha);
        float leg = (FINISH - START) / (float) LEGS;
        for (int i = 0; i < LEGS; i++) {
            int x0 = Math.round(START + leg * i) + 2, x1 = Math.round(START + leg * (i + 1));
            block(g, x0, x1 - x0, y, Ink.clamp01(elapsed / LEG_MS - i), surface, alpha);
        }
        block(g, FINISH + 2, 14, y, elapsed >= ParkourTagRound.LENGTH_MS ? 1f : 0f, surface, alpha);
    }

    private void block(GuiGraphics g, int x, int w, int y, float lit, int surface, float alpha) {
        Draw.rect(g, x, y, w, floorH, Ink.a(alpha, Ink.dark(surface, 0.55f)));
        int on = Math.round(w * lit);
        if (on > 0) {
            Games.of("pkt").drawChecker(g, x, y, on, floorH, 0f, alpha);
            Draw.rect(g, x, y, on, 1, Ink.a(alpha * 0.8f, 0xD9D7FF));
        }
        Draw.rect(g, x, y + floorH - 1, w, 1, Ink.a(alpha * 0.45f, Ink.INK));
    }

    /** A small jump over each gap, one after the other, as the ten seconds fill up. */
    private float hop(float elapsed, int order, boolean still) {
        if (still || Motion.reduced() || elapsed < LEG_MS || elapsed >= ParkourTagRound.LENGTH_MS) return 0f;
        float p = (elapsed % LEG_MS - order * 130f) / 420f;
        return p <= 0f || p >= 1f ? 0f : (float) Math.sin(Math.PI * p) * (main ? 4f : 2f);
    }

    // ---- the people ----

    private void runners(GuiGraphics g, Chase chase, UUID subject, int y, float elapsed, float alpha) {
        List<Runner> alive = new ArrayList<>();
        for (Runner r : chase.runners()) if (r.running()) alive.add(r);
        // Rear to front, the subject last so nobody covers them.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < alive.size(); i++) {
                CrownState.Player p = alive.get(i).player();
                boolean me = p.id().equals(subject);
                if (me != (pass == 1)) continue;
                int behind = alive.size() - 1 - i;
                float spread = alive.size() > 3 ? step * 2f / (alive.size() - 1) : step;
                float back = slots.computeIfAbsent(p.id(), k -> new Motion.Glide(700f)).to(behind * spread);
                face(g, p, front(elapsed) - box() - back, y - hop(elapsed, behind, false), head, me, false, alpha);
            }
        }
    }

    private void hunter(GuiGraphics g, Chase chase, UUID subject, float x, float y, float alpha) {
        if (chase.hunter() == null) return;
        face(g, chase.hunter(), x, y, head, chase.hunter().id().equals(subject), false, alpha);
        // the tagger's hand reaches out of the frame
        if (main) Icon.sized(g, "hunter", x + 11, y + 8, 12f, alpha);
        else Icon.sized(g, "hunter", x + 6, y + 3, 8f, alpha);
    }

    /** @param falling draws those still on their way down (over everybody else), otherwise those at rest */
    private void fallen(GuiGraphics g, Chase chase, int laneY, int restY, boolean falling, float alpha, long now) {
        List<Runner> out = new ArrayList<>();
        for (Runner r : chase.runners()) if (!r.running()) out.add(r);
        out.sort((a, b) -> Integer.compare(a.caughtMs(), b.caughtMs()));
        int size = main ? 8 : 7;
        float next = 6;
        for (Runner r : out) {
            Component time = Type.title(r.caughtMs() < 0 ? "" : seconds(r.caughtMs()));
            float want = Math.max(next, hunterX(Math.max(0, r.caughtMs())) + (main ? 4 : 2));
            next = want + size + 2 + (main ? Type.width(time) + 5 : 2);
            UUID id = r.player().id();
            float x = resting.computeIfAbsent(id, k -> new Motion.Glide(500f)).to(want);
            float p = Motion.progress(now, fellAt.getOrDefault(id, 0L), 0, 480);
            if (falling != p < 1f) continue;
            if (!falling) {
                face(g, r.player(), x, restY, size, false, true, alpha);
                if (main) Type.on(g, time, x + size + 4, restY + 1, Ink.a(alpha, Ink.CREAM), known.prey().rgb(), Type.LEFT);
            } else {
                drop(g, r, x, laneY, restY, size, p, alpha);
            }
        }
    }

    /** From their place in the pack, over the edge and down, shrinking on the way. */
    private void drop(GuiGraphics g, Runner r, float x, float laneY, float restY, int size, float p, float alpha) {
        float q = Motion.smooth(p);
        float scale = Motion.lerp(1f, (size + 2f) / box(), q);
        float fromX = x + (main ? 14 : 8);
        g.pose().pushMatrix();
        g.pose().translate(Motion.lerp(fromX, x, q), Motion.lerp(laneY, restY, Motion.in(p)));
        g.pose().scale(scale, scale);
        face(g, r.player(), 0, 0, head, false, p > 0.35f, alpha);
        g.pose().popMatrix();
    }

    // ---- the words ----

    /** The hunt is over: its time stands where the runners were. */
    private void finished(GuiGraphics g, Chase chase, float x, int y, int surface, float alpha, long now) {
        long last = 0;
        for (long at : fellAt.values()) last = Math.max(last, at);
        float p = Motion.progress(now, last, 350, 420);
        String time = seconds(chase.lastTagMs());
        float left = x + (main ? 10 : 7) + Motion.slide(p, 8f);
        if (main) Type.gold(g, time, left, y + 1, 2, alpha * p, Type.LEFT);
        else Type.on(g, Type.title(time), left, y + 1, Ink.a(alpha * p, Ink.GOLD), surface, Type.LEFT);
    }

    private void caption(GuiGraphics g, Chase chase, int y, boolean over, int surface, float alpha) {
        int left = chase.runners().size() - chase.caught();
        if (over && left > 0) {
            Component text = Type.title(left == chase.runners().size() && left > 1 ? "All survived" : Type.number(left) + " survived");
            Type.on(g, text, FINISH + 16, y, Ink.a(alpha, Ink.GOOD), surface, Type.RIGHT);
        } else if (chase.caught() == 0 && !chase.runners().isEmpty()) {
            Type.on(g, Type.body("First to tag everyone wins"), 7, y, Ink.a(alpha, Ink.quietOn(surface)), surface, Type.LEFT);
        }
    }

    static String seconds(int ms) {
        return ms / 1000 + "s";
    }

    /** A face in a ring of its team's colour, gold for the subject, grey once out; {@code size + 2} in all. */
    static void face(GuiGraphics g, CrownState.Player p, float x, float y, int size, boolean subject, boolean out, float alpha) {
        CrownState.Team team = p.teamInfo();
        int rgb = team == null ? Ink.ROYAL : team.rgb();
        int ring = Ink.a(alpha, subject ? Ink.GOLD : out ? Ink.dark(rgb, 0.45f) : rgb);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        int edge = Ink.a(alpha * 0.75f, subject ? Ink.GOLD_OUTLINE : Ink.dark(rgb, 0.72f));
        Kit.cut(g, -1, -1, size + 4, size + 4, 2, Kit.ALL, edge, edge);
        Kit.cut(g, 0, 0, size + 2, size + 2, 1, Kit.ALL, ring, ring);
        Heads.draw(g, p.id(), p.name(), 1, 1, size, Ink.a(alpha, out ? 0x7480A0 : Ink.WHITE));
        g.pose().popMatrix();
    }
}
